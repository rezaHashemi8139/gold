import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

import 'package:tala/bitycle.dart';
import 'package:tala/prices.dart';

/// Real API 1 responses (trimmed to the fields we read), Nov 2026.
const _metadata = {
  'alpari:XAUUSD': {
    'id': 477487,
    'symbol': 'alpari:XAUUSD',
    'exchange': 'alpari',
    'ticker': 'alpari:XAUUSD',
    'base': 'XAU',
    'quote': 'USD',
    'timeframes': [
      '1m',
      '5m',
      '15m',
      '30m',
      '1h',
      '2h',
      '4h',
      '6h',
      '12h',
      '1d',
      '1w',
    ],
    'exponent': 3,
    'factor': 1.0,
  },
  'bst:USDIRT': {
    'id': 966433,
    'symbol': 'bst:USDIRT',
    'exchange': 'bst',
    'ticker': 'bst:USDIRT',
    'base': 'USD',
    'quote': 'IRT',
    'timeframes': [
      '1m',
      '5m',
      '15m',
      '30m',
      '1h',
      '2h',
      '4h',
      '6h',
      '12h',
      '1d',
      '1w',
    ],
    'exponent': 0,
    'factor': 1.0,
  },
  'brs:GOLDMELTEDIRT': {
    'id': 711983,
    'symbol': 'brs:GOLDMELTEDIRT',
    'exchange': 'brs',
    'ticker': 'brs:GOLDMELTEDIRT',
    'base': 'GOLDMELTED',
    'quote': 'IRT',
    'timeframes': [
      '5m',
      '15m',
      '30m',
      '1h',
      '2h',
      '4h',
      '6h',
      '12h',
      '1d',
      '1w',
    ],
    'exponent': 0,
    'factor': 1.0,
  },
};

final _now = DateTime.utc(2026, 11, 23, 7, 15, 30);
int _ago(Duration d) => _now.subtract(d).millisecondsSinceEpoch ~/ 1000;
Map<String, Object> _candle(Duration ago, num c) => {
  't': _ago(ago),
  'o': c,
  'h': c,
  'l': c,
  'c': c,
  'v': 0,
};

/// Fake Bitycle server: metadata from [_metadata] (optionally overridden),
/// candles from [candles] keyed by time_frame. Records every request.
class FakeBitycle {
  FakeBitycle({this.candles = const {}, this.metadataOverride = const {}});

  final Map<String, List<Object?>> candles;
  final Map<String, Object?> metadataOverride;
  final requests = <Uri>[];

  late final client = MockClient((request) async {
    requests.add(request.url);
    final q = request.url.queryParameters;
    if (request.url.path.endsWith('/symbol')) {
      final meta = _metadata[q['symbol']];
      if (meta == null) {
        return http.Response(
          '{"data":null,"message":"","status":"failed"}',
          472,
        );
      }
      return http.Response(
        jsonEncode({
          'status': 'success',
          'data': {...meta, ...metadataOverride},
        }),
        200,
      );
    }
    return http.Response(
      jsonEncode({
        'status': 'success',
        'message': '',
        'data': candles[q['time_frame']] ?? const [],
      }),
      200,
    );
  });

  BitycleClient bitycle() => BitycleClient(client: client, clock: () => _now);

  Iterable<Uri> get priceRequests =>
      requests.where((u) => u.path.endsWith('/widget_data'));
}

void main() {
  group('symbol metadata', () {
    test('splits exchange and ticker the way widget_data expects', () {
      final info = BitycleSymbolInfo.fromJson({
        'status': 'success',
        'data': _metadata['brs:GOLDMELTEDIRT'],
      });
      expect(info.source, 'brs');
      expect(info.ticker, 'GOLDMELTEDIRT');
      expect(info.quote, 'IRT');
    });

    test('picks the smallest supported timeframe per symbol', () {
      BitycleSymbolInfo infoFor(String s) => BitycleSymbolInfo.fromJson({
        'status': 'success',
        'data': _metadata[s],
      });
      expect(infoFor('alpari:XAUUSD').smallestTimeframe, '1m');
      expect(infoFor('bst:USDIRT').smallestTimeframe, '1m');
      // Melted gold has no 1m candles.
      expect(infoFor('brs:GOLDMELTEDIRT').smallestTimeframe, '5m');
      expect(infoFor('brs:GOLDMELTEDIRT').fallbackTimeframe, '1h');
    });

    test('a failed lookup throws', () {
      expect(
        () => BitycleSymbolInfo.fromJson({'status': 'failed', 'data': null}),
        throwsA(isA<BitycleException>()),
      );
    });
  });

  group('latest candle', () {
    final window = (
      notBefore: _now.subtract(const Duration(days: 4)),
      notAfter: _now.add(const Duration(hours: 1)),
    );

    BitycleCandle? latest(Object? rows) => latestCandle(
      rows,
      notBefore: window.notBefore,
      notAfter: window.notAfter,
    );

    test('is chosen by timestamp, not by position in the array', () {
      final c = latest([
        _candle(const Duration(minutes: 2), 3633.84),
        _candle(const Duration(minutes: 1), 3634.50), // newest, not last
        _candle(const Duration(minutes: 3), 3633.62),
      ]);
      expect(c!.close, 3634.50);
      expect(c.time, DateTime.utc(2026, 11, 23, 7, 14, 30));
    });

    test('skips rows with missing or invalid fields', () {
      final c = latest([
        _candle(const Duration(minutes: 5), 268000),
        {'t': _ago(const Duration(minutes: 1))}, // no close
        {'t': 'soon', 'c': 270000}, // non-numeric time
        {'t': _ago(const Duration(minutes: 1)), 'c': '269000'}, // string price
        {'t': _ago(const Duration(minutes: 1)), 'c': 0}, // not a price
        null,
      ]);
      expect(c!.close, 268000);
    });

    test('empty or malformed data gives no candle', () {
      expect(latest(const []), isNull);
      expect(latest(null), isNull);
      expect(latest({'c': 1}), isNull);
    });

    test('ignores stale candles and candles from the future', () {
      expect(latest([_candle(const Duration(days: 5), 3500)]), isNull);
      expect(latest([_candle(const Duration(hours: -2), 3500)]), isNull);
    });
  });

  group('price normalization', () {
    test('USD and IRT (Toman) are kept as returned', () {
      expect(normalizePrice(3633.84, 'USD'), 3633.84);
      expect(normalizePrice(268000, 'IRT'), 268000);
      expect(normalizePrice(101661000, 'IRT'), 101661000);
    });

    test('IRR (Rial) is divided by 10', () {
      expect(normalizePrice(1005660000, 'IRR'), 100566000);
    });

    test('an unknown currency is an error, not a guess', () {
      expect(() => normalizePrice(1, 'EUR'), throwsA(isA<BitycleException>()));
    });

    test('quote keeps the raw API value next to the display value', () {
      final q = BitycleQuote(
        asset: BitycleAsset.meltedGold,
        raw: 1005660000,
        quote: 'IRR',
        time: _now,
        timeframe: '5m',
      );
      expect(q.raw, 1005660000);
      expect(q.value, 100566000);
    });
  });

  group('fetchQuote', () {
    test('requests a small window of the smallest timeframe', () async {
      final fake = FakeBitycle(
        candles: {
          '1m': [
            _candle(const Duration(minutes: 3), 3633.62),
            _candle(const Duration(minutes: 2), 3633.84),
          ],
        },
      );
      final quote = await fake.bitycle().fetchQuote(BitycleAsset.goldOunce);

      expect(quote.raw, 3633.84);
      expect(quote.value, 3633.84); // USD, no conversion
      expect(quote.timeframe, '1m');

      final [request] = fake.priceRequests.toList();
      final q = request.queryParameters;
      expect(request.path, '/c1/api/exchange/widget_data');
      expect(q['symbol'], 'XAUUSD');
      expect(q['source'], 'alpari');
      expect(q['time_frame'], '1m');
      // 15 one-minute candles back, end 1 hour ahead for clock skew (seconds).
      expect(q['start'], '${_ago(const Duration(minutes: 15))}');
      expect(q['end'], '${_ago(const Duration(hours: -1))}');
    });

    test('melted gold uses 5m and is already in Toman', () async {
      final fake = FakeBitycle(
        candles: {
          '5m': [_candle(const Duration(minutes: 10), 101661000)],
        },
      );
      final quote = await fake.bitycle().fetchQuote(BitycleAsset.meltedGold);
      expect(quote.value, 101661000);
      expect(fake.priceRequests.single.queryParameters['time_frame'], '5m');
      expect(
        fake.priceRequests.single.queryParameters['symbol'],
        'GOLDMELTEDIRT',
      );
    });

    test('falls back to a 4-day 1h window when the market is closed', () async {
      // Forex weekend: no 1m candles, last 1h candle is from Friday.
      final fake = FakeBitycle(
        candles: {
          '1h': [
            _candle(const Duration(hours: 60), 3530),
            _candle(const Duration(hours: 58), 3534.74),
          ],
        },
      );
      final quote = await fake.bitycle().fetchQuote(BitycleAsset.goldOunce);

      expect(quote.raw, 3534.74);
      expect(quote.timeframe, '1h');
      final [first, second] = fake.priceRequests.toList();
      expect(first.queryParameters['time_frame'], '1m');
      expect(second.queryParameters['time_frame'], '1h');
      expect(
        second.queryParameters['start'],
        '${_ago(const Duration(days: 4))}',
      );
    });

    test('throws when there is no price within 4 days', () async {
      final fake = FakeBitycle(
        candles: {
          '1h': [_candle(const Duration(days: 6), 3400)],
        },
      );
      await expectLater(
        fake.bitycle().fetchQuote(BitycleAsset.goldOunce),
        throwsA(isA<BitycleException>()),
      );
    });

    test('caches symbol metadata between price requests', () async {
      final fake = FakeBitycle(
        candles: {
          '1m': [_candle(const Duration(minutes: 1), 268000)],
        },
      );
      final client = fake.bitycle();
      await client.fetchQuote(BitycleAsset.dollar);
      await client.fetchQuote(BitycleAsset.dollar);
      await client.fetchQuote(BitycleAsset.dollar);

      final lookups = fake.requests.where((u) => u.path.endsWith('/symbol'));
      expect(lookups.single.queryParameters['symbol'], 'bst:USDIRT');
      expect(fake.priceRequests, hasLength(3));
    });

    test('refuses a symbol whose quote currency changed', () async {
      final fake = FakeBitycle(metadataOverride: {'quote': 'EUR'});
      await expectLater(
        fake.bitycle().fetchQuote(BitycleAsset.dollar),
        throwsA(isA<BitycleException>()),
      );
    });

    test('refuses an unverified price factor', () async {
      final fake = FakeBitycle(metadataOverride: {'factor': 0.001});
      await expectLater(
        fake.bitycle().fetchQuote(BitycleAsset.goldOunce),
        throwsA(isA<BitycleException>()),
      );
    });

    test('an empty response body is an error', () async {
      final client = BitycleClient(
        client: MockClient((_) async => http.Response('', 200)),
        clock: () => _now,
      );
      await expectLater(
        client.fetchQuote(BitycleAsset.goldOunce),
        throwsA(isA<BitycleException>()),
      );
    });
  });

  group('combinePrices', () {
    const tgju = Prices(
      ounce: 1, // tgju's ounce and dollar are not used
      dollar: 1,
      gold18: 23458400,
      gold24: 31277500,
    );
    BitycleQuote quote(BitycleAsset a, double raw, String currency) =>
        BitycleQuote(
          asset: a,
          raw: raw,
          quote: currency,
          time: _now,
          timeframe: '1m',
        );

    test('ounce, dollar and melted gold from Bitycle; 18k/24k from tgju', () {
      final p = combinePrices(
        tgju: tgju,
        ounce: quote(BitycleAsset.goldOunce, 3633.84, 'USD'),
        dollar: quote(BitycleAsset.dollar, 268000, 'IRT'),
        meltedGold: quote(BitycleAsset.meltedGold, 101661000, 'IRT'),
      );
      expect(p.ounce, 3633.84);
      expect(p.dollar, 268000);
      expect(p.meltedGold, 101661000);
      expect(p.gold18, 23458400);
      expect(p.gold24, 31277500);
    });

    test('melted gold is optional', () {
      final p = combinePrices(
        tgju: tgju,
        ounce: quote(BitycleAsset.goldOunce, 3633.84, 'USD'),
        dollar: quote(BitycleAsset.dollar, 268000, 'IRT'),
      );
      expect(p.meltedGold, isNull);
    });
  });
}
