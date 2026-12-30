package com.tala.tala.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tala.tala.R
import com.tala.tala.read
import com.tala.tala.store
import com.tala.tala.write

enum class ThemeMode(
    /** What's saved on the phone. Don't change these. */
    val savedName: String,
) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system"),
}

private val themeModeKey = stringPreferencesKey("theme_mode")

/** The app's light / dark / follow-the-system setting, saved on the device. */
class ThemeModeState(private val context: Context) {
    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /** Restores the saved choice. Keeps "system" if nothing was saved. */
    suspend fun load() {
        val saved = context.store.read(themeModeKey)
        mode = ThemeMode.entries.firstOrNull { it.savedName == saved } ?: ThemeMode.SYSTEM
    }

    /** Applies [newMode] right away and remembers it for next time. */
    suspend fun set(newMode: ThemeMode) {
        mode = newMode
        context.store.write { it[themeModeKey] = newMode.savedName }
    }

    val isDark: Boolean
        @Composable get() = when (mode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
}

// Both schemes are Material's palettes generated from the seed color amber (#FFC107).

private val LightColors = lightColorScheme(
    primary = Color(0xFF775A0B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFDF9E),
    onPrimaryContainer = Color(0xFF5B4300),
    inversePrimary = Color(0xFFE9C16C),
    secondary = Color(0xFF6B5D3F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF5E0BB),
    onSecondaryContainer = Color(0xFF52452A),
    tertiary = Color(0xFF4A6547),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFCCEBC4),
    onTertiaryContainer = Color(0xFF334D31),
    background = Color(0xFFFFF8F2),
    onBackground = Color(0xFF1F1B13),
    surface = Color(0xFFFFF8F2),
    onSurface = Color(0xFF1F1B13),
    surfaceVariant = Color(0xFFEBE1D4),
    onSurfaceVariant = Color(0xFF4D4639),
    surfaceTint = Color(0xFF775A0B),
    inverseSurface = Color(0xFF353027),
    inverseOnSurface = Color(0xFFF9EFE2),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF93000A),
    outline = Color(0xFF7F7667),
    outlineVariant = Color(0xFFD0C5B4),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFF8F2),
    surfaceDim = Color(0xFFE2D9CC),
    surfaceContainer = Color(0xFFF6ECDF),
    surfaceContainerHigh = Color(0xFFF1E7D9),
    surfaceContainerHighest = Color(0xFFEBE1D4),
    surfaceContainerLow = Color(0xFFFCF2E5),
    surfaceContainerLowest = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFE9C16C),
    onPrimary = Color(0xFF3F2E00),
    primaryContainer = Color(0xFF5B4300),
    onPrimaryContainer = Color(0xFFFFDF9E),
    inversePrimary = Color(0xFF775A0B),
    secondary = Color(0xFFD8C4A0),
    onSecondary = Color(0xFF3A2F15),
    secondaryContainer = Color(0xFF52452A),
    onSecondaryContainer = Color(0xFFF5E0BB),
    tertiary = Color(0xFFB0CFAA),
    onTertiary = Color(0xFF1D361C),
    tertiaryContainer = Color(0xFF334D31),
    onTertiaryContainer = Color(0xFFCCEBC4),
    background = Color(0xFF17130B),
    onBackground = Color(0xFFEBE1D4),
    surface = Color(0xFF17130B),
    onSurface = Color(0xFFEBE1D4),
    surfaceVariant = Color(0xFF39342B),
    onSurfaceVariant = Color(0xFFD0C5B4),
    surfaceTint = Color(0xFFE9C16C),
    inverseSurface = Color(0xFFEBE1D4),
    inverseOnSurface = Color(0xFF353027),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF998F80),
    outlineVariant = Color(0xFF4D4639),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF3E382F),
    surfaceDim = Color(0xFF17130B),
    surfaceContainer = Color(0xFF231F17),
    surfaceContainerHigh = Color(0xFF2E2921),
    surfaceContainerHighest = Color(0xFF39342B),
    surfaceContainerLow = Color(0xFF1F1B13),
    surfaceContainerLowest = Color(0xFF110E07),
)

/** Colors the app uses that aren't part of Material's color scheme. */
class ExtraColors(
    /** A negative bubble (the market is cheaper than the real price). */
    val good: Color,
    /** Icons that aren't inside a component with its own icon color. */
    val plainIcon: Color,
)

private val LightExtraColors = ExtraColors(good = Color(0xFF388E3C), plainIcon = Color(0xDD000000))

// Dark green is hard to read on a dark background, so use a lighter one.
private val DarkExtraColors = ExtraColors(good = Color(0xFF81C784), plainIcon = Color.White)

val LocalExtraColors = staticCompositionLocalOf { LightExtraColors }

/** Vazirmatn: free Persian font (SIL Open Font License, see licenses/Vazirmatn-OFL.txt). */
private val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_bold, FontWeight.Bold),
)

private fun style(size: Int, lineHeight: Int, spacing: Double, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontFamily = Vazirmatn,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = spacing.sp,
        localeList = LocaleList("fa-IR"),
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )

private val AppTypography = Typography(
    headlineSmall = style(24, 32, 0.0),
    titleLarge = style(22, 28, 0.0),
    titleMedium = style(16, 24, 0.15, FontWeight.Medium),
    titleSmall = style(14, 20, 0.1, FontWeight.Medium),
    bodyLarge = style(16, 24, 0.5),
    bodyMedium = style(14, 20, 0.25),
    bodySmall = style(12, 16, 0.4),
    labelLarge = style(14, 20, 0.1, FontWeight.Medium),
    labelMedium = style(12, 16, 0.5, FontWeight.Medium),
    labelSmall = style(11, 16, 0.5, FontWeight.Medium),
)

/** The colors on screen, faded while switching between light and dark. */
private fun lerp(from: ColorScheme, to: ColorScheme, t: Float): ColorScheme {
    fun mix(color: ColorScheme.() -> Color) = lerp(from.color(), to.color(), t)
    return to.copy(
        primary = mix { primary },
        onPrimary = mix { onPrimary },
        primaryContainer = mix { primaryContainer },
        inversePrimary = mix { inversePrimary },
        secondaryContainer = mix { secondaryContainer },
        onSecondaryContainer = mix { onSecondaryContainer },
        background = mix { background },
        onBackground = mix { onBackground },
        surface = mix { surface },
        onSurface = mix { onSurface },
        onSurfaceVariant = mix { onSurfaceVariant },
        error = mix { error },
        outline = mix { outline },
        outlineVariant = mix { outlineVariant },
        surfaceContainerHigh = mix { surfaceContainerHigh },
        surfaceContainerHighest = mix { surfaceContainerHighest },
        surfaceContainerLow = mix { surfaceContainerLow },
    )
}

/** Persian font, gold colors and right-to-left layout for the whole app. */
@Composable
fun TalaTheme(dark: Boolean, content: @Composable () -> Unit) {
    val darkness by animateFloatAsState(
        if (dark) 1f else 0f,
        tween(200, easing = LinearEasing),
        label = "theme",
    )
    MaterialTheme(
        colorScheme = when (darkness) {
            0f -> LightColors
            1f -> DarkColors
            else -> lerp(LightColors, DarkColors, darkness)
        },
        typography = AppTypography,
    ) {
        CompositionLocalProvider(
            LocalLayoutDirection provides LayoutDirection.Rtl,
            LocalExtraColors provides if (dark) DarkExtraColors else LightExtraColors,
            content = content,
        )
    }
}
