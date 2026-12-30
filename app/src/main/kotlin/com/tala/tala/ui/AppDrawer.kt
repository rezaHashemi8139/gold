package com.tala.tala.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tala.tala.R
import com.tala.tala.toPersianDigits
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Shown in the menu footer. */
private const val DEVELOPER_NAME = "رضا هاشمی"

private val DrawerWidth = 304.dp

/** How far the menu is open: 0 = closed, 1 = open. */
class DrawerState {
    val position = Animatable(0f).apply { updateBounds(0f, 1f) }

    suspend fun open(velocity: Float = 1f) = animateTo(1f, velocity)

    suspend fun close(velocity: Float = -1f) = animateTo(0f, velocity)

    private suspend fun animateTo(target: Float, velocity: Float) {
        position.animateTo(target, spring(dampingRatio = 1f, stiffness = 500f), velocity)
    }
}

/**
 * The side menu, which slides in over [content] from the left. Opens with the
 * ☰ button or by dragging from the left edge.
 */
@Composable
fun DrawerHost(
    state: DrawerState,
    drawer: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val width = with(LocalDensity.current) { DrawerWidth.toPx() }
    val flingVelocity = with(LocalDensity.current) { 365.dp.toPx() }
    val visible = state.position.value > 0f

    val drag = Modifier.draggable(
        rememberDraggableState { delta ->
            scope.launch { state.position.snapTo(state.position.value + delta / width) }
        },
        Orientation.Horizontal,
        onDragStarted = { focus.clearFocus() },
        onDragStopped = { velocity ->
            val fling = abs(velocity) >= flingVelocity
            val open = if (fling) velocity > 0 else state.position.value >= 0.5f
            scope.launch {
                if (open) state.open(if (fling) velocity / width else 1f)
                else state.close(if (fling) velocity / width else -1f)
            }
        },
    )

    Box(Modifier.fillMaxSize()) {
        // Screen readers shouldn't read the page behind an open menu.
        Box(if (visible) Modifier.clearAndSetSemantics {} else Modifier) { content() }

        // One gesture area: the edge while closed, everything while open.
        Box(
            Modifier
                .align(AbsoluteAlignment.TopLeft)
                .then(if (visible) Modifier.fillMaxSize() else Modifier.fillMaxHeight().width(20.dp))
                .then(drag),
        ) {
            if (visible) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind { drawRect(Color.Black, alpha = 0.54f * state.position.value) }
                        .pointerInput(Unit) { detectTapGestures { scope.launch { state.close() } } },
                )
                Surface(
                    Modifier
                        .align(AbsoluteAlignment.TopLeft)
                        .width(DrawerWidth)
                        .fillMaxHeight()
                        .graphicsLayer { translationX = (state.position.value - 1f) * width }
                        // Taps on empty parts of the menu shouldn't close it.
                        .pointerInput(Unit) { detectTapGestures {} },
                    // start = the right side, which faces the page.
                    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    content = drawer,
                )
            }
        }
    }
    BackHandler(visible) { scope.launch { state.close() } }
}

/**
 * The menu itself. To add a page, add a [MenuItem] here (see Route in App.kt).
 */
@Composable
fun AppDrawer(
    current: Route,
    themeMode: ThemeMode,
    onOpen: (Route) -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
) {
    Column(Modifier.fillMaxHeight()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Header()
            Spacer(Modifier.height(8.dp))
            // (A chart icon gets mirrored in RTL and looks like a falling price.)
            MenuItem(R.drawable.ic_price_change_outlined, "قیمت‌ها", current == Route.HOME) {
                onOpen(Route.HOME)
            }
            MenuItem(R.drawable.ic_calculate_outlined, "ماشین حساب طلا", current == Route.CALCULATOR) {
                onOpen(Route.CALCULATOR)
            }
            MenuItem(R.drawable.ic_settings_outlined, "تنظیمات", current == Route.SETTINGS) {
                onOpen(Route.SETTINGS)
            }
            AppDivider()
            ThemeModePicker(themeMode, onThemeMode)
        }
        Footer()
    }
}

@Composable
private fun Header() {
    val colors = MaterialTheme.colorScheme
    val line = colors.outlineVariant
    Column(
        Modifier
            .fillMaxWidth()
            .background(colors.inversePrimary)
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRect(
                    line,
                    topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - stroke),
                    size = androidx.compose.ui.geometry.Size(size.width, stroke),
                )
            }
            .windowInsetsPadding(topInsets.only(WindowInsetsSides.Top))
            .height(161.dp)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 9.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        Icon(painterResource(R.drawable.ic_diamond), null, Modifier.size(40.dp), tint = colors.primary)
        Spacer(Modifier.height(8.dp))
        AppText("طلا", style = MaterialTheme.typography.headlineSmall)
        AppText("قیمت لحظه‌ای و ماشین حساب طلا", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun MenuItem(icon: Int, label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(start = 16.dp, end = 24.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(icon),
            contentDescription = null,
            Modifier.size(24.dp),
            tint = if (selected) colors.primary else colors.onSurfaceVariant,
        )
        Spacer(Modifier.width(16.dp))
        AppText(
            label,
            color = if (selected) colors.primary else colors.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** Light / dark / follow-the-phone switch at the bottom of the menu. */
@Composable
private fun ThemeModePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        AppText("حالت نمایش", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .clip(CircleShape)
                .border(1.dp, outline, CircleShape)
                .selectableGroup(),
        ) {
            Segment(R.drawable.ic_light_mode_outlined, "روشن", selected == ThemeMode.LIGHT, Modifier.weight(1f)) {
                onSelect(ThemeMode.LIGHT)
            }
            SegmentLine(outline)
            Segment(R.drawable.ic_dark_mode_outlined, "تیره", selected == ThemeMode.DARK, Modifier.weight(1f)) {
                onSelect(ThemeMode.DARK)
            }
            SegmentLine(outline)
            Segment(R.drawable.ic_brightness_auto_outlined, "سیستم", selected == ThemeMode.SYSTEM, Modifier.weight(1f)) {
                onSelect(ThemeMode.SYSTEM)
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

/** The line between two segments; takes no width itself. */
@Composable
private fun SegmentLine(color: Color) {
    Box(
        Modifier.width(0.dp).height(40.dp).drawBehind {
            val stroke = 1.dp.toPx()
            drawRect(
                color,
                topLeft = androidx.compose.ui.geometry.Offset(-stroke / 2, 0f),
                size = androidx.compose.ui.geometry.Size(stroke, size.height),
            )
        },
    )
}

@Composable
private fun Segment(
    icon: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val color = if (selected) colors.onSecondaryContainer else colors.onSurface
    Row(
        modifier
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .drawBehind { if (selected) drawRect(colors.secondaryContainer) }
            .heightIn(min = 40.dp)
            .padding(start = 12.dp, end = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(8.dp))
        // On a single line: shrinks a little if it doesn't fit (narrow phone,
        // large system font) instead of breaking mid-word.
        ScaleDown(Modifier.weight(1f, fill = false)) {
            AppText(label, color = color, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** App version and developer, in small text at the bottom of the menu. */
@Composable
private fun Footer() {
    val context = LocalContext.current
    val version = remember {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }
    AppText(
        listOfNotNull(
            version?.let { "نسخه ${toPersianDigits(it)}" },
            "توسعه‌دهنده: $DEVELOPER_NAME",
        ).joinToString("  ·  "),
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 12.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        textAlign = TextAlign.Center,
    )
}
