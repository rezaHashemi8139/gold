package com.tala.tala

import android.util.Log
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject

const val TAG = "Tala"

const val PRICES_URL =
    "https://call3.tgju.org/ajax.json?rev=o03mxECOXPKBXjQI9T3xXR2JlVZtatesyY7hCclie4UbhPeeL7lYa6GgxalL"

data class Prices(
    /** Gold ounce price in US dollars. From Bitycle (`alpari:XAUUSD`). */
    val ounce: Double,
    /** US dollar in Toman. From Bitycle (`bst:USDIRT`). */
    val dollar: Double,
    /** Market price of 18k gold, per gram, in Toman. From tgju. */
    val gold18: Double,
    /** Market price of 24k gold, per gram, in Toman. From tgju. */
    val gold24: Double,
    /**
     * Cash melted gold (طلای آب‌شده نقدی), per mithqal, in Toman. From Bitycle
     * (`brs:GOLDMELTEDIRT`); null when it couldn't be loaded.
     */
    val meltedGold: Double? = null,
) {
    /**
     * Intrinsic price of one gram of pure (24k) gold in Toman:
     * ounce × dollar ÷ 31.1035.
     */
    val realGold24: Double get() = ounce * dollar / GRAMS_PER_TROY_OUNCE

    /** Intrinsic 18k price per gram: the 24k price × 0.750. */
    val realGold18: Double get() = realGold24 * PURITY_18K

    /** Market price of 18k gold against its real price. */
    val bubble18: Bubble get() = Bubble(market = gold18, real = realGold18)

    val bubble24: Bubble get() = Bubble(market = gold24, real = realGold24)

    companion object {
        const val GRAMS_PER_TROY_OUNCE = 31.1034768
        const val PURITY_18K = 0.750 // 18 karat = 750 parts gold per 1000

        /** Parses the tgju response. Its Iranian prices are in Rial. */
        fun fromJson(json: JSONObject): Prices {
            val current = json.getJSONObject("current")

            // e.g. "231,654,000"
            fun price(key: String) =
                current.getJSONObject(key).get("p").toString().replace(",", "").toDouble()

            return Prices(
                ounce = price("ons"),
                dollar = price("price_dollar_rl") / 10,
                gold18 = price("geram18") / 10,
                gold24 = price("geram24") / 10,
            )
        }
    }
}

/** Difference between the market price and the calculated real price. */
data class Bubble(val market: Double, val real: Double) {
    /** In Toman; positive = market is pricier than the real value. */
    val amount: Double get() = market - real

    /** As a percentage of the real price. */
    val percent: Double get() = amount / real * 100

    val isPositive: Boolean get() = amount >= 0

    private val label get() = if (isPositive) "حباب مثبت" else "حباب منفی"

    /** e.g. "حباب مثبت: ۱۱۱٬۱۹۹ تومان (۰٫۴۸٪)" */
    fun text() = "$label: ${formatNumber(abs(amount))} تومان (${formatNumber(abs(percent), 2)}٪)"

    /**
     * Compact two-line text for the small tiles, e.g.
     * "حباب مثبت ۰٫۶۵٪\n۱۴۹٬۵۴۷ تومان"
     */
    fun shortText() = "$label ${formatNumber(abs(percent), 2)}٪\n${formatNumber(abs(amount))} تومان"
}

/** Shared so symbol metadata stays cached between refreshes. */
private val bitycle = BitycleClient()

/**
 * Gold ounce and dollar from Bitycle, 18k/24k gold from tgju, melted gold
 * from Bitycle. All requests run in parallel. Melted gold is optional: if it
 * fails, the other prices (and the notifications) still work.
 */
suspend fun fetchPrices(): Prices = coroutineScope {
    val tgju = async { fetchTgjuPrices() }
    val ounce = async { bitycle.fetchQuote(BitycleAsset.GOLD_OUNCE) }
    val dollar = async { bitycle.fetchQuote(BitycleAsset.DOLLAR) }
    val meltedGold = async {
        try {
            bitycle.fetchQuote(BitycleAsset.MELTED_GOLD)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Loading melted gold failed", e)
            null
        }
    }
    combinePrices(tgju.await(), ounce.await(), dollar.await(), meltedGold.await())
}

/** Takes 18k and 24k gold from tgju and the other prices from Bitycle. */
fun combinePrices(
    tgju: Prices,
    ounce: BitycleQuote,
    dollar: BitycleQuote,
    meltedGold: BitycleQuote? = null,
) = Prices(
    ounce = ounce.value,
    dollar = dollar.value,
    gold18 = tgju.gold18,
    gold24 = tgju.gold24,
    meltedGold = meltedGold?.value,
)

private suspend fun fetchTgjuPrices(): Prices {
    val response = UrlConnectionHttp.get(
        PRICES_URL,
        // tgju returns 403 for some default user agents.
        headers = mapOf("User-Agent" to "TalaApp/1.0"),
        timeoutMs = 20_000,
    )
    check(response.status == 200) { "tgju returned ${response.status}" }
    return Prices.fromJson(JSONObject(response.body))
}

private val thousands = Regex("""\B(?=(\d{3})+(?!\d))""")

/**
 * Formats a number in Persian style: 2711600 -> "۲٬۷۱۱٬۶۰۰",
 * and 3535.5 with decimals = 2 -> "۳٬۵۳۵٫۵۰".
 */
fun formatNumber(value: Double, decimals: Int = 0): String {
    if (!value.isFinite()) return value.toString()
    val parts = BigDecimal(value).setScale(decimals, RoundingMode.HALF_UP).toPlainString().split('.')
    val whole = parts[0].replace(thousands, "٬") // Persian thousands separator
    return toPersianDigits(if (parts.size > 1) "$whole٫${parts[1]}" else whole)
}

fun toPersianDigits(input: String): String =
    input.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("")
