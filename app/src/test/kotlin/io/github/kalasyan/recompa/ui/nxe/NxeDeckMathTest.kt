package io.github.kalasyan.recompa.ui.nxe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Carousel layout math — the on-device frame-by-frame contract:
 *
 *  - offset 0 anchors the hero at the deck's left (front-left band ~10–14%),
 *  - offset > 0 steps RIGHT with a monotonically shrinking scale and falling z,
 *  - offset < 0 slides strictly LEFT of the hero, fading 1 → 0, fully clear at −1,
 *  - z-order never lets an outgoing tile paint over the active or upcoming tiles,
 *  - where two tiles' real rects overlap, they are always z-sorted correctly.
 */
class NxeDeckMathTest {

    @Test
    fun heroAnchorsAtZeroOffset() {
        assertEquals(0f, NxeLayout.tileLeft(0f), 1e-4f)
        assertEquals(1f, NxeLayout.tileScaleAt(0f), 1e-6f)
        assertEquals(0f, NxeLayout.tileZ(0f), 1e-6f)
        assertEquals(1f, NxeLayout.tileAlpha(0f), 1e-6f)
        // Face top = centre − half the (scaled) face: the hero sits in the deck band.
        assertEquals(NxeLayout.TILE_CENTER - NxeLayout.TILE_H / 2f, NxeLayout.tileTop(0f), 1e-3f)
    }

    @Test
    fun aheadTilesStepRightWithShrinkingScaleAndFallingZ() {
        var prevX = NxeLayout.tileLeft(0f)
        var prevScale = Float.MAX_VALUE
        var prevZ = Float.MAX_VALUE
        for (i in 1..8) {
            val offset = i.toFloat()
            val x = NxeLayout.tileLeft(offset)
            val scale = NxeLayout.tileScaleAt(offset)
            val z = NxeLayout.tileZ(offset)
            assertTrue("tile $i must step right of tile ${i - 1}", x > prevX)
            assertTrue("tile $i must shrink", scale < prevScale)
            assertTrue("tile $i must recede in z", z < prevZ)
            assertEquals(-offset, z, 1e-6f)
            prevX = x
            prevScale = scale
            prevZ = z
        }
    }

    @Test
    fun fractionalFocusGlideIsMonotonicRight() {
        var prev = NxeLayout.tileLeft(0f)
        var focus = 0.1f
        while (focus <= 8f) {
            val x = NxeLayout.tileLeft(focus)
            assertTrue("glide must never move left at focus=$focus", x >= prev - 1e-4f)
            prev = x
            focus += 0.1f
        }
    }

    @Test
    fun behindTilesSlideLeftOfHeroAndFadeOut() {
        var prevX = 0f
        var prevAlpha = 1f
        for (step in 1..10) {
            val offset = -step / 10f
            val x = NxeLayout.tileLeft(offset)
            assertTrue("offset $offset must sit left of the hero", x < 0f)
            assertTrue("exit must keep moving left", x < prevX)
            val alpha = NxeLayout.tileAlpha(offset)
            assertTrue("offset $offset must fade", alpha < prevAlpha)
            assertTrue(alpha in 0f..1f)
            prevX = x
            prevAlpha = alpha
        }
        // At −1 the tile's right edge exactly reaches the hero's left edge (fully
        // clear of it) and it has faded to nothing.
        assertEquals(0f, NxeLayout.tileLeft(-1f) + NxeLayout.TILE_W, 1e-3f)
        assertEquals(0f, NxeLayout.tileAlpha(-1f), 1e-6f)
        // Beyond −1 there is nothing left to draw.
        assertTrue(NxeLayout.tileAlpha(-1.5f) <= 0f)
    }

    @Test
    fun outgoingTileAlwaysDrawsBelowTilesToItsRight() {
        var focus = 0f
        while (focus < 6f) {
            for (i in 0..6) {
                val offset = i - focus
                if (offset < -0.001f && offset >= -1f) {
                    val zOut = NxeLayout.tileZ(offset)
                    val nextOffset = offset + 1f
                    val zNext = NxeLayout.tileZ(nextOffset)
                    assertTrue(
                        "outgoing z=$zOut must be below next z=$nextOffset at focus=$focus i=$i",
                        zOut < zNext,
                    )
                }
            }
            focus += 0.25f
        }
    }

    @Test
    fun overlappingRealRectsAreAlwaysZSorted() {
        var focus = 0f
        while (focus < 6f) {
            for (i in 0..7) {
                val a = i - focus
                if (a < -1f) continue
                val aLeft = NxeLayout.tileLeft(a)
                val aRight = aLeft + NxeLayout.TILE_W * NxeLayout.tileScaleAt(a)
                for (j in i + 1..8) {
                    val b = j - focus
                    if (b > 8f) continue
                    val bLeft = NxeLayout.tileLeft(b)
                    // Real-rect overlap (the hero/next overlap band and the exit band).
                    if (bLeft < aRight - 1e-3f) {
                        val zA = NxeLayout.tileZ(a)
                        val zB = NxeLayout.tileZ(b)
                        if (a < 0f) {
                            // The outgoing tile must paint UNDER everything right of it.
                            assertTrue(
                                "outgoing must be below at focus=$focus i=$i j=$j ($zA vs $zB)",
                                zA < zB,
                            )
                        } else {
                            // Nearer the hero = visually on top of the ones further right.
                            assertTrue(
                                "nearer tile on top at focus=$focus i=$i j=$j ($zA vs $zB)",
                                zA > zB,
                            )
                        }
                    }
                }
            }
            focus += 0.25f
        }
    }

    @Test
    fun heroLandsInTheFrontLeftBandOn16x9And20x9() {
        // ref k = min(H/720, W/1000); hero X% = DECK_LEFT · k / W.
        fun heroPercent(h: Float, w: Float): Float {
            val k = minOf(h / 720f, w / 1000f)
            return (NxeLayout.DECK_LEFT * k) / w
        }
        val sixteenByNine = heroPercent(720f, 1280f)   // 1.778
        val twentyByNine = heroPercent(720f, 1600f)    // 2.222
        assertTrue("16:9 hero at $sixteenByNine", sixteenByNine in 0.10f..0.14f)
        assertTrue("20:9 hero at $twentyByNine", twentyByNine in 0.10f..0.14f)
    }

    @Test
    fun channelRailAndFocusedCoverStayInSeparateZonesOn20x9And16x9() {
        // Real device surfaces: 20:9 2712x1220 and 16:9 1920x1080. The channel text
        // stack owns the upper-left safe band; the deck sits strictly below it with
        // positive pixel clearance, so channel labels can NEVER touch a cover.
        for ((w, h) in listOf(2712 to 1220, 1920 to 1080)) {
            val k = minOf(h / 720f, w / 1000f)
            val slots = NxeLayout.channelSlots()
            // Lowest glyph of the rail: the focused channel's line box.
            val glyphBottomPx = (NxeLayout.CH_TOP + slots[0].y + NxeLayout.CH_FONT) * k
            val coverTopPx = NxeLayout.TILE_TOP * k
            assertTrue(
                "${w}x$h: channel glyph bottom $glyphBottomPx must stay above cover top $coverTopPx",
                glyphBottomPx < coverTopPx,
            )
            assertTrue(
                "${w}x$h: clearance must be strictly positive",
                coverTopPx - glyphBottomPx > 0f,
            )
            // The hero stays in its front-left band on both aspects (no drift under
            // the rail or off the right edge).
            val heroLeftPx = NxeLayout.DECK_LEFT * k
            assertTrue(heroLeftPx / w in 0.10f..0.14f)
        }
    }

    @Test
    fun reflectionNeverCollidesWithThePagerOn20x9And16x9() {
        // Floor reflection bottom vs the "1 of 1" pager pinned to the bottom edge,
        // in pixels on both reference surfaces.
        for ((w, h) in listOf(2712 to 1220, 1920 to 1080)) {
            val k = minOf(h / 720f, w / 1000f)
            val reflectionBottomPx =
                (NxeLayout.tileTop(0f) + NxeLayout.TILE_H + NxeLayout.REFLECTION) * k
            // Pager line: bottom inset 16 ref + one 24sp line (~1.2 em).
            val pagerTopPx = h - (NxeLayout.PAGER_BOTTOM + 24f * 1.2f) * k
            assertTrue(
                "${w}x$h: reflection $reflectionBottomPx must end above the pager $pagerTopPx",
                reflectionBottomPx < pagerTopPx,
            )
            // And the whole reflection band stays above the actions row (664 ref).
            assertTrue(reflectionBottomPx < 664f * k)
        }
    }

    @Test
    fun deckNeverOverlapsTheChannelTextStackOrReflectionBand() {
        // Channels end at 243 ref px (glyphs), tiles start at TILE_TOP; the tile floor
        // + reflection must stay above the actions bar (≥ 664).
        val channelGlyphBottom = 243f
        assertTrue("tile top must clear the channel rail", NxeLayout.TILE_TOP > channelGlyphBottom)
        val reflectionBottom = NxeLayout.tileTop(0f) + NxeLayout.TILE_H + NxeLayout.REFLECTION
        assertTrue("reflection must stay above the actions row", reflectionBottom < 664f)
        // Exiting tiles never rise above the hero band.
        for (step in 1..10) {
            val top = NxeLayout.tileTop(-step / 10f)
            assertEquals(NxeLayout.tileTop(0f), top, 1e-3f)
        }
    }

    @Test
    fun portraitDecksStepByCardWidthSoNoGiantGapOpens() {
        // The on-device defect: portrait covers stepped by the464-wide slot left
        // a ~200-unit hole between tile1 and tile2. Portrait decks step by the
        // card width itself (235.7).
        val card = NxeLayout.TILE_H * (2f / 3f)
        assertEquals(235.7f, card, 0.05f)
        val step1 = NxeLayout.tileLeft(1f, card)
        assertTrue("portrait step must advance", step1 > card * 0.9f)
        assertTrue(
            "portrait neighbour must start within one card width (was a giant gap)",
            step1 < card,
        )
        // The outgoing portrait tile clears the hero by exactly one face width.
        assertEquals(0f, NxeLayout.tileLeft(-1f, card) + card, 1e-4f)
        // Wide (folder/system) decks keep the classic slot step — default param
        // is unchanged, so the original invariant still holds.
        assertEquals(NxeLayout.tileLeft(1f), NxeLayout.tileLeft(1f, NxeLayout.TILE_W), 1e-4f)
        assertEquals(0f, NxeLayout.tileLeft(-1f) + NxeLayout.TILE_W, 1e-4f)
    }
}
