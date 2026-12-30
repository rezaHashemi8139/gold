package com.tala.tala

import java.net.URI
import java.net.URLDecoder
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

private const val NOW = 1_795_418_130_000L // 2026-11-23 07:15:30 UTC

private fun ago(d: Duration) = (NOW - d.inWholeMilliseconds) / 1000

private fun candle(ago: Duration, close: Number) =
    JSONObject(mapOf("t" to ago(ago), "o" to close, "h" to close, "l" to close, "c" to close, "v" to 0))

/** Real API 1 responses (trimmed to the fields we read), Nov 2026. */
private fun metadata(symbol: String, smallest: String) = JSONObject(
    mapOf(
        "symbol" to symbol,
        "exchange" to symbol.substringBefore(':'),
        "quote" to if (symbol.endsWith("USD")) "USD" else "IRT",
        "timeframes" to JSONArray(
            listOf("1m", "5m", "15m", "30m", "1h", "2h", "4h", "6h", "12h", "1d", "1w")
                .dropWhile { it != smallest },
        ),
        "factor" to 1.0,
    ),
)

private val symbols = mapOf(
    "alpari:XAUUSD" to "1m",
    "bst:USDIRT" to "1m",
    "brs:GOLDMELTEDIRT" to "5m", // melted gold has no 1m candles
)

private fun success(data: Any) = JSONObject(mapOf("status" to "success")).put("data", data)

private fun infoFor(symbol: String) =
    BitycleSymbolInfo.fromJson(success(metadata(symbol, symbols.getValue(symbol))))

private class Request(url: String) {
    val path: String = URI(url).path
    val params = URI(url).rawQuery.split('&').associate {
        val (k, v) = it.split('=')
        k to URLDecoder.decode(v, "UTF-8")
    }
}

/** Fake Bitycle server. Records every request. */
private class FakeBitycle(
    val candles: Map<String, List<JSONObject>> = emptyMap(),
    val metadataOverride: Map<String, Any> = emptyMap(),
) : HttpGet {
    val requests = mutableListOf<Request>()
    val priceRequests get() = requests.filter { it.path.endsWith("/widget_data") }
    val client = BitycleClient(http = this, clock = { NOW })

    override suspend fun get(url: String, headers: Map<String, String>, timeoutMs: Long): HttpResponse {
        val request = Request(url).also(requests::add)
        val body = if (request.path.endsWith("/symbol")) {
            val symbol = request.params.getValue("symbol")
            val data = metadata(symbol, symbols.getValue(symbol))
            metadataOverride.forEach { (k, v) -> data.put(k, v) }
            success(data)
        } else {
            success(JSONArray(candles[request.params["time_frame"]].orEmpty()))
        }
        return HttpResponse(200, body.toString())
    }
}

private suspend fun assertFails(block: suspend () -> Unit) {
    try {
        block()
    } catch (_: BitycleException) {
        return
    }
    fail("expected a BitycleException")
}

class BitycleTest {
    // Symbol metadata

    @Test
    fun `splits exchange and ticker the way widget_data expects`() {
        val info = infoFor("brs:GOLDMELTEDIRT")
        assertEquals("brs", info.source)
        assertEquals("GOLDMELTEDIRT", info.ticker)
        assertEquals("IRT", info.quote)
    }

    @Test
    fun `picks the smallest supported timeframe per symbol`() {
        assertEquals("1m", infoFor("alpari:XAUUSD").smallestTimeframe)
        assertEquals("1m", infoFor("bst:USDIRT").smallestTimeframe)
        assertEquals("5m", infoFor("brs:GOLDMELTEDIRT").smallestTimeframe)
        assertEquals("1h", infoFor("brs:GOLDMELTEDIRT").fallbackTimeframe)
    }

    @Test
    fun `a failed lookup throws`() {
        assertThrows(BitycleException::class.java) {
            BitycleSymbolInfo.fromJson(JSONObject("""{"status":"failed","data":null}"""))
        }
    }

    // Latest candle

    private fun latest(rows: Any?) = latestCandle(
        rows,
        notBefore = NOW - 4.days.inWholeMilliseconds,
        notAfter = NOW + 1.hours.inWholeMilliseconds,
    )

    @Test
    fun `latest candle is chosen by timestamp, not by position`() {
        val c = latest(
            JSONArray(
                listOf(
                    candle(2.minutes, 3633.84),
                    candle(1.minutes, 3634.50), // newest, not last
                    candle(3.minutes, 3633.62),
                ),
            ),
        )
        assertEquals(BitycleCandle(NOW - 60_000, 3634.50), c)
    }

    @Test
    fun `skips rows with missing or invalid fields`() {
        val t = ago(1.minutes)
        val rows = JSONArray(
            """[
              ${candle(5.minutes, 268000)},
              {"t": $t},
              {"t": "soon", "c": 270000},
              {"t": $t, "c": "269000"},
              {"t": $t, "c": 0},
              null
            ]""",
        )
        assertEquals(268000.0, latest(rows)!!.close, 0.0)
    }

    @Test
    fun `empty or malformed data gives no candle`() {
        assertNull(latest(JSONArray()))
        assertNull(latest(null))
        assertNull(latest(JSONObject("""{"c": 1}""")))
    }

    @Test
    fun `ignores stale candles and candles from the future`() {
        assertNull(latest(JSONArray(listOf(candle(5.days, 3500)))))
        assertNull(latest(JSONArray(listOf(candle((-2).hours, 3500)))))
    }

    // Price normalization

    @Test
    fun `USD and Toman are kept, Rial is divided by 10, others are errors`() {
        assertEquals(3633.84, normalizePrice(3633.84, "USD"), 0.0)
        assertEquals(268000.0, normalizePrice(268000.0, "IRT"), 0.0)
        assertEquals(100566000.0, normalizePrice(1005660000.0, "IRR"), 0.0)
        assertThrows(BitycleException::class.java) { normalizePrice(1.0, "EUR") }
    }

    @Test
    fun `quote keeps the raw API value next to the display value`() {
        val q = BitycleQuote(BitycleAsset.MELTED_GOLD, 1005660000.0, "IRR", NOW, "5m")
        assertEquals(1005660000.0, q.raw, 0.0)
        assertEquals(100566000.0, q.value, 0.0)
    }

    // fetchQuote

    @Test
    fun `requests a small window of the smallest timeframe`() = runTest {
        val fake = FakeBitycle(
            mapOf("1m" to listOf(candle(3.minutes, 3633.62), candle(2.minutes, 3633.84))),
        )
        val quote = fake.client.fetchQuote(BitycleAsset.GOLD_OUNCE)
        assertEquals(3633.84, quote.value, 0.0)
        assertEquals("1m", quote.timeframe)

        val request = fake.priceRequests.single()
        assertEquals("/c1/api/exchange/widget_data", request.path)
        assertEquals(
            mapOf(
                "symbol" to "XAUUSD",
                "source" to "alpari",
                "time_frame" to "1m",
                // 15 one-minute candles back, end 1 hour ahead for clock skew (seconds).
                "start" to "${ago(15.minutes)}",
                "end" to "${ago((-1).hours)}",
            ),
            request.params,
        )
    }

    @Test
    fun `melted gold uses 5m and is already in Toman`() = runTest {
        val fake = FakeBitycle(mapOf("5m" to listOf(candle(10.minutes, 101661000))))
        assertEquals(101661000.0, fake.client.fetchQuote(BitycleAsset.MELTED_GOLD).value, 0.0)
        assertEquals("5m", fake.priceRequests.single().params["time_frame"])
        assertEquals("GOLDMELTEDIRT", fake.priceRequests.single().params["symbol"])
    }

    @Test
    fun `falls back to a 4-day 1h window when the market is closed`() = runTest {
        // Forex weekend: no 1m candles, last 1h candle is from Friday.
        val fake = FakeBitycle(
            mapOf("1h" to listOf(candle(60.hours, 3530), candle(58.hours, 3534.74))),
        )
        val quote = fake.client.fetchQuote(BitycleAsset.GOLD_OUNCE)
        assertEquals(3534.74, quote.raw, 0.0)
        assertEquals("1h", quote.timeframe)
        assertEquals(listOf("1m", "1h"), fake.priceRequests.map { it.params["time_frame"] })
        assertEquals("${ago(4.days)}", fake.priceRequests.last().params["start"])
    }

    @Test
    fun `throws when there is no price within 4 days`() = runTest {
        val fake = FakeBitycle(mapOf("1h" to listOf(candle(6.days, 3400))))
        assertFails { fake.client.fetchQuote(BitycleAsset.GOLD_OUNCE) }
    }

    @Test
    fun `caches symbol metadata between price requests`() = runTest {
        val fake = FakeBitycle(mapOf("1m" to listOf(candle(1.minutes, 268000))))
        repeat(3) { fake.client.fetchQuote(BitycleAsset.DOLLAR) }
        val lookup = fake.requests.single { it.path.endsWith("/symbol") }
        assertEquals("bst:USDIRT", lookup.params["symbol"])
        assertEquals(3, fake.priceRequests.size)
    }

    @Test
    fun `refuses a changed quote currency or an unverified factor`() = runTest {
        assertFails {
            FakeBitycle(metadataOverride = mapOf("quote" to "EUR")).client
                .fetchQuote(BitycleAsset.DOLLAR)
        }
        assertFails {
            FakeBitycle(metadataOverride = mapOf("factor" to 0.001)).client
                .fetchQuote(BitycleAsset.GOLD_OUNCE)
        }
    }

    @Test
    fun `an empty response body is an error`() = runTest {
        val client = BitycleClient(http = { _, _, _ -> HttpResponse(200, "") }, clock = { NOW })
        assertFails { client.fetchQuote(BitycleAsset.GOLD_OUNCE) }
    }

    // combinePrices

    @Test
    fun `ounce, dollar and melted gold from Bitycle, 18k and 24k from tgju`() {
        val tgju = Prices(ounce = 1.0, dollar = 1.0, gold18 = 23458400.0, gold24 = 31277500.0)
        fun quote(a: BitycleAsset, raw: Double, currency: String) =
            BitycleQuote(a, raw, currency, NOW, "1m")

        val ounce = quote(BitycleAsset.GOLD_OUNCE, 3633.84, "USD")
        val dollar = quote(BitycleAsset.DOLLAR, 268000.0, "IRT")
        val melted = quote(BitycleAsset.MELTED_GOLD, 101661000.0, "IRT")
        assertEquals(
            Prices(3633.84, 268000.0, 23458400.0, 31277500.0, 101661000.0),
            combinePrices(tgju, ounce, dollar, melted),
        )
        assertNull(combinePrices(tgju, ounce, dollar).meltedGold)
    }

    @Test
    fun `timeframe lengths`() {
        assertEquals(5.minutes, timeframeDuration("5m"))
        assertEquals(7.days, timeframeDuration("1w"))
        assertNull(timeframeDuration("5x"))
        assertTrue(timeframeDuration("1m")!! > 0.seconds)
    }
}
