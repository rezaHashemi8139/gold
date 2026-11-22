import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../gold_calculator.dart';
import '../prices.dart';
import '../widgets/app_drawer.dart';

/// Gold jewelry price calculator: board price, weight, wage, profit and tax.
class CalculatorPage extends StatefulWidget {
  const CalculatorPage({super.key});

  @override
  State<CalculatorPage> createState() => _CalculatorPageState();
}

class _CalculatorPageState extends State<CalculatorPage> {
  final _boardPrice = TextEditingController();
  final _weight = TextEditingController();
  final _wage = TextEditingController();
  final _profit = TextEditingController();
  final _tax = TextEditingController();
  final _prefs = SharedPreferencesAsync();

  /// Each field with the key it is saved under, so the last calculation is
  /// still there after the app is closed and reopened.
  late final _fields = {
    'calc_board_price': _boardPrice,
    'calc_weight': _weight,
    'calc_wage': _wage,
    'calc_profit': _profit,
    'calc_tax': _tax,
  };

  @override
  void initState() {
    super.initState();
    _restore();
  }

  Future<void> _restore() async {
    for (final MapEntry(key: key, value: controller) in _fields.entries) {
      final saved = await _prefs.getString(key);
      // Don't overwrite anything the user typed while we were loading.
      if (saved != null && controller.text.isEmpty) controller.text = saved;
    }
    if (mounted) setState(() {});
  }

  Future<void> _save() async {
    for (final MapEntry(key: key, value: controller) in _fields.entries) {
      await _prefs.setString(key, controller.text);
    }
  }

  void _reset() {
    for (final controller in _fields.values) {
      controller.clear();
    }
    setState(() {});
    _prefs.clear(allowList: _fields.keys.toSet());
  }

  @override
  void dispose() {
    for (final c in _fields.values) {
      c.dispose();
    }
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final boardPrice = parseNumber(_boardPrice.text);
    final weight = parseNumber(_weight.text) ?? 1;
    final wage = parseNumber(_wage.text) ?? 0;
    final profit = parseNumber(_profit.text) ?? 0;
    final tax = parseNumber(_tax.text) ?? 0;

    return Scaffold(
      appBar: AppBar(
        title: const Text('ماشین حساب طلا'),
        backgroundColor: Theme.of(context).colorScheme.inversePrimary,
      ),
      // endDrawer = the ☰ button on the left in a right-to-left app.
      endDrawer: const AppDrawer(),
      body: ListView(
        padding: const EdgeInsets.all(16),
        children: [
          _NumberField(
            controller: _boardPrice,
            label: 'قیمت تابلو',
            suffix: 'تومان / گرم',
            formatter: ThousandsSeparatorFormatter(),
            onChanged: _recalculate,
          ),
          const SizedBox(height: 12),
          _NumberField(
            controller: _weight,
            label: 'وزن',
            hint: '۱',
            suffix: 'گرم',
            decimal: true,
            onChanged: _recalculate,
          ),
          const SizedBox(height: 12),
          Row(
            children: [
              Expanded(
                child: _NumberField(
                  controller: _wage,
                  label: 'اجرت',
                  suffix: '٪',
                  decimal: true,
                  onChanged: _recalculate,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _NumberField(
                  controller: _profit,
                  label: 'سود',
                  suffix: '٪',
                  decimal: true,
                  onChanged: _recalculate,
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: _NumberField(
                  controller: _tax,
                  label: 'مالیات',
                  suffix: '٪',
                  decimal: true,
                  onChanged: _recalculate,
                ),
              ),
            ],
          ),
          const SizedBox(height: 20),
          if (boardPrice == null)
            const Center(child: Text('قیمت تابلو را وارد کنید'))
          else
            _ResultCard(
              price: calculateJewelryPrice(
                boardPrice: boardPrice,
                weight: weight,
                wagePercent: wage,
                profitPercent: profit,
                taxPercent: tax,
              ),
              weight: weight,
              wagePercent: wage,
              profitPercent: profit,
              taxPercent: tax,
            ),
          const SizedBox(height: 16),
          Center(
            child: OutlinedButton.icon(
              onPressed: _reset,
              icon: const Icon(Icons.restart_alt),
              label: const Text('پاک کردن فرم'),
            ),
          ),
        ],
      ),
    );
  }

  void _recalculate(String _) {
    setState(() {});
    _save();
  }
}

class _NumberField extends StatelessWidget {
  const _NumberField({
    required this.controller,
    required this.label,
    required this.suffix,
    required this.onChanged,
    this.hint,
    this.decimal = false,
    this.formatter,
  });

  final TextEditingController controller;
  final String label;
  final String suffix;
  final String? hint;
  final bool decimal;
  final TextInputFormatter? formatter;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: controller,
      onChanged: onChanged,
      keyboardType: TextInputType.numberWithOptions(decimal: decimal),
      inputFormatters: [
        // Shows Persian digits whatever keyboard the user types with.
        formatter ?? PersianDecimalFormatter(),
      ],
      decoration: InputDecoration(
        labelText: label,
        hintText: hint,
        suffixText: suffix,
        border: const OutlineInputBorder(),
      ),
    );
  }
}

class _ResultCard extends StatelessWidget {
  const _ResultCard({
    required this.price,
    required this.weight,
    required this.wagePercent,
    required this.profitPercent,
    required this.taxPercent,
  });

  final JewelryPrice price;
  final double weight;
  final double wagePercent;
  final double profitPercent;
  final double taxPercent;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(16),
        child: Column(
          children: [
            _row(
              'ارزش طلا (${formatPercent(weight)} گرم)',
              price.goldValue,
              theme,
            ),
            _row('اجرت (${formatPercent(wagePercent)}٪)', price.wage, theme),
            _row('سود (${formatPercent(profitPercent)}٪)', price.profit, theme),
            _row(
              'مالیات (${formatPercent(taxPercent)}٪ از اجرت و سود)',
              price.tax,
              theme,
            ),
            const Divider(height: 24),
            Row(
              children: [
                Text('جمع کل', style: theme.textTheme.titleMedium),
                const Spacer(),
                Flexible(
                  child: FittedBox(
                    fit: BoxFit.scaleDown,
                    child: Text(
                      formatNumber(price.total),
                      style: theme.textTheme.headlineSmall?.copyWith(
                        fontWeight: FontWeight.bold,
                        color: theme.colorScheme.primary,
                      ),
                    ),
                  ),
                ),
                const SizedBox(width: 4),
                Text('تومان', style: theme.textTheme.bodyMedium),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _row(String label, double amount, ThemeData theme) {
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 4),
      child: Row(
        children: [
          Expanded(child: Text(label, style: theme.textTheme.bodyMedium)),
          Text(
            '${formatNumber(amount)} تومان',
            style: theme.textTheme.bodyMedium,
          ),
        ],
      ),
    );
  }
}
