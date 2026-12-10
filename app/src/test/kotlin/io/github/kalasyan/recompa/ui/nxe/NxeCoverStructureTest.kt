package io.github.kalasyan.recompa.ui.nxe

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source-structure proofs for the frame-by-frame defects that unit tests of pure
 * functions cannot see: duplicate titles, green-disc bleed, homemade chrome, and
 * the real Xbox 360 Guide shell. Each assertion reads the actual production
 * source, so a regression that re-introduces the defect fails CI.
 */
class NxeCoverStructureTest {

    private fun source(vararg candidates: String): String {
        for (path in candidates) {
            val file = File(path)
            if (file.exists()) return file.readText()
        }
        error("source not found: ${candidates.joinToString()}")
    }

    private fun body(text: String, marker: String): String {
        val start = text.indexOf(marker)
        assertTrue("marker missing: $marker", start >= 0)
        return text.substring(start)
    }

    private val tileFace = source(
        "src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/deck/TileFace.kt",
        "app/src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/deck/TileFace.kt",
    )
    private val coverArt = source(
        "src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/CoverArt.kt",
        "app/src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/CoverArt.kt",
    )
    private val guide = source(
        "src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/guide/GuideOverlay.kt",
        "app/src/main/kotlin/io/github/kalasyan/recompa/ui/nxe/guide/GuideOverlay.kt",
    )

    // ------------------------------------------------------------ defect B

    @Test
    fun `the fallback cover renders zero text so titles can never duplicate`() {
        val fallback = body(coverArt, "fun NxeFallbackCover")
        val end = fallback.indexOf("\n}", fallback.indexOf("Box(modifier)"))
        val fn = fallback.substring(0, if (end > 0) end else fallback.length)
        assertFalse(
            "NxeFallbackCover must be graphics-only (no title/platform text)",
            fn.contains("Text(") || fn.contains("text ="),
        )
        assertTrue(fn.contains("nxe_fallback_tile"))
        assertTrue(fn.contains("nxe_fallback_disc"))
    }

    @Test
    fun `the tile footer is the only title and only on the focused tile`() {
        assertTrue(
            "rear tiles must show no footer text (no clipped half-words)",
            tileFace.contains("item.title.isNotBlank() && focused"),
        )
        // No second title path: the mid-tile status pill is gone.
        assertFalse(
            "floating mid-tile status pills are banned",
            tileFace.contains("if (sub != null)"),
        )
    }

    // ------------------------------------------------------------ defect C

    @Test
    fun `game covers crop top-center with no fallback under loaded art`() {
        val coverFace = body(tileFace, "private fun CoverFace")
        assertTrue("portrait crop", coverFace.contains("ContentScale.Crop"))
        assertTrue("faces never chopped", coverFace.contains("Alignment.TopCenter"))
        assertTrue("real NXE glass bevel", coverFace.contains("nxe_slot_glass"))
        assertFalse(
            "no blurred-fill bleed behind covers",
            coverFace.contains(".blur("),
        )
        // The fallback only renders inside NxeCoverImage's on-error slot.
        assertTrue(coverFace.contains("NxeFallbackCover(modifier = Modifier.fillMaxSize())"))
    }

    // ------------------------------------------------------------ defect A

    @Test
    fun `the guide is built from real extracted console chrome`() {
        for (asset in listOf(
            "nxe_blades_frame",   // dashx360 StatePngs/games-blades.png shell
            "nxe_guide_edge_l",   // benderthemes guide-blade-overlay-edge-left
            "nxe_guide_edge_r",
            "nxe_row",            // benderthemes guide-panel1 (grey row)
            "nxe_row_focus",      // guide-panel1-focus (green selection bar)
            "nxe_tab_focus",      // button-tab-focus (white active pill)
            "nxe_orb",            // glowing Xbox orb
            "nxe_divider",        // guide-button-seperator
        )) {
            assertTrue("guide must use the real asset $asset", guide.contains(asset))
        }
        assertTrue(
            "closing must snap to fully hidden (no ghosted Guide)",
            guide.contains("groupAlpha.snapTo(0f)"),
        )
        assertTrue(
            "Search must never clip under the keyboard",
            guide.contains("imePadding()"),
        )
    }

    // ------------------------------------------------------------ defect E

    @Test
    fun `every homemade generic icon is deleted from the tree`() {
        val drawableDir = File("src/main/res/drawable").takeIf { it.isDirectory }
            ?: File("app/src/main/res/drawable")
        val banned = listOf(
            "ic_pf_", "ic_store_platform", "ic_store_all", "ic_store_genre",
            "ic_update_all", "ic_system_", "ic_tile_placeholder",
        )
        val present = drawableDir.listFiles()?.map { it.name } ?: emptyList()
        for (prefix in banned) {
            val hit = present.filter { it.startsWith(prefix) }
            assertTrue("homemade icon still present: $hit", hit.isEmpty())
        }
        // Real console logos replaced them.
        assertTrue(present.any { it.startsWith("logo_xbox360") })
        assertTrue(present.any { it.startsWith("logo_wiiu") })
        assertTrue(present.any { it.startsWith("logo_allgames") })
    }
}
