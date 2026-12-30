package com.tala.tala

import com.tala.tala.ui.formatTime
import java.util.GregorianCalendar
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PricesTest {
    private val prices = Prices(
        ounce = 3535.0,
        dollar = 271160.0,
        gold18 = 23165400.0,
        gold24 = 30900000.0,
    )

    @Test
    fun `parses API values with commas and converts Rial to Toman`() {
        val json = """{"current": {
            "ons": {"p": "3,535.00"},
            "price_dollar_rl": {"p": "2,711,600"},
            "geram18": {"p": "231,654,000"},
            "geram24": {"p": "308,888,000"}
        }}"""
        assertEquals(
            Prices(3535.0, 271160.0, 23165400.0, 30888800.0),
            Prices.fromJson(JSONObject(json)),
        )
    }

    @Test
    fun `calculates real gold prices from ounce and dollar`() {
        // 24k: 3535 $/oz × 271,160 T/$ ÷ 31.1034768 g/oz
        assertEquals(30818117.41, prices.realGold24, 0.01)
        assertEquals(23113588.06, prices.realGold18, 0.01)
    }

    @Test
    fun `bubble is market minus real price`() {
        val positive = Bubble(market = 30900000.0, real = 30818117.41)
        assertEquals(81882.59, positive.amount, 0.01)
        assertEquals(0.2657, positive.percent, 0.0001)
        assertTrue(positive.isPositive)
        assertEquals("حباب مثبت ۰٫۲۷٪\n۸۱٬۸۸۳ تومان", positive.shortText())

        val negative = Bubble(market = 23000000.0, real = 23113588.06)
        assertFalse(negative.isPositive)
        assertTrue(negative.text().startsWith("حباب منفی"))
    }

    @Test
    fun `18k notification shows market price, real price and bubble`() {
        assertEquals(
            NotificationText(
                "طلای ۱۸ عیار: ۲۳٬۱۶۵٬۴۰۰ تومان",
                "قیمت واقعی: ۲۳٬۱۱۳٬۵۸۸ تومان\nحباب مثبت: ۵۱٬۸۱۲ تومان (۰٫۲۲٪)",
            ),
            gold18NotificationText(prices),
        )
    }

    @Test
    fun `negative bubble alert shows market price, real price and bubble`() {
        assertEquals(
            NotificationText(
                "حباب طلای ۱۸ عیار منفی شد!",
                "قیمت بازار: ۲۳٬۰۰۰٬۰۰۰ تومان\n" +
                    "قیمت واقعی: ۲۳٬۱۱۳٬۵۸۸ تومان\n" +
                    "حباب منفی: ۱۱۳٬۵۸۸ تومان (۰٫۴۹٪)",
            ),
            negativeBubbleAlertText(prices.copy(gold18 = 23000000.0)),
        )
    }

    @Test
    fun `negative bubble alerts once, then re-arms when positive`() {
        val negative = Bubble(market = 23000000.0, real = 23113588.0)
        val positive = Bubble(market = 23200000.0, real = 23113588.0)
        assertEquals(BubbleDecision(true, true), negativeBubbleDecision(negative, false))
        assertEquals(BubbleDecision(false, true), negativeBubbleDecision(negative, true))
        assertEquals(BubbleDecision(false, false), negativeBubbleDecision(positive, true))
    }

    @Test
    fun `formatNumber uses Persian digits and separators`() {
        assertEquals("۲۳٬۱۶۵٬۴۰۰", formatNumber(23165400.0))
        assertEquals("۳٬۵۳۵٫۰۰", formatNumber(3535.0, 2))
        assertEquals("۹۹۹", formatNumber(999.0))
    }

    @Test
    fun `formatTime pads and uses Persian digits`() {
        assertEquals("۱۳:۰۵:۰۹", formatTime(GregorianCalendar(2026, 0, 1, 13, 5, 9).timeInMillis))
    }
}
