import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;

import 'bitycle.dart';

const pricesUrl =
    'https://call3.tgju.org/ajax.json?rev=o03mxECOXPKBXjQI9T3xXR2JlVZtatesyY7hCclie4UbhPeeL7lYa6GgxalL';

class Prices {
  const Prices({
    required this.ounce,
    required this.dollar,
    required this.gold18,
    required this.gold24,
    this.meltedGold,
  });

  /// Gold ounce price in US dollars. From Bitycle (`alpari:XAUUSD`) when
  /// loaded by [fetchPrices].
  final double ounce;

  /// US dollar in Toman. From Bitycle (`bst:USDIRT`) when loaded by
  /// [fetchPrices].
  final double dollar;

  /// Market price of 18k gold, per gram, in Toman. From tgju.
  final double gold18;

  /// Market price of 24k gold, per gram, in Toman. From tgju.
  final double gold24;

  /// Cash melted gold (طلای آب‌شده نقدی), per mithqal, in Toman. From Bitycle
  /// (`brs:GOLDMELTEDIRT`); null when it couldn't be loaded.
  final double? meltedGold;

  static const gramsPerTroyOunce = 31.1034768;
  static const purity18k = 0.750; // 18 karat = 750 parts gold per 1000

  /// Intrinsic price of one gram of pure (24k) gold in Toman:
  /// ounce × dollar ÷ 31.1035.
  double get realGold24 => ounce * dollar / gramsPerTroyOunce;

  /// Intrinsic 18k price per gram: the 24k price × 0.750.
  double get realGold18 => realGold24 * purity18k;

  /// Parses the tgju response (the existing gold price API).
  factory Prices.fromJson(Map<String, dynamic> json) {
    final current = json['current'] as Map<String, dynamic>;
    return Prices(
      ounce: _price(current, 'ons'),
      dollar: _price(current, 'price_dollar_rl') / 10,
      gold18: _price(current, 'geram18') / 10,
      gold24: _price(current, 'geram24') / 10,
    );
  }

  /// Reads `current[key].p`, e.g. "231,654,000", and strips the commas.
  static double _price(Map<String, dynamic> current, String key) {
    final raw = (current[key] as Map<String, dynamic>)['p'].toString();
    return double.parse(raw.replaceAll(',', ''));
  }
}

/// Difference between the market price and the calculated real price.
class Bubble {
  const Bubble({required this.market, required this.real});

  final double market;
  final double real;

  /// In Toman; positive = market is pricier than the real value.
  double get amount => market - real;

  /// As a percentage of the real price.
  double get percent => amount / real * 100;

  bool get isPositive => amount >= 0;
}

/// e.g. "حباب مثبت: ۱۱۱٬۱۹۹ تومان (۰٫۴۸٪)"
String bubbleText(Bubble b) =>
    '${b.isPositive ? 'حباب مثبت' : 'حباب منفی'}: '
    '${formatNumber(b.amount.abs())} تومان '
    '(${formatNumber(b.percent.abs(), decimals: 2)}٪)';

/// Shared so symbol metadata stays cached between refreshes.
final bitycle = BitycleClient();

/// Gold ounce and dollar from Bitycle, 18k/24k gold from tgju, melted gold
/// from Bitycle. All requests run in parallel. Melted gold is optional: if it
/// fails, the other prices (and the hourly notification) still work.
Future<Prices> fetchPrices() async {
  final meltedGold = bitycle
      .fetchQuote(BitycleAsset.meltedGold)
      .then<BitycleQuote?>(
        (q) => q,
        onError: (Object e) {
          debugPrint('Loading melted gold failed: $e');
          return null;
        },
      );
  final results = await Future.wait<Object?>([
    fetchTgjuPrices(),
    bitycle.fetchQuote(BitycleAsset.goldOunce),
    bitycle.fetchQuote(BitycleAsset.dollar),
    meltedGold,
  ]);
  return combinePrices(
    tgju: results[0] as Prices,
    ounce: results[1] as BitycleQuote,
    dollar: results[2] as BitycleQuote,
    meltedGold: results[3] as BitycleQuote?,
  );
}

/// Takes 18k and 24k gold from tgju and the other prices from Bitycle.
Prices combinePrices({
  required Prices tgju,
  required BitycleQuote ounce,
  required BitycleQuote dollar,
  BitycleQuote? meltedGold,
}) => Prices(
  ounce: ounce.value,
  dollar: dollar.value,
  gold18: tgju.gold18,
  gold24: tgju.gold24,
  meltedGold: meltedGold?.value,
);

/// The existing gold price API (tgju), unchanged.
Future<Prices> fetchTgjuPrices() async {
  final response = await http
      .get(
        Uri.parse(pricesUrl),
        // tgju returns 403 for Dart's default "Dart/x.y (dart:io)" user agent.
        headers: const {'User-Agent': 'TalaApp/1.0'},
      )
      .timeout(const Duration(seconds: 20));
  if (response.statusCode != 200) {
    throw Exception('Server returned ${response.statusCode}');
  }
  return Prices.fromJson(jsonDecode(response.body) as Map<String, dynamic>);
}

/// Formats a number in Persian style: 2711600 -> "۲٬۷۱۱٬۶۰۰",
/// and 3535.5 with decimals: 2 -> "۳٬۵۳۵٫۵۰".
String formatNumber(double value, {int decimals = 0}) {
  final parts = value.toStringAsFixed(decimals).split('.');
  final whole = parts[0].replaceAllMapped(
    RegExp(r'\B(?=(\d{3})+(?!\d))'),
    (_) => '٬', // Persian thousands separator
  );
  final text = parts.length > 1 ? '$whole٫${parts[1]}' : whole; // ٫ = decimal
  return toPersianDigits(text);
}

String toPersianDigits(String input) {
  const persian = ['۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹'];
  return input.replaceAllMapped(
    RegExp(r'\d'),
    (m) => persian[int.parse(m[0]!)],
  );
}
