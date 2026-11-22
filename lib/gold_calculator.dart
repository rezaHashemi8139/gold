import 'package:flutter/services.dart';

import 'prices.dart';

/// Price breakdown for a piece of gold jewelry (all amounts in Toman).
class JewelryPrice {
  const JewelryPrice({
    required this.goldValue,
    required this.wage,
    required this.profit,
    required this.tax,
  });

  final double goldValue;
  final double wage;
  final double profit;
  final double tax;

  double get total => goldValue + wage + profit + tax;
}

/// Standard Iranian jewelry pricing:
///   gold value = board price × weight
///   wage (اجرت) = gold value × wage%
///   profit (سود) = (gold value + wage) × profit%
///   tax (مالیات) = (wage + profit) × tax%   — tax is not charged on the gold
JewelryPrice calculateJewelryPrice({
  required double boardPrice,
  double weight = 1,
  double wagePercent = 0,
  double profitPercent = 0,
  double taxPercent = 0,
}) {
  final goldValue = boardPrice * weight;
  final wage = goldValue * wagePercent / 100;
  final profit = (goldValue + wage) * profitPercent / 100;
  final tax = (wage + profit) * taxPercent / 100;
  return JewelryPrice(
    goldValue: goldValue,
    wage: wage,
    profit: profit,
    tax: tax,
  );
}

/// Converts Persian (۰-۹) and Arabic (٠-٩) digits to English digits.
String toLatinDigits(String input) {
  const persian = '۰۱۲۳۴۵۶۷۸۹';
  const arabic = '٠١٢٣٤٥٦٧٨٩';
  final out = StringBuffer();
  for (final ch in input.split('')) {
    var i = persian.indexOf(ch);
    if (i < 0) i = arabic.indexOf(ch);
    out.write(i >= 0 ? '$i' : ch);
  }
  return out.toString();
}

/// Parses user input such as "۲۳٬۰۰۰٬۰۰۰", "7.5" or "۷٫۵". Null if empty/invalid.
double? parseNumber(String input) {
  final cleaned = toLatinDigits(input)
      .replaceAll(RegExp('[٬,\\s]'), '') // thousands separators
      .replaceAll('٫', '.'); // Persian decimal separator
  if (cleaned.isEmpty) return null;
  return double.tryParse(cleaned);
}

/// 7 -> "۷", 7.5 -> "۷٫۵", 7.25 -> "۷٫۲۵"
String formatPercent(double v) {
  final s = v.toStringAsFixed(2).replaceFirst(RegExp(r'\.?0+$'), '');
  return toPersianDigits(s.replaceAll('.', '٫'));
}

/// Shows typed digits in Persian while typing: "3.5" -> "۳٫۵".
/// Allows one decimal point.
class PersianDecimalFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(
    TextEditingValue oldValue,
    TextEditingValue newValue,
  ) {
    final latin = toLatinDigits(newValue.text)
        .replaceAll('٫', '.')
        .replaceAll(RegExp('[^0-9.]'), '');
    if (latin.split('.').length > 2) return oldValue; // second decimal point
    final text = toPersianDigits(latin).replaceAll('.', '٫');
    return TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
  }
}

/// Formats whole numbers while typing: "23000000" -> "۲۳٬۰۰۰٬۰۰۰".
class ThousandsSeparatorFormatter extends TextInputFormatter {
  @override
  TextEditingValue formatEditUpdate(
    TextEditingValue oldValue,
    TextEditingValue newValue,
  ) {
    final digits = toLatinDigits(newValue.text)
        .replaceAll(RegExp('[^0-9]'), '');
    if (digits.isEmpty) return TextEditingValue.empty;
    if (digits.length > 15) return oldValue; // beyond any realistic price
    final text = formatNumber(double.parse(digits));
    return TextEditingValue(
      text: text,
      selection: TextSelection.collapsed(offset: text.length),
    );
  }
}
