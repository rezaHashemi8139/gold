package com.tala.tala.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tala.tala.JewelryPrice
import com.tala.tala.R
import com.tala.tala.calculateJewelryPrice
import com.tala.tala.formatDecimalInput
import com.tala.tala.formatNumber
import com.tala.tala.formatPercent
import com.tala.tala.formatThousandsInput
import com.tala.tala.parseNumber
import com.tala.tala.read
import com.tala.tala.store
import com.tala.tala.write
import kotlinx.coroutines.launch

/** One input of the calculator. */
private class NumberInput(
    /**
     * The input is saved under this key, so the last calculation is still
     * there after the app is closed and reopened.
     */
    savedName: String,
    val label: String,
    val suffix: String,
    val hint: String? = null,
    val keyboard: KeyboardType = KeyboardType.Decimal,
    /** Shows Persian digits whatever keyboard the user types with. */
    val format: (old: String, new: String) -> String = ::formatDecimalInput,
) {
    val key = stringPreferencesKey(savedName)
    var value by mutableStateOf(TextFieldValue())
        private set

    val number: Double? get() = parseNumber(value.text)

    fun set(text: String) {
        value = TextFieldValue(text, TextRange(text.length))
    }

    /** Returns whether the text changed (and not just the cursor position). */
    fun onInput(new: TextFieldValue): Boolean {
        if (new.text == value.text) {
            value = new
            return false
        }
        val text = format(value.text, new.text)
        // A rejected character leaves everything as it was, cursor included.
        if (text == value.text && new.text.length > text.length) return false
        set(text)
        return true
    }
}

private class CalculatorState {
    val boardPrice = NumberInput(
        "calc_board_price",
        label = "قیمت تابلو",
        suffix = "تومان / گرم",
        keyboard = KeyboardType.Number,
        format = ::formatThousandsInput,
    )
    val weight = NumberInput("calc_weight", "وزن", suffix = "گرم", hint = "۱")
    val wage = NumberInput("calc_wage", "اجرت", suffix = "٪")
    val profit = NumberInput("calc_profit", "سود", suffix = "٪")
    val tax = NumberInput("calc_tax", "مالیات", suffix = "٪")

    val all = listOf(boardPrice, weight, wage, profit, tax)
}

/** Gold jewelry price calculator: board price, weight, wage, profit and tax. */
@Composable
fun CalculatorPage(onMenu: () -> Unit, onBack: () -> Unit) {
    val store = LocalContext.current.store
    val scope = rememberCoroutineScope()
    val state = remember { CalculatorState() }

    LaunchedEffect(Unit) {
        for (input in state.all) {
            val saved = store.read(input.key)
            // Don't overwrite anything the user typed while we were loading.
            if (saved != null && input.value.text.isEmpty()) input.set(saved)
        }
    }

    fun save() {
        val texts = state.all.map { it.key to it.value.text }.toTypedArray()
        scope.launch { store.write { prefs -> prefs.putAll(*texts) } }
    }

    fun reset() {
        state.all.forEach { it.set("") }
        scope.launch { store.write { prefs -> state.all.forEach { prefs.remove(it.key) } } }
    }

    Page("ماشین حساب طلا", onMenu, onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            NumberField(state.boardPrice, ::save)
            Spacer(Modifier.height(12.dp))
            NumberField(state.weight, ::save)
            Spacer(Modifier.height(12.dp))
            Row {
                NumberField(state.wage, ::save, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                NumberField(state.profit, ::save, Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                NumberField(state.tax, ::save, Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            val boardPrice = state.boardPrice.number
            if (boardPrice == null) {
                AppText(
                    "قیمت تابلو را وارد کنید",
                    Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                ResultCard(
                    boardPrice = boardPrice,
                    weight = state.weight.number ?: 1.0,
                    wagePercent = state.wage.number ?: 0.0,
                    profitPercent = state.profit.number ?: 0.0,
                    taxPercent = state.tax.number ?: 0.0,
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(
                ::reset,
                Modifier.align(Alignment.CenterHorizontally),
                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary,
                ),
                contentPadding = PaddingValues(start = 16.dp, end = 24.dp),
            ) {
                Icon(painterResource(R.drawable.ic_restart_alt), null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                AppText("پاک کردن فرم")
            }
        }
    }
}

@Composable
private fun NumberField(input: NumberInput, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val interactions = remember { MutableInteractionSource() }
    // Material's OutlinedTextField adds space above the border for the label;
    // building it from its parts keeps the border at the top.
    BasicTextField(
        value = input.value,
        onValueChange = { if (input.onInput(it)) onChange() },
        modifier = modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(
            keyboardType = input.keyboard,
            imeAction = ImeAction.Done,
        ),
        singleLine = true,
        interactionSource = interactions,
        cursorBrush = SolidColor(colors.primary),
        decorationBox = { textField ->
            OutlinedTextFieldDefaults.DecorationBox(
                value = input.value.text,
                innerTextField = textField,
                enabled = true,
                singleLine = true,
                visualTransformation = VisualTransformation.None,
                interactionSource = interactions,
                label = { AppText(input.label) },
                placeholder = input.hint?.let { { AppText(it) } },
                suffix = { AppText(input.suffix, style = MaterialTheme.typography.bodyLarge) },
                // The text is centered in the 56dp minimum height set above.
                contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 15.dp, bottom = 15.dp),
            )
        },
    )
}

@Composable
private fun ResultCard(
    boardPrice: Double,
    weight: Double,
    wagePercent: Double,
    profitPercent: Double,
    taxPercent: Double,
) {
    val price: JewelryPrice =
        calculateJewelryPrice(boardPrice, weight, wagePercent, profitPercent, taxPercent)
    val type = MaterialTheme.typography
    AppCard(Modifier.padding(4.dp)) {
        Column(Modifier.padding(16.dp)) {
            ResultRow("ارزش طلا (${formatPercent(weight)} گرم)", price.goldValue)
            ResultRow("اجرت (${formatPercent(wagePercent)}٪)", price.wage)
            ResultRow("سود (${formatPercent(profitPercent)}٪)", price.profit)
            ResultRow("مالیات (${formatPercent(taxPercent)}٪ از اجرت و سود)", price.tax)
            AppDivider(height = 24)
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppText("جمع کل", style = type.titleMedium)
                Spacer(Modifier.weight(1f))
                Box(Modifier.weight(1f, fill = false)) {
                    ScaleDown {
                        AppText(
                            formatNumber(price.total),
                            color = MaterialTheme.colorScheme.primary,
                            style = type.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                AppText("تومان", style = type.bodyMedium)
            }
        }
    }
}

@Composable
private fun ResultRow(label: String, amount: Double) {
    Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        AppText(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        AppText("${formatNumber(amount)} تومان", style = MaterialTheme.typography.bodyMedium)
    }
}
