/*
 * Bitycle public market data, used for exactly three prices:
 * the gold ounce, the US dollar and cash melted gold (طلای آب‌شده نقدی).
 * Every other gold price still comes from tgju (see Prices.kt).
 *
 * Request flow, per symbol (verified against the live API, Nov 2026):
 *
 * 1. `GET /symbol?symbol={exchange}:{ticker}` returns the symbol's metadata:
 *    quote currency, supported timeframes and price factor. It is static
 *    configuration, so it is cached ([BitycleClient.METADATA_TTL]) rather
 *    than requested before every price.
 * 2. `GET /widget_data?symbol={ticker}&source={exchange}&time_frame=..&start=..&end=..`
 *    returns OHLC candles (`t` = candle open time in Unix seconds, `c` =
 *    close). The widget's own code sends the same parameters. `symbol` must
 *    be the bare ticker: with `alpari:XAUUSD` or without `source` the server
 *    returns an empty body; without `time_frame` it returns no candles.
 *    `count_back` is ignored, so the response is kept small with a narrow
 *    `start`..`end` window instead (≈15 candles, about 1 KB, instead of the
 *    default ≈500 candles, about 35 KB).
 */
package com.tala.tala

import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

const val BITYCLE_BASE_URL = "https://widget-data.bitycle.com/c1/api/exchange"

/** The three symbols read from Bitycle. */
enum class BitycleAsset(
    /** `{exchange}:{ticker}`, as API 1 expects it. */
    val symbol: String,
    /**
     * Quote currencies we know how to normalize for this asset. Anything else
     * means the symbol changed and the price can't be trusted.
     */
    val allowedQuotes: Set<String>,
) {
    /** Gold spot price, US dollars per troy ounce. */
    GOLD_OUNCE("alpari:XAUUSD", setOf("USD")),

    /** US dollar price in Iran. */
    DOLLAR("bst:USDIRT", setOf("IRT", "IRR")),

    /**
     * Cash melted gold, per mithqal (≈4.6083 g). Purity is not stated by the
     * API, so none is assumed.
     */
    MELTED_GOLD("brs:GOLDMELTEDIRT", setOf("IRT", "IRR")),
}

class BitycleException(message: String) : Exception(message)

/**
 * Converts a price in the API's quote currency to the app's display unit.
 *
 * - `USD`: unchanged (ounce is shown in dollars).
 * - `IRT`: Bitycle's code for **Toman** (its widget labels IRT "tooman" /
 *   "تومان", and its values match tgju's Rial prices ÷ 10), so unchanged.
 * - `IRR`: Rial, divided by 10 to get Toman.
 */
fun normalizePrice(raw: Double, quote: String): Double = when (quote) {
    "USD", "IRT" -> raw
    "IRR" -> raw / 10
    else -> throw BitycleException("unknown quote currency \"$quote\"")
}

private val timeframePattern = Regex("""(\d+)([mhdw])""")

/**
 * Length of a Bitycle timeframe such as `1m`, `5m`, `4h`, `1d`, `1w`;
 * null if the format is not recognized.
 */
fun timeframeDuration(timeframe: String): Duration? {
    val (count, unit) = timeframePattern.matchEntire(timeframe)?.destructured ?: return null
    val n = count.toIntOrNull() ?: return null
    return when (unit) {
        "m" -> n.minutes
        "h" -> n.hours
        "d" -> n.days
        else -> (7 * n).days
    }
}

/** The parts of API 1's response that the price request depends on. */
class BitycleSymbolInfo(
    /** e.g. `brs:GOLDMELTEDIRT` */
    val symbol: String,
    /** widget_data's `source` parameter, e.g. `brs`. */
    val source: String,
    /** widget_data's `symbol` parameter (no exchange prefix), e.g. `GOLDMELTEDIRT`. */
    val ticker: String,
    /** e.g. `USD`, `IRT`. */
    val quote: String,
    /** Supported timeframes, as listed by the API. */
    val timeframes: List<String>,
    val factor: Double,
) {
    private val byLength = timeframes.sortedBy { timeframeDuration(it)!! }

    /**
     * The freshest timeframe this symbol supports (`1m` for XAUUSD and USDIRT,
     * `5m` for melted gold). Larger timeframes only include completed candles,
     * so their newest close can be up to a whole candle older.
     */
    val smallestTimeframe: String get() = byLength.first()

    /**
     * For the wide look-back used when the market is closed (e.g. the forex
     * weekend): `1h` if available, keeping 4 days of history to about 3 KB.
     */
    val fallbackTimeframe: String
        get() = byLength.firstOrNull { timeframeDuration(it)!! >= 1.hours } ?: byLength.last()

    companion object {
        fun fromJson(json: JSONObject): BitycleSymbolInfo {
            val data = json.opt("data")
            if (json.opt("status") != "success" || data !is JSONObject) {
                throw BitycleException("symbol lookup failed: ${json.opt("status")}")
            }
            val symbol = data.opt("symbol")
            val exchange = data.opt("exchange")
            val quote = data.opt("quote")
            if (symbol !is String || exchange !is String || quote !is String) {
                throw BitycleException("symbol metadata is incomplete")
            }
            // The widget splits "exchange:TICKER" the same way.
            val prefix = "$exchange:"
            if (!symbol.startsWith(prefix)) {
                throw BitycleException("unexpected symbol format \"$symbol\"")
            }
            val timeframes = data.optJSONArray("timeframes").items()
                .filterIsInstance<String>()
                .filter { timeframeDuration(it) != null }
            if (timeframes.isEmpty()) {
                throw BitycleException("$symbol lists no usable timeframes")
            }
            return BitycleSymbolInfo(
                symbol = symbol,
                source = exchange,
                ticker = symbol.removePrefix(prefix),
                quote = quote,
                timeframes = timeframes,
                factor = (data.opt("factor") as? Number)?.toDouble() ?: 1.0,
            )
        }
    }
}

private fun JSONArray?.items(): List<Any?> =
    if (this == null) emptyList() else List(length()) { opt(it) }

/** One candle's open time and close price. */
data class BitycleCandle(
    /** Unix time in milliseconds. */
    val time: Long,
    /**
     * `c`: the close of a finished candle, or the last price of the candle
     * that is still forming. Of our three symbols only `bst:USDIRT` returns
     * the forming candle; the others' newest candle is the last finished one.
     */
    val close: Double,
)

/**
 * Picks the newest valid candle **by timestamp** (not by array position).
 *
 * Rows with a missing or non-numeric `t`/`c`, a non-positive price, or a time
 * outside [notBefore]..[notAfter] are ignored. Returns null if nothing is left.
 */
fun latestCandle(rows: Any?, notBefore: Long, notAfter: Long): BitycleCandle? {
    if (rows !is JSONArray) return null
    var best: BitycleCandle? = null
    for (row in rows.items()) {
        if (row !is JSONObject) continue
        val t = row.opt("t") as? Number ?: continue
        val close = (row.opt("c") as? Number ?: continue).toDouble()
        if (!close.isFinite() || close <= 0) continue
        val time = t.toLong() * 1000
        if (time !in notBefore..notAfter) continue
        if (best == null || time > best.time) best = BitycleCandle(time, close)
    }
    return best
}

/** The latest price of one symbol. */
data class BitycleQuote(
    val asset: BitycleAsset,
    /** The candle's `c` exactly as the API returned it, in [quote] currency. */
    val raw: Double,
    /** The API's quote currency for [raw], e.g. `USD` or `IRT`. */
    val quote: String,
    /** Open time (Unix ms) of the candle the price came from. */
    val time: Long,
    /** Timeframe of that candle. */
    val timeframe: String,
) {
    /** [raw] in the app's display unit: dollars for the ounce, Toman otherwise. */
    val value: Double get() = normalizePrice(raw, quote)
}

class BitycleClient(
    private val http: HttpGet = UrlConnectionHttp,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private class CachedInfo(val info: BitycleSymbolInfo, val at: Long)

    private val metadata = ConcurrentHashMap<BitycleAsset, CachedInfo>()

    /**
     * API 1, cached for [METADATA_TTL]. If a refresh fails, the previous
     * metadata is kept.
     */
    private suspend fun symbolInfo(asset: BitycleAsset): BitycleSymbolInfo {
        val cached = metadata[asset]
        if (cached != null && clock() - cached.at < METADATA_TTL.inWholeMilliseconds) {
            return cached.info
        }
        return try {
            val info = BitycleSymbolInfo.fromJson(getJson("symbol", "symbol" to asset.symbol))
            validate(asset, info)
            metadata[asset] = CachedInfo(info, clock())
            info
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            cached?.info ?: throw e
        }
    }

    private fun validate(asset: BitycleAsset, info: BitycleSymbolInfo) {
        if (info.symbol != asset.symbol) {
            throw BitycleException("asked for ${asset.symbol}, got ${info.symbol}")
        }
        if (info.quote !in asset.allowedQuotes) {
            throw BitycleException(
                "${asset.symbol} is now quoted in ${info.quote}, " +
                    "expected one of ${asset.allowedQuotes}",
            )
        }
        // All three symbols have factor 1.0. What a different factor would mean
        // could not be verified, so refuse it instead of showing a wrong price.
        if (info.factor != 1.0) {
            throw BitycleException("${asset.symbol} has unverified factor ${info.factor}")
        }
    }

    /**
     * The latest available price for [asset].
     *
     * Asks for the last [WINDOW_CANDLES] candles of the smallest timeframe. If
     * that is empty (market closed), looks back [MAX_AGE] with
     * [BitycleSymbolInfo.fallbackTimeframe]. Throws if neither has a price.
     */
    suspend fun fetchQuote(asset: BitycleAsset): BitycleQuote {
        val info = symbolInfo(asset)
        val now = clock()

        var timeframe = info.smallestTimeframe
        val window = timeframeDuration(timeframe)!! * WINDOW_CANDLES
        var candle = latest(info, timeframe, start = now - window.inWholeMilliseconds, now = now)
        if (candle == null) {
            timeframe = info.fallbackTimeframe
            candle = latest(info, timeframe, start = now - MAX_AGE.inWholeMilliseconds, now = now)
        }
        if (candle == null) {
            throw BitycleException(
                "no price for ${asset.symbol} in the last ${MAX_AGE.inWholeDays} days",
            )
        }
        return BitycleQuote(asset, candle.close, info.quote, candle.time, timeframe)
    }

    private suspend fun latest(
        info: BitycleSymbolInfo,
        timeframe: String,
        start: Long,
        now: Long,
    ): BitycleCandle? {
        val end = now + CLOCK_SKEW.inWholeMilliseconds
        val json = getJson(
            "widget_data",
            "symbol" to info.ticker,
            "source" to info.source,
            "time_frame" to timeframe,
            "start" to (start / 1000).toString(),
            "end" to (end / 1000).toString(),
        )
        if (json.opt("status") != "success") {
            throw BitycleException("price request failed: ${json.opt("status")}")
        }
        return latestCandle(
            json.opt("data"),
            notBefore = now - MAX_AGE.inWholeMilliseconds,
            notAfter = end,
        )
    }

    private suspend fun getJson(path: String, vararg params: Pair<String, String>): JSONObject {
        val query = params.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val response = http.get(
            "$BITYCLE_BASE_URL/$path?$query",
            headers = emptyMap(),
            timeoutMs = REQUEST_TIMEOUT.inWholeMilliseconds,
        )
        if (response.status != 200) throw BitycleException("server returned ${response.status}")
        // An unknown symbol/source combination gives an empty 200 body.
        if (response.body.isEmpty()) throw BitycleException("empty response")
        return try {
            JSONObject(response.body)
        } catch (e: JSONException) {
            throw BitycleException("unexpected response: ${e.message}")
        }
    }

    companion object {
        val REQUEST_TIMEOUT = 15.seconds

        /** Symbol metadata rarely changes; refresh it once a day. */
        val METADATA_TTL = 24.hours

        /**
         * Oldest price we accept. Covers the forex weekend (XAUUSD has no candles
         * from Friday ~22:00 to Sunday ~23:00 UTC) plus a holiday.
         */
        val MAX_AGE = 4.days

        /**
         * How far ahead of the device clock a candle may be, and how far past
         * "now" the request window extends, so a phone whose clock runs a little
         * slow still gets the newest candles. The server accepts a future `end`.
         */
        val CLOCK_SKEW = 1.hours

        /**
         * Candles requested in the normal (market open) window. The newest candle
         * arrives up to 2 candles late, so 15 leaves a safe margin at ~1 KB.
         */
        const val WINDOW_CANDLES = 15
    }
}
