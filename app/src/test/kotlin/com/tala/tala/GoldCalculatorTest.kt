package com.tala.tala

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoldCalculatorTest {
    @Test
    fun `gold + wage + profit + tax, with tax only on wage and profit`() {
        val p = calculateJewelryPrice(
            boardPrice = 10000000.0,
            weight = 2.0,
            wagePercent = 20.0,
            profitPercent = 7.0,
            taxPercent = 10.0,
        )
        assertEquals(20000000.0, p.goldValue, 0.0)
        assertEquals(4000000.0, p.wage, 0.0)
        assertEquals(1680000.0, p.profit, 0.001) // 7% of (gold + wage)
        assertEquals(568000.0, p.tax, 0.001) // 10% of (wage + profit)
        assertEquals(26248000.0, p.total, 0.001)
    }

    @Test
    fun `empty percentages mean zero, weight defaults to 1 gram`() {
        assertEquals(23000000.0, calculateJewelryPrice(boardPrice = 23000000.0).total, 0.0)
    }

    @Test
    fun `parses Persian, Arabic and English digits and separators`() {
        assertEquals(23000000.0, parseNumber("۲۳٬۰۰۰٬۰۰۰"))
        assertEquals(23000000.0, parseNumber("23,000,000"))
        assertEquals(7.5, parseNumber("۷٫۵"))
        assertEquals(7.5, parseNumber("٧.٥"))
        assertEquals(5.0, parseNumber("۵٫")) // still typing
        assertEquals(0.5, parseNumber("٫۵"))
        for (invalid in listOf("", "abc", "٫", "7d")) assertNull(invalid, parseNumber(invalid))
    }

    @Test
    fun `decimal fields show Persian digits and allow one decimal point`() {
        assertEquals("۳٫۵", formatDecimalInput("", "3.5"))
        assertEquals("۷٫۲۵", formatDecimalInput("", "۷٫۲۵"))
        assertEquals("۳٫۵", formatDecimalInput("۳٫۵", "۳٫۵.")) // second point rejected
    }

    @Test
    fun `whole number fields add separators and stop at 15 digits`() {
        assertEquals("۲۳٬۰۰۰٬۰۰۰", formatThousandsInput("", "23000000"))
        assertEquals("", formatThousandsInput("۱", "abc"))
        assertEquals("old", formatThousandsInput("old", "1234567890123456"))
    }

    @Test
    fun `formatPercent trims trailing zeros`() {
        assertEquals("۷", formatPercent(7.0))
        assertEquals("۷٫۵", formatPercent(7.5))
        assertEquals("۷٫۲۵", formatPercent(7.25))
        assertEquals("۱۰۰", formatPercent(100.0))
        assertEquals("۰", formatPercent(0.0))
    }
}
