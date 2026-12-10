package io.github.kalasyan.recompa.ui.nxe

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.kalasyan.recompa.R

/**
 * The authentic NXE palette, sampled from the NXE reference artwork the app ships
 * (`nxe_bg.png` from riquenunes/pegasus-theme-npe — green wallpaper under the
 * curved-horizon floor — plus the dashx360 guide chrome):
 *
 *  - [skyTop]/[floor] come from `nxe_bg.png` (green sky over a reflective floor),
 *  - [tileGreen] from the reference's glossy lime tile face,
 *  - [panel]/[panelEdge] from the reference's navy settings/details panel,
 *  - [bladeGrey]/[bladeDark] from the reference's dark-silver blade chrome,
 *  - [selectGreen] sampled from the highlighted row of the reference screenshot.
 *
 * OLED mode ([NxePalette.oled]) replaces the sky/floor with pure black and keeps the
 * emerald accents crisp; it is an off-by-default Settings toggle — the authentic green
 * NXE look boots by default.
 */
@Immutable
data class NxePalette(
    val skyTop: Color,
    val horizon: Color,
    val floor: Color,
    val tileGreen: Color,
    val tileGreenDeep: Color,
    val selectGreen: Color,
    val selectGreenDeep: Color,
    val panel: Color,
    val panelEdge: Color,
    val bladeGrey: Color,
    val bladeDark: Color,
    val text: Color,
    val textDim: Color,
    val label: Color,
    val emerald: Color,
    val warning: Color,
    val positive: Color,
    val hairline: Color,
    val glass: Color,
    val black: Color,
)

val NxeLight = NxePalette(
    skyTop = Color(0xFFA4B33C),
    horizon = Color(0xFFF4EBE4),
    floor = Color(0xFF989699),
    tileGreen = Color(0xFFA4CB1D),
    tileGreenDeep = Color(0xFF7BB900),
    selectGreen = Color(0xFF81B03D),
    selectGreenDeep = Color(0xFF4E7A1E),
    panel = Color(0xFF273240),
    panelEdge = Color(0xFF5A6773),
    bladeGrey = Color(0xFFC1C6C7),
    bladeDark = Color(0xFF42505E),
    text = Color.White,
    textDim = Color(0xFFB9C0C6),
    label = Color(0xFF42505E),
    emerald = Color(0xFF8CC63F),
    warning = Color(0xFFF2C14E),
    positive = Color(0xFF8CC63F),
    hairline = Color(0x33FFFFFF),
    glass = Color(0x33FFFFFF),
    black = Color.Black,
)

/** Pure-black stage with the same crisp emerald accents; the off-by-default OLED toggle. */
val NxeOled = NxeLight.copy(
    skyTop = Color.Black,
    horizon = Color.Black,
    floor = Color.Black,
    panel = Color(0xFF0A0E12),
    panelEdge = Color(0xFF2A323B),
    glass = Color(0x14FFFFFF),
)

/** Fonts come straight from the repo: `Assets/Resources/NXD.ttf` → `res/font/nxd.ttf`. */
val NxeFont = FontFamily(Font(R.font.nxd))

/** All NXE text styles, in the dashboard's own type ramp (sizes in reference px × sp). */
object NxeType {
    val channel = TextStyle(fontFamily = NxeFont, fontSize = 41.sp, fontWeight = FontWeight.Normal)
    val title = TextStyle(fontFamily = NxeFont, fontSize = 48.sp, fontWeight = FontWeight.Normal)
    val tileTitle = TextStyle(fontFamily = NxeFont, fontSize = 42.sp, fontWeight = FontWeight.Normal)
    val tileSubtitle = TextStyle(fontFamily = NxeFont, fontSize = 30.sp, fontWeight = FontWeight.Normal)
    val pager = TextStyle(fontFamily = NxeFont, fontSize = 24.sp)
    val action = TextStyle(fontFamily = NxeFont, fontSize = 24.sp)
    val guideTab = TextStyle(fontFamily = NxeFont, fontSize = 26.sp)
    val body = TextStyle(fontFamily = NxeFont, fontSize = 24.sp)
    val bodySmall = TextStyle(fontFamily = NxeFont, fontSize = 20.sp)
    val label = TextStyle(fontFamily = NxeFont, fontSize = 18.sp)
}

val LocalNxePalette = staticCompositionLocalOf { NxeLight }

@Composable
fun NxeTheme(
    oled: Boolean = false,
    content: @Composable () -> Unit,
) {
    // The NXE look is a fixed design; system dark mode does not restyle it (OLED is a
    // deliberate in-app toggle instead).
    val palette = if (oled) NxeOled else NxeLight
    val scheme = darkColorScheme(
        primary = palette.emerald,
        background = palette.black,
        surface = palette.panel,
        onPrimary = palette.black,
        onBackground = palette.text,
        onSurface = palette.text,
    )
    CompositionLocalProvider(LocalNxePalette provides palette) {
        MaterialTheme(colorScheme = scheme, typography = Typography(), content = content)
    }
}

/** Current NXE palette, readable from any composable through [LocalNxePalette]. */
object NxeColors {
    val palette: NxePalette
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current

    val muted: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.textDim

    val emerald: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.emerald

    val hairline: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.hairline

    val warning: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.warning

    val positive: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.positive

    val text: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.text

    val textDim: Color
        @Composable @ReadOnlyComposable get() = LocalNxePalette.current.textDim
}
