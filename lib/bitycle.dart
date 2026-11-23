/// Bitycle public market data, used for exactly three prices:
/// the gold ounce, the US dollar and cash melted gold (طلای آب‌شده نقدی).
/// Every other gold price still comes from tgju (see prices.dart).
///
/// Request flow, per symbol (verified against the live API, Nov 2026):
///
/// 1. `GET /symbol?symbol={exchange}:{ticker}` returns the symbol's metadata:
///    quote currency, supported timeframes and price factor. It is static
///    configuration, so it is cached ([BitycleClient.metadataTtl]) rather
///    than requested before every price.
/// 2. `GET /widget_data?symbol={ticker}&source={exchange}&time_frame=..&start=..&end=..`
///    returns OHLC candles (`t` = candle open time in Unix seconds, `c` =
///    close). The widget's own code sends the same parameters. `symbol` must
///    be the bare ticker: with `alpari:XAUUSD` or without `source` the server
///    returns an empty body; without `time_frame` it returns no candles.
///    `count_back` is ignored, so the response is kept small with a narrow
///    `start`..`end` window instead (≈15 candles, about 1 KB, instead of the
///    default ≈500 candles, about 35 KB).
library;

import 'dart:async';
import 'dart:convert';

import 'package:http/http.dart' as http;

const bitycleBaseUrl = 'https://widget-data.bitycle.com/c1/api/exchange';

/// The three symbols read from Bitycle.
enum BitycleAsset {
  /// Gold spot price, US dollars per troy ounce.
  goldOunce('alpari:XAUUSD', allowedQuotes: {'USD'}),

  /// US dollar price in Iran.
  dollar('bst:USDIRT', allowedQuotes: {'IRT', 'IRR'}),

  /// Cash melted gold, per mithqal (≈4.6083 g). Purity is not stated by the
  /// API, so none is assumed.
  meltedGold('brs:GOLDMELTEDIRT', allowedQuotes: {'IRT', 'IRR'});

  const BitycleAsset(this.symbol, {required this.allowedQuotes});

  /// `{exchange}:{ticker}`, as API 1 expects it.
  final String symbol;

  /// Quote currencies we know how to normalize for this asset. Anything else
  /// means the symbol changed and the price can't be trusted.
  final Set<String> allowedQuotes;
}

class BitycleException implements Exception {
  BitycleException(this.message);
  final String message;

  @override
  String toString() => 'BitycleException: $message';
}

/// Converts a price in the API's quote currency to the app's display unit.
///
/// - `USD`: unchanged (ounce is shown in dollars).
/// - `IRT`: Bitycle's code for **Toman** (its widget labels IRT "tooman" /
///   "تومان", and its values match tgju's Rial prices ÷ 10), so unchanged.
/// - `IRR`: Rial, divided by 10 to get Toman.
double normalizePrice(double raw, String quote) => switch (quote) {
  'USD' || 'IRT' => raw,
  'IRR' => raw / 10,
  _ => throw BitycleException('unknown quote currency "$quote"'),
};

/// Length of a Bitycle timeframe such as `1m`, `5m`, `4h`, `1d`, `1w`;
/// null if the format is not recognized.
Duration? timeframeDuration(String timeframe) {
  final m = RegExp(r'^(\d+)([mhdw])$').firstMatch(timeframe);
  if (m == null) return null;
  final n = int.parse(m[1]!);
  return switch (m[2]) {
    'm' => Duration(minutes: n),
    'h' => Duration(hours: n),
    'd' => Duration(days: n),
    _ => Duration(days: 7 * n),
  };
}

/// The parts of API 1's response that the price request depends on.
class BitycleSymbolInfo {
  const BitycleSymbolInfo({
    required this.id,
    required this.symbol,
    required this.source,
    required this.ticker,
    required this.quote,
    required this.timeframes,
    required this.factor,
  });

  final int id;

  /// e.g. `brs:GOLDMELTEDIRT`
  final String symbol;

  /// widget_data's `source` parameter, e.g. `brs`.
  final String source;

  /// widget_data's `symbol` parameter (no exchange prefix), e.g. `GOLDMELTEDIRT`.
  final String ticker;

  /// e.g. `USD`, `IRT`.
  final String quote;

  /// Supported timeframes, as listed by the API.
  final List<String> timeframes;

  final double factor;

  factory BitycleSymbolInfo.fromJson(Map<String, dynamic> json) {
    if (json['status'] != 'success' || json['data'] is! Map) {
      throw BitycleException('symbol lookup failed: ${json['status']}');
    }
    final d = json['data'] as Map<String, dynamic>;
    final symbol = d['symbol'];
    final exchange = d['exchange'];
    final quote = d['quote'];
    if (symbol is! String || exchange is! String || quote is! String) {
      throw BitycleException('symbol metadata is incomplete');
    }
    // The widget splits "exchange:TICKER" the same way.
    final prefix = '$exchange:';
    if (!symbol.startsWith(prefix)) {
      throw BitycleException('unexpected symbol format "$symbol"');
    }
    final timeframes = [
      for (final tf in (d['timeframes'] as List? ?? const []))
        if (tf is String && timeframeDuration(tf) != null) tf,
    ];
    if (timeframes.isEmpty) {
      throw BitycleException('$symbol lists no usable timeframes');
    }
    return BitycleSymbolInfo(
      id: (d['id'] as num?)?.toInt() ?? 0,
      symbol: symbol,
      source: exchange,
      ticker: symbol.substring(prefix.length),
      quote: quote,
      timeframes: timeframes,
      factor: (d['factor'] as num?)?.toDouble() ?? 1.0,
    );
  }

  List<String> get _byLength => [...timeframes]
    ..sort((a, b) => timeframeDuration(a)!.compareTo(timeframeDuration(b)!));

  /// The freshest timeframe this symbol supports (`1m` for XAUUSD and USDIRT,
  /// `5m` for melted gold). Larger timeframes only include completed candles,
  /// so their newest close can be up to a whole candle older.
  String get smallestTimeframe => _byLength.first;

  /// For the wide look-back used when the market is closed (e.g. the forex
  /// weekend): `1h` if available, keeping 4 days of history to about 3 KB.
  String get fallbackTimeframe => _byLength.firstWhere(
    (tf) => timeframeDuration(tf)! >= const Duration(hours: 1),
    orElse: () => _byLength.last,
  );
}

/// One candle's open time and close price.
class BitycleCandle {
  const BitycleCandle({required this.time, required this.close});

  final DateTime time;

  /// `c`: the close of a finished candle, or the last price of the candle
  /// that is still forming. Of our three symbols only `bst:USDIRT` returns
  /// the forming candle; the others' newest candle is the last finished one.
  final double close;
}

/// Picks the newest valid candle **by timestamp** (not by array position).
///
/// Rows with a missing or non-numeric `t`/`c`, a non-positive price, or a time
/// outside [notBefore]..[notAfter] are ignored. Returns null if nothing is left.
BitycleCandle? latestCandle(
  Object? rows, {
  required DateTime notBefore,
  required DateTime notAfter,
}) {
  if (rows is! List) return null;
  BitycleCandle? best;
  for (final row in rows) {
    if (row is! Map) continue;
    final t = row['t'];
    final c = row['c'];
    if (t is! num || c is! num || !c.isFinite || c <= 0) continue;
    final time = DateTime.fromMillisecondsSinceEpoch(
      t.toInt() * 1000,
      isUtc: true,
    );
    if (time.isBefore(notBefore) || time.isAfter(notAfter)) continue;
    if (best == null || time.isAfter(best.time)) {
      best = BitycleCandle(time: time, close: c.toDouble());
    }
  }
  return best;
}

/// The latest price of one symbol.
class BitycleQuote {
  const BitycleQuote({
    required this.asset,
    required this.raw,
    required this.quote,
    required this.time,
    required this.timeframe,
  });

  final BitycleAsset asset;

  /// The candle's `c` exactly as the API returned it, in [quote] currency.
  final double raw;

  /// The API's quote currency for [raw], e.g. `USD` or `IRT`.
  final String quote;

  /// Open time of the candle the price came from.
  final DateTime time;

  /// Timeframe of that candle.
  final String timeframe;

  /// [raw] in the app's display unit: dollars for the ounce, Toman otherwise.
  double get value => normalizePrice(raw, quote);
}

class BitycleClient {
  BitycleClient({http.Client? client, DateTime Function()? clock})
    : _client = client ?? http.Client(),
      _clock = clock ?? DateTime.now;

  final http.Client _client;
  final DateTime Function() _clock;

  static const requestTimeout = Duration(seconds: 15);

  /// Symbol metadata rarely changes; refresh it once a day.
  static const metadataTtl = Duration(hours: 24);

  /// Oldest price we accept. Covers the forex weekend (XAUUSD has no candles
  /// from Friday ~22:00 to Sunday ~23:00 UTC) plus a holiday.
  static const maxAge = Duration(days: 4);

  /// How far ahead of the device clock a candle may be, and how far past
  /// "now" the request window extends, so a phone whose clock runs a little
  /// slow still gets the newest candles. The server accepts a future `end`.
  static const clockSkew = Duration(hours: 1);

  /// Candles requested in the normal (market open) window. The newest candle
  /// arrives up to 2 candles late, so 15 leaves a safe margin at ~1 KB.
  static const windowCandles = 15;

  final _metadata = <BitycleAsset, ({BitycleSymbolInfo info, DateTime at})>{};

  /// API 1, cached for [metadataTtl]. If a refresh fails, the previous
  /// metadata is kept.
  Future<BitycleSymbolInfo> symbolInfo(BitycleAsset asset) async {
    final cached = _metadata[asset];
    if (cached != null && _clock().difference(cached.at) < metadataTtl) {
      return cached.info;
    }
    try {
      final json = await _getJson('$bitycleBaseUrl/symbol', {
        'symbol': asset.symbol,
      });
      final info = BitycleSymbolInfo.fromJson(json);
      _validate(asset, info);
      _metadata[asset] = (info: info, at: _clock());
      return info;
    } catch (_) {
      if (cached != null) return cached.info;
      rethrow;
    }
  }

  void _validate(BitycleAsset asset, BitycleSymbolInfo info) {
    if (info.symbol != asset.symbol) {
      throw BitycleException('asked for ${asset.symbol}, got ${info.symbol}');
    }
    if (!asset.allowedQuotes.contains(info.quote)) {
      throw BitycleException(
        '${asset.symbol} is now quoted in ${info.quote}, '
        'expected one of ${asset.allowedQuotes}',
      );
    }
    // All three symbols have factor 1.0. What a different factor would mean
    // could not be verified, so refuse it instead of showing a wrong price.
    if (info.factor != 1.0) {
      throw BitycleException(
        '${asset.symbol} has unverified factor ${info.factor}',
      );
    }
  }

  /// The latest available price for [asset].
  ///
  /// Asks for the last [windowCandles] candles of the smallest timeframe. If
  /// that is empty (market closed), looks back [maxAge] with
  /// [BitycleSymbolInfo.fallbackTimeframe]. Throws if neither has a price.
  Future<BitycleQuote> fetchQuote(BitycleAsset asset) async {
    final info = await symbolInfo(asset);
    final now = _clock().toUtc();

    final primary = info.smallestTimeframe;
    var timeframe = primary;
    var candle = await _latest(
      info,
      timeframe,
      start: now.subtract(timeframeDuration(primary)! * windowCandles),
      now: now,
    );
    if (candle == null) {
      timeframe = info.fallbackTimeframe;
      candle = await _latest(
        info,
        timeframe,
        start: now.subtract(maxAge),
        now: now,
      );
    }
    if (candle == null) {
      throw BitycleException(
        'no price for ${asset.symbol} in the last ${maxAge.inDays} days',
      );
    }
    return BitycleQuote(
      asset: asset,
      raw: candle.close,
      quote: info.quote,
      time: candle.time,
      timeframe: timeframe,
    );
  }

  Future<BitycleCandle?> _latest(
    BitycleSymbolInfo info,
    String timeframe, {
    required DateTime start,
    required DateTime now,
  }) async {
    final json = await _getJson('$bitycleBaseUrl/widget_data', {
      'symbol': info.ticker,
      'source': info.source,
      'time_frame': timeframe,
      'start': _seconds(start),
      'end': _seconds(now.add(clockSkew)),
    });
    if (json['status'] != 'success') {
      throw BitycleException('price request failed: ${json['status']}');
    }
    return latestCandle(
      json['data'],
      notBefore: now.subtract(maxAge),
      notAfter: now.add(clockSkew),
    );
  }

  static String _seconds(DateTime t) =>
      (t.millisecondsSinceEpoch ~/ 1000).toString();

  Future<Map<String, dynamic>> _getJson(
    String url,
    Map<String, String> params,
  ) async {
    final response = await _client
        .get(Uri.parse(url).replace(queryParameters: params))
        .timeout(requestTimeout);
    if (response.statusCode != 200) {
      throw BitycleException('server returned ${response.statusCode}');
    }
    // An unknown symbol/source combination gives an empty 200 body.
    if (response.body.isEmpty) throw BitycleException('empty response');
    final json = jsonDecode(response.body);
    if (json is! Map<String, dynamic>) {
      throw BitycleException('unexpected response');
    }
    return json;
  }
}
