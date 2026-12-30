package com.tala.tala.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.PathEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.tala.tala.Prices
import com.tala.tala.fetchPrices
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * All pages in the app. Home is always at the bottom; the others open on top
 * of it, so Back returns to the prices.
 *
 * To add a page: add it here, show it in [PageFor], and add a menu item for it
 * in AppDrawer.kt.
 */
enum class Route { HOME, CALCULATOR, SETTINGS }

/** [loadPrices] is injectable so tests can supply fake data instead of using the network. */
@Composable
fun App(loadPrices: suspend () -> Prices = ::fetchPrices, onDarkChange: (Boolean) -> Unit = {}) {
    val context = LocalContext.current
    val themeMode = remember { ThemeModeState(context.applicationContext) }
    LaunchedEffect(Unit) { themeMode.load() }
    val dark = themeMode.isDark
    LaunchedEffect(dark) { onDarkChange(dark) }

    val home = remember { HomeState(loadPrices) }
    PollWhileVisible(home)

    TalaTheme(dark) {
        val navigator = remember { Navigator() }
        val scope = rememberCoroutineScope()
        Pages(navigator) { route ->
            val drawer = remember { DrawerState() }
            val focus = LocalFocusManager.current
            DrawerHost(
                state = drawer,
                drawer = {
                    AppDrawer(
                        current = route,
                        themeMode = themeMode.mode,
                        onOpen = {
                            scope.launch { drawer.close() }
                            scope.launch { navigator.go(it) }
                        },
                        onThemeMode = { scope.launch { themeMode.set(it) } },
                    )
                },
            ) {
                PageFor(
                    route,
                    home,
                    onMenu = {
                        focus.clearFocus()
                        scope.launch { drawer.open() }
                    },
                    onBack = { scope.launch { navigator.go(Route.HOME) } },
                )
            }
        }
    }
}

@Composable
private fun PageFor(route: Route, home: HomeState, onMenu: () -> Unit, onBack: () -> Unit) {
    when (route) {
        Route.HOME -> HomePage(home, onMenu)
        Route.CALCULATOR -> CalculatorPage(onMenu, onBack)
        Route.SETTINGS -> SettingsPage(onMenu, onBack)
    }
}

/**
 * Refreshes prices only while the app is visible: stops in the background,
 * and fetches immediately when the user comes back.
 */
@Composable
private fun PollWhileVisible(home: HomeState) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(home) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                // Not awaited (nor cancelled when the app is hidden): a slow
                // request must not delay the next tick.
                this@LaunchedEffect.launch { home.load() }
                delay(REFRESH_INTERVAL)
            }
        }
    }
}

/** What's on screen, and the animation between two pages. */
class Navigator {
    var current by mutableStateOf(Route.HOME)
        private set

    /** The page being left, while the animation runs. */
    var leaving by mutableStateOf<Route?>(null)
        private set

    /** Whether [current] opens on top of [leaving], rather than uncovering it. */
    var forward by mutableStateOf(true)
        private set

    /** 0 = only [leaving] is visible, 1 = only [current]. */
    val progress = Animatable(1f)

    /** The back gesture in progress on [current], if any. */
    var gesture by mutableStateOf<BackGesture?>(null)

    /** Shows [route]; [gesture] is the back swipe that asked for it, if any. */
    suspend fun go(route: Route, gesture: BackGesture? = null) {
        if (route == current) return
        this.gesture = gesture
        leaving = current
        forward = route != Route.HOME
        current = route
        progress.snapTo(0f)
        progress.animateTo(1f, tween(TRANSITION_MS, easing = LinearEasing))
        leaving = null
        this.gesture = null
    }

    companion object {
        const val TRANSITION_MS = 450
    }
}

/** A back swipe that shrinks the page and shows the prices behind it. */
class BackGesture(val progress: Float, val fromLeft: Boolean, val yShift: Float)

/** Material's "emphasized" easing. */
private val Emphasized = PathEasing(
    Path().apply {
        moveTo(0f, 0f)
        cubicTo(0.05f, 0f, 0.133333f, 0.06f, 0.166666f, 0.4f)
        cubicTo(0.208333f, 0.82f, 0.25f, 1f, 1f, 1f)
    },
)

/** The pages on screen: normally one, two during an animation or back gesture. */
@Composable
private fun Pages(navigator: Navigator, page: @Composable (Route) -> Unit) {
    PredictiveBackHandler(navigator.current != Route.HOME && navigator.leaving == null) { events ->
        var startY: Float? = null
        try {
            events.collect { event ->
                val start = startY ?: event.touchY.also { startY = it }
                navigator.gesture = BackGesture(
                    progress = event.progress,
                    fromLeft = event.swipeEdge != BackEventCompat.EDGE_RIGHT,
                    yShift = event.touchY - start,
                )
            }
        } catch (e: CancellationException) {
            navigator.gesture = null
            throw e
        }
        navigator.go(Route.HOME, navigator.gesture)
    }

    val current = navigator.current
    val leaving = navigator.leaving
    val gesture = navigator.gesture
    // Bottom to top.
    val visible = when {
        leaving != null -> if (navigator.forward) listOf(leaving, current) else listOf(current, leaving)
        gesture != null && current != Route.HOME -> listOf(Route.HOME, current)
        else -> listOf(current)
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        for (route in visible) {
            key(route) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        when {
                            leaving == null -> if (gesture != null && route == current) follow(gesture)
                            gesture != null -> if (route == leaving) finish(gesture, navigator.progress.value)
                            else -> slide(
                                entering = route == current,
                                // Pages move left when going forward and right when going back.
                                direction = if (navigator.forward) 1 else -1,
                                t = navigator.progress.value,
                            )
                        }
                    },
                ) { page(route) }
            }
        }
    }
}

/** The new page slides in a quarter of the screen while the old one fades out. */
private fun GraphicsLayerScope.slide(entering: Boolean, direction: Int, t: Float) {
    val moved = Emphasized.transform(t)
    if (entering) {
        translationX = direction * 0.25f * size.width * (1 - moved)
        alpha = (t / 0.75f).coerceAtMost(1f)
    } else {
        translationX = -direction * 0.25f * size.width * moved
        alpha = (1 - t / 0.25f).coerceAtLeast(0f)
    }
}

/** The page shrinks and moves with the finger. */
private fun GraphicsLayerScope.follow(gesture: BackGesture, amount: Float = gesture.progress) {
    scaleX = lerp(1f, 0.9f, amount)
    scaleY = scaleX
    shape = RoundedCornerShape(32.dp * amount)
    clip = true
    translationX = gestureX(gesture)
    translationY = gestureY(gesture)
}

/** After letting go: the page grows back while sliding away and fading out. */
private fun GraphicsLayerScope.finish(gesture: BackGesture, t: Float) {
    val done = Emphasized.transform((t * Navigator.TRANSITION_MS / 400).coerceAtMost(1f))
    follow(gesture, amount = gesture.progress * (1 - done))
    translationX = lerp(gestureX(gesture), size.height * 0.1f, done)
    translationY = lerp(gestureY(gesture), 0f, done)
    alpha = 1 - done
}

private fun GraphicsLayerScope.gestureX(gesture: BackGesture): Float =
    (if (gesture.fromLeft) 1 else -1) * (size.width / 20 - 8.dp.toPx()) * gesture.progress

private fun GraphicsLayerScope.gestureY(gesture: BackGesture): Float {
    val max = size.height / 20 - 8.dp.toPx()
    val pulled = (gesture.yShift / size.height).coerceIn(-1f, 1f)
    val eased = 1 - (1 - kotlin.math.abs(pulled)).let { it * it }
    return eased * max * if (pulled < 0) -1 else 1
}
