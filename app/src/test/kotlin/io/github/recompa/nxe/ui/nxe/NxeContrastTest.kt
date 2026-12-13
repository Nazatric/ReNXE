package io.github.recompa.nxe.ui.nxe

import androidx.compose.ui.graphics.Color
import io.github.recompa.nxe.ui.nxe.details.DetailsColors
import io.github.recompa.nxe.ui.nxe.guide.GuidePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG contrast proofs for the frame-by-frame fix round: Guide rows can never
 * be black-on-black again, the focused row's white text stays readable across
 * the real highlight art, and the Install/Play bar is white-on-green with the
 * open "release history" row white-on-`#263038`.
 */
class NxeContrastTest {

    /** Relative luminance (WCAG2.1 sRGB). */
    private fun luminance(c: Color): Double {
        fun ch(v: Float): Double {
            val s = v.toDouble()
            return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }

    private fun ratio(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun guideUnfocusedRowsAreLightOnSlateNeverDarkOnDark() {
        val textOnBase = ratio(GuidePalette.rowText, GuidePalette.rowBase)
        assertTrue("row label must be AAA on the slate base (was $textOnBase)",
            textOnBase >= 7.0)
        val subOnBase = ratio(GuidePalette.rowSub, GuidePalette.rowBase)
        assertTrue("row sub-label must clear AA (was $subOnBase)", subOnBase >= 4.5)
        // The real `nxe_row` border art paints #4C4C4C over the slate — the
        // label sits on it too and must stay readable there.
        val textOnArt = ratio(GuidePalette.rowText, Color(0xFF4C4C4C))
        assertTrue("row label must clear AA on the real row art (was $textOnArt)",
            textOnArt >= 4.5)
        // Explicit proof against the exact reported defect.
        assertTrue("never dark-on-dark", luminance(GuidePalette.rowText) > 0.5)
        assertTrue("base must be a dark row", luminance(GuidePalette.rowBase) < 0.1)
    }

    @Test
    fun guideFocusedRowWhiteTextStaysReadableAcrossTheHighlightArt() {
        // Worst case: the real `nxe_row_focus` at FULL alpha painted at the
        // Row's0.40 opacity over the dark base — the brightest the bar gets.
        val artT = 0.40f
        fun over(base: Color): Color = Color(
            red = base.red + (1f - base.red) * artT,
            green = base.green + (1f - base.green) * artT,
            blue = base.blue + (1f - base.blue) * artT,
            alpha = 1f,
        )
        val brightest = over(GuidePalette.focusBase)
        val onBright = ratio(GuidePalette.focusText, brightest)
        assertTrue("white on the brightest focus bar must clear AA (was $onBright)",
            onBright >= 4.5)
        val onBase = ratio(GuidePalette.focusText, GuidePalette.focusBase)
        assertTrue("white on the focus base must clear AA (was $onBase)", onBase >= 4.5)
        assertEquals(Color.White, GuidePalette.focusText)
    }

    @Test
    fun guideTabsAreConciseAndCanNeverEllipsize() {
        // The four blade labels — short enough for Clip to be a formality.
        assertEquals(
            listOf("Search", "Games", "Downloads", "Settings"),
            io.github.recompa.nxe.ui.nxe.guide.GuideTab.entries.map { it.label },
        )
        io.github.recompa.nxe.ui.nxe.guide.GuideTab.entries.forEach { tab ->
            assertTrue("${tab.label} must fit one line (<=10 chars)", tab.label.length <= 10)
            assertTrue(!tab.label.contains("\u2026"))
        }
    }

    @Test
    fun detailsSecondaryRowsAreWhiteAndLightSubOnDarkFrostedBar() {
        // Game Files Setup / Versions & Rollback / Favorites: white title and
        // #C8D4DE subtitle on #222B35 — AA in both directions.
        val title = ratio(Color.White, DetailsColors.secondaryBar)
        assertTrue("white title on #222B35 (was $title)", title >= 4.5)
        val sub = ratio(DetailsColors.secondarySub, DetailsColors.secondaryBar)
        assertTrue("#C8D4DE subtitle on #222B35 (was $sub)", sub >= 4.5)
        assertEquals(Color(0xFF222B35), DetailsColors.secondaryBar)
        assertEquals(Color(0xFFC8D4DE), DetailsColors.secondarySub)
    }

    @Test
    fun installBarIsWhiteBoldOnPlayGreen() {
        assertEquals(Color.White, DetailsColors.primaryLabel)
        assertEquals(Color(0xFF4F8A08), DetailsColors.primaryTop)
        assertEquals(Color(0xFF6FA815), DetailsColors.primaryBottom)
        // The pale yellow-green top stop that made Install unreadable is gone.
        assertTrue("primary top must be a real mid green, not pale yellow-green",
            DetailsColors.primaryTop.green > DetailsColors.primaryTop.red &&
                DetailsColors.primaryTop.green > DetailsColors.primaryTop.blue)
    }

    @Test
    fun releaseHistoryRowIsWhiteOnDarkSlate() {
        assertEquals(Color(0xFF263038), DetailsColors.historyRow)
        val ratio = ratio(Color.White, DetailsColors.historyRow)
        assertTrue("white on #263038 must be AAA (was $ratio)", ratio >= 7.0)
    }
}
