package com.tala.tala.ui

import android.util.Log
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tala.tala.Bubble
import com.tala.tala.Prices
import com.tala.tala.R
import com.tala.tala.TAG
import com.tala.tala.formatNumber
import com.tala.tala.toPersianDigits
import java.util.Calendar
import java.util.Locale
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** How often prices are re-fetched while the app is on screen. */
val REFRESH_INTERVAL = 30.seconds

/**
 * The prices on screen. Lives as long as the app is open, so they stay (and
 * keep refreshing) while another page is on top.
 */
class HomeState(private val loadPrices: suspend () -> Prices) {
    var prices by mutableStateOf<Prices?>(null)
        private set
    var updatedAt by mutableStateOf(0L)
        private set
    var failed by mutableStateOf(false)
        private set
    private var loading = false

    val scroll = ScrollState(0)

    suspend fun load() {
        if (loading) return // don't stack requests if the network is slow
        loading = true
        try {
            prices = loadPrices()
            updatedAt = System.currentTimeMillis()
            failed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Loading prices failed", e)
            failed = true
        } finally {
            loading = false
        }
    }

    suspend fun retry() {
        failed = false // show the spinner again
        load()
    }
}

/** The main page: live prices, refreshed every 30 seconds. */
@Composable
fun HomePage(state: HomeState, onMenu: () -> Unit) {
    val scope = rememberCoroutineScope()
    Page("طلا", onMenu) {
        val prices = state.prices
        when {
            prices != null -> PriceList(state, prices)
            state.failed -> ErrorView(onRetry = { scope.launch { state.retry() } })
            else -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(
                    Modifier.size(36.dp),
                    trackColor = Color.Transparent,
                )
            }
        }
    }
}

@Composable
private fun PriceList(state: HomeState, p: Prices) {
    val scope = rememberCoroutineScope()
    val pull = rememberPullToRefreshState()
    var refreshing by remember { mutableStateOf(false) }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = {
            scope.launch {
                refreshing = true
                state.load()
                refreshing = false
            }
        },
        modifier = Modifier.fillMaxSize(),
        state = pull,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pull,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                color = MaterialTheme.colorScheme.primary,
            )
        },
    ) {
        Column(Modifier.fillMaxSize().verticalScroll(state.scroll)) {
            Column(Modifier.padding(12.dp)) {
                // Market prices first, calculated prices last.
                TileRow(
                    { PriceTile(R.drawable.ic_public, "انس طلا", formatNumber(p.ounce, 2), "دلار", it) },
                    { PriceTile(R.drawable.ic_attach_money, "دلار آمریکا", formatNumber(p.dollar), "تومان", it) },
                )
                TileRow(
                    { PriceTile(R.drawable.ic_diamond_outlined, "طلای ۱۸ عیار", formatNumber(p.gold18), "تومان / گرم", it) },
                    { PriceTile(R.drawable.ic_diamond_outlined, "طلای ۲۴ عیار", formatNumber(p.gold24), "تومان / گرم", it) },
                )
                // Full width, so the 18k/24k pairs below stay side by side.
                p.meltedGold?.let { meltedGold ->
                    TileRow({
                        PriceTile(
                            R.drawable.ic_local_fire_department_outlined,
                            "طلای آب‌شده نقدی",
                            formatNumber(meltedGold),
                            "تومان / مثقال",
                            it,
                        )
                    })
                }
                TileRow(
                    { RealPriceTile("۱۸", p.bubble18, it) },
                    { RealPriceTile("۲۴", p.bubble24, it) },
                )
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AppText(
                    "آخرین به‌روزرسانی: ${formatTime(state.updatedAt)}",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (state.failed) {
                    AppText(
                        "به‌روزرسانی ناموفق بود؛ دوباره تلاش می‌شود",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/**
 * One or two boxes side by side. The row is exactly as tall as its content
 * (both boxes equal), so nothing overflows even with large text in the phone's
 * settings.
 */
@Composable
private fun TileRow(vararg tiles: @Composable (Modifier) -> Unit) {
    Row(Modifier.padding(bottom = 8.dp).height(IntrinsicSize.Min)) {
        tiles.forEachIndexed { i, tile ->
            if (i > 0) Spacer(Modifier.width(8.dp))
            tile(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** Calculated real price tile, with the bubble underneath. */
@Composable
private fun RealPriceTile(karat: String, bubble: Bubble, modifier: Modifier) = PriceTile(
    icon = R.drawable.ic_calculate_outlined,
    title = "قیمت واقعی $karat عیار",
    value = formatNumber(bubble.real),
    unit = "تومان / گرم",
    modifier = modifier,
    note = bubble.shortText(),
    noteColor =
        if (bubble.isPositive) MaterialTheme.colorScheme.error else LocalExtraColors.current.good,
)

/** A price tile: icon, title, big number, unit, optional note (e.g. the bubble). */
@Composable
private fun PriceTile(
    icon: Int,
    title: String,
    value: String,
    unit: String,
    modifier: Modifier,
    note: String? = null,
    noteColor: Color = Color.Unspecified,
) {
    val type = MaterialTheme.typography
    AppCard(modifier) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(6.dp))
                AppText(
                    title,
                    Modifier.weight(1f),
                    style = type.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
            // Shrinks long numbers to fit instead of overflowing the box.
            ScaleDown {
                AppText(value, style = type.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            AppText(unit, style = type.bodySmall)
            if (note != null) {
                Spacer(Modifier.height(6.dp))
                AppText(note, color = noteColor, style = type.bodySmall)
            }
        }
    }
}

@Composable
private fun ErrorView(onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(R.drawable.ic_wifi_off),
            contentDescription = null,
            Modifier.size(48.dp),
            tint = LocalExtraColors.current.plainIcon,
        )
        Spacer(Modifier.height(12.dp))
        AppText("دریافت قیمت‌ها ممکن نشد", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(4.dp))
        AppText(
            "اتصال اینترنت را بررسی کنید",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        Button(onRetry) { AppText("تلاش مجدد") }
    }
}

/** 13:05:09 -> "۱۳:۰۵:۰۹" */
fun formatTime(time: Long): String {
    val c = Calendar.getInstance().apply { timeInMillis = time }
    return toPersianDigits(
        String.format(
            Locale.ROOT,
            "%02d:%02d:%02d",
            c[Calendar.HOUR_OF_DAY],
            c[Calendar.MINUTE],
            c[Calendar.SECOND],
        ),
    )
}
