/* Building blocks shared by all pages. */
package com.tala.tala.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.tala.tala.R
import kotlin.math.roundToInt

/** The system bars plus the camera cutout, which can be taller than the status bar. */
val topInsets: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/**
 * A page with the gold bar on top. The ☰ button is on the left and opens the
 * menu; [onBack] adds a back button on the right.
 */
@Composable
fun Page(
    title: String,
    onMenu: () -> Unit,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().background(colors.surface)) {
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.inversePrimary)
                .windowInsetsPadding(topInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            Row(
                Modifier.fillMaxWidth().height(56.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    // Icon centers sit 28dp (back) and 24dp (menu) from the edges.
                    BarButton(R.drawable.ic_arrow_back, "برگشتن", colors.onSurface, onBack, Modifier.padding(start = 4.dp))
                    Spacer(Modifier.size(20.dp))
                } else {
                    Spacer(Modifier.size(16.dp))
                }
                BarTitle(title, Modifier.weight(1f))
                BarButton(R.drawable.ic_menu, "باز کردن منو پیمایش", colors.onSurfaceVariant, onMenu)
            }
        }
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            Box(Modifier.weight(1f).fillMaxWidth().imePadding()) { content() }
        }
    }
}

/** The bar has a fixed height, so its title only follows large system text up to a point. */
@Composable
private fun BarTitle(title: String, modifier: Modifier) {
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.34f)),
    ) {
        AppText(
            title,
            modifier,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BarButton(
    icon: Int,
    description: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick, modifier.size(48.dp)) {
        Icon(painterResource(icon), description, tint = color)
    }
}

/**
 * Text whose every line is exactly as tall as the style's line height.
 *
 * Vazirmatn is taller than Material's line heights, and Compose makes the
 * first and last line grow to fit it, which would loosen every layout.
 */
@Composable
fun AppText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    Text(
        text,
        modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minHeight = 0))
            val lineHeight = style.lineHeight.toPx()
            // The growth is always less than one line.
            val lines = (placeable.height / lineHeight).toInt().coerceAtLeast(1)
            val height = (lines * lineHeight).roundToInt()
            layout(placeable.width, height) {
                placeable.place(0, ((height - placeable.height) / 2f).roundToInt())
            }
        },
        color = color,
        style = style,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
    )
}

/** The raised box behind prices and results. */
@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 1.dp,
    ) {
        Column(content = content)
    }
}

/** A thin line with space around it, [height] in total. */
@Composable
fun AppDivider(height: Int = 16) {
    Box(Modifier.fillMaxWidth().height(height.dp), Alignment.Center) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Shrinks its single child to fit the available width instead of overflowing it. */
@Composable
fun ScaleDown(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Layout(content, modifier, ScaleDownPolicy)

private object ScaleDownPolicy : MeasurePolicy {
    override fun MeasureScope.measure(
        measurables: List<Measurable>,
        constraints: Constraints,
    ): MeasureResult {
        val child = measurables.single().measure(Constraints())
        val scale =
            if (child.width > constraints.maxWidth) constraints.maxWidth.toFloat() / child.width else 1f
        return layout(
            (child.width * scale).roundToInt().coerceAtLeast(constraints.minWidth),
            (child.height * scale).roundToInt().coerceAtLeast(constraints.minHeight),
        ) {
            val rtl = layoutDirection == LayoutDirection.Rtl
            child.placeRelativeWithLayer(0, 0) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0f)
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ) = measurables.single().minIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurables: List<IntrinsicMeasurable>,
        height: Int,
    ) = measurables.single().maxIntrinsicWidth(height)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ) = measurables.single().minIntrinsicHeight(Constraints.Infinity)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurables: List<IntrinsicMeasurable>,
        width: Int,
    ) = measurables.single().maxIntrinsicHeight(Constraints.Infinity)
}
