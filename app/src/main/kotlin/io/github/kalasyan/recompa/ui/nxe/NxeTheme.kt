package io.github.kalasyan.recompa.ui.nxe

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The NXE palette: an OLED-black horizon with crisp emerald/glass accents, the base the
 * curved-horizon backdrop and the blades are built on. Pure black keeps AMOLED panels off
 * behind the dashboard, exactly like the console's blades over a dark stage.
 */
object NxeColors {
    /** The stage: pure black behind the horizon. */
    val black = Color(0xFF000000)
    /** Glass panels, blades and cards. */
    val glass = Color(0xFF101613)
    /** Hairlines and card borders. */
    val hairline = Color(0xFF2A352F)
    /** Focus glow, primary pills, selection. */
    val emerald = Color(0xFF3DDC84)
    /** Softer emerald for glows and reflections. */
    val emeraldDim = Color(0x663DDC84)
    /** Primary text. */
    val text = Color(0xFFF1F4F2)
    /** Secondary text. */
    val muted = Color(0xFF9AA5A0)
    /** Good news: installed badges, verified checks. */
    val positive = Color(0xFF7CE38B)
    /** Alerts: failed downloads, signature breaks. */
    val warning = Color(0xFFFFB74D)
}

private val NxeColorScheme = darkColorScheme(
    primary = NxeColors.emerald,
    onPrimary = NxeColors.black,
    secondary = NxeColors.emerald,
    onSecondary = NxeColors.black,
    background = NxeColors.black,
    onBackground = NxeColors.text,
    surface = NxeColors.glass,
    onSurface = NxeColors.text,
    surfaceVariant = NxeColors.glass,
    onSurfaceVariant = NxeColors.muted,
    outline = NxeColors.hairline,
    error = NxeColors.warning,
)

private val NxeTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 26.sp,
        letterSpacing = 1.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.8.sp,
    ),
)

/** The accent, readable anywhere a composable needs the emerald without the full scheme. */
val NxeLocalAccent = staticCompositionLocalOf { NxeColors.emerald }

@Composable
fun NxeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NxeColorScheme, typography = NxeTypography) {
        CompositionLocalProvider(NxeLocalAccent provides NxeColors.emerald, content = content)
    }
}

/** The current accent, for code that prefers the local over [NxeColors.emerald]. */
val nxeAccent: Color
    @Composable @ReadOnlyComposable get() = NxeLocalAccent.current
