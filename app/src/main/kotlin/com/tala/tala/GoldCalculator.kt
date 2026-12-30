package com.tala.tala

/** Price breakdown for a piece of gold jewelry (all amounts in Toman). */
data class JewelryPrice(
    val goldValue: Double,
    val wage: Double,
    val profit: Double,
    val tax: Double,
) {
    val total: Double get() = goldValue + wage + profit + tax
}

/**
 * Standard Iranian jewelry pricing:
 *   gold value = board price × weight
 *   wage (اجرت) = gold value × wage%
 *   profit (سود) = (gold value + wage) × profit%
 *   tax (مالیات) = (wage + profit) × tax%   — tax is not charged on the gold
 */
fun calculateJewelryPrice(
    boardPrice: Double,
    weight: Double = 1.0,
    wagePercent: Double = 0.0,
    profitPercent: Double = 0.0,
    taxPercent: Double = 0.0,
): JewelryPrice {
    val goldValue = boardPrice * weight
    val wage = goldValue * wagePercent / 100
    val profit = (goldValue + wage) * profitPercent / 100
    val tax = (wage + profit) * taxPercent / 100
    return JewelryPrice(goldValue, wage, profit, tax)
}

/** Converts Persian (۰-۹) and Arabic (٠-٩) digits to English digits. */
fun toLatinDigits(input: String): String = input.map {
    when (it) {
        in '۰'..'۹' -> '0' + (it - '۰')
        in '٠'..'٩' -> '0' + (it - '٠')
        else -> it
    }
}.joinToString("")

private val separators = Regex("""[٬,\s]""")
private val plainNumber = Regex("""-?(\d+\.?\d*|\.\d+)""")

/** Parses user input such as "۲۳٬۰۰۰٬۰۰۰", "7.5" or "۷٫۵". Null if empty/invalid. */
fun parseNumber(input: String): Double? =
    toLatinDigits(input)
        .replace(separators, "")
        .replace('٫', '.') // Persian decimal separator
        .takeIf(plainNumber::matches)
        ?.toDoubleOrNull()

/** 7 -> "۷", 7.5 -> "۷٫۵", 7.25 -> "۷٫۲۵" */
fun formatPercent(value: Double): String {
    if (!value.isFinite()) return value.toString()
    val text = java.math.BigDecimal(value)
        .setScale(2, java.math.RoundingMode.HALF_UP)
        .toPlainString()
        .replace(Regex("""\.?0+$"""), "")
    return toPersianDigits(text.replace('.', '٫'))
}

/**
 * Shows typed digits in Persian while typing: "3.5" -> "۳٫۵".
 * Allows one decimal point: a second one keeps [old].
 */
fun formatDecimalInput(old: String, new: String): String {
    val latin = toLatinDigits(new).replace('٫', '.').filter { it in '0'..'9' || it == '.' }
    if (latin.count { it == '.' } > 1) return old
    return toPersianDigits(latin).replace('.', '٫')
}

/** Formats whole numbers while typing: "23000000" -> "۲۳٬۰۰۰٬۰۰۰". */
fun formatThousandsInput(old: String, new: String): String {
    val digits = toLatinDigits(new).filter { it in '0'..'9' }
    if (digits.isEmpty()) return ""
    if (digits.length > 15) return old // beyond any realistic price
    return formatNumber(digits.toDouble())
}
