package io.github.kalasyan.recompa.ui.nxe

import kotlin.math.pow

/**
 * The 1:1 NXE geometry, in the dashboard's native1280×720 reference units.
 *
 * Two upstream sources, both audited against the reference screenshot and the
 * `SampleScene.unity` serialized values:
 *
 *  **Channel stack** — `riquenunes/pegasus-theme-npe` (`pages/library/LibraryPage.qml`):
 *  left margin92, top margin74, box height149, font41, a three-point path where the
 *  focused channel sits at `height - 21` (scale1, opacity1), the next at `y=30`
 *  (scale0.39, opacity0.2), the last at `y=0` (scale0, opacity0). Items distribute
 *  evenly along the path, so the visible stack interpolates smoothly — exactly the
 *  NXE "active channel big at the bottom of the text stack" look.
 *
 *  **Tile deck** — `joecons97/Nostalgic-Xenia-Dashboard` (`NXEBladeLayoutGroup`, scene
 *  overrides): tile464.3×353.6, per-step scale0.79, compound overlap `1 - 0.88^steps`
 *  (first step forced to0.01 — the scene's `459.66 = 464.3 ×0.99` check), downward
 *  drop `145 × (1 - scale)`, left padding0, tiles left-anchored.
 *
 * Scale rule (pegasus `vpx`): everything is authored for720p and multiplied by
 * `min(height / 720, width / 1000)` — the width term keeps the focused tile plus its
 * first neighbour visible on narrow portrait screens without inflating the layout on
 * ultra-wide20:9 panels (the surplus width simply gives the receding deck more room).
 */
object NxeLayout {
    const val REF_W = 1280f
    const val REF_H = 720f

    /** Uniform reference scale for the current surface. */
    fun scale(widthPx: Float, heightPx: Float): Float {
        if (widthPx <= 0f || heightPx <= 0f) return 1f
        return minOf(heightPx / REF_H, widthPx / 1000f)
    }

    // ---------------------------------------------------------------- channels
    const val CH_LEFT = 92f
    const val CH_TOP = 74f
    const val CH_H = 149f
    const val CH_FONT = 41f
    const val CH_VISIBLE = 5

    /** One channel's place on the stack, in box-local reference units. */
    data class ChannelSlot(val y: Float, val scale: Float, val alpha: Float)

    /**
     * Slots for channels at distance `d` above the focused one (d = 0 is focused).
     * Path: (128, 1.0, 1.0) → (30, 0.39, 0.2) → (0, 0, 0), items spaced evenly over
     * the whole path — the pegasus PathView distribution, precomputed (5 items).
     */
    fun channelSlots(): List<ChannelSlot> {
        val start = CH_H - 21f            //128
        val mid = 30f
        val end = 0f
        val total = start - end           //128
        val seg1 = start - mid            //98
        val step = total / (CH_VISIBLE - 1)
        return (0 until CH_VISIBLE).map { d ->
            val dist = step * d
            if (dist <= seg1) {
                val t = dist / seg1
                ChannelSlot(
                    y = start - dist,
                    scale = 1f - t * (1f - 0.39f),
                    alpha = 1f - t * (1f - 0.2f),
                )
            } else {
                val t = (dist - seg1) / (total - seg1)
                ChannelSlot(
                    y = mid - t * mid,
                    scale = 0.39f * (1f - t),
                    alpha = 0.2f * (1f - t),
                )
            }
        }
    }

    // ------------------------------------------------------------------- deck
    /**
     * Left edge of the hero slot (the focused tile) as a fraction of the surface: the
     * reference dashboard parks it ~11.5% in — 13.5% of a 16:9 screen, 10.8% of 20:9,
     * both inside the 10–14% front-left band the hero must always occupy.
     */
    const val DECK_LEFT = 173f
    const val TILE_W = 464.3f
    const val TILE_H = 353.6f
    const val TILE_SCALE = 0.79f
    const val TILE_OVERLAP = 0.12f
    const val TILE_DROP = 145f
    const val DECK_GAP = 24f
    const val REFLECTION = 50f

    /** Top edge of the focused tile: channels + gap (never overlaps the text stack). */
    val TILE_TOP: Float = CH_TOP + CH_H + DECK_GAP          // 247

    /** Vertical center of the focused tile. */
    val TILE_CENTER: Float = TILE_TOP + TILE_H / 2f          // 423.8

    fun tileScale(step: Int): Float = TILE_SCALE.pow(step)

    private fun tileOverlap(step: Int): Float =
        if (step <= 0) 0f else if (step == 1) 0.01f else 1f - (1f - TILE_OVERLAP).pow(step)

    /** Left edge of tile [step] (0 = focused), relative to [DECK_LEFT].
     *  [tileW] is the per-deck face width: the wide NXE slot (464.3) for
     *  folder/system decks, the portrait card width (235.7) for cover decks so
     *  neighbouring portrait cards step by their own width instead of leaving a
     *  giant gap across an unused4:3 slot. */
    fun tileX(step: Int, tileW: Float = TILE_W): Float {
        var x = 0f
        for (i in 1..step) {
            x += tileW * tileScale(i - 1) * (1f - tileOverlap(i))
        }
        return x
    }

    /**
     * Left edge of a tile sitting [offset] reference steps from the hero — the deck's
     * conveyor: offset 0 anchors the hero, positive offsets step right along the floor
     * line (interpolated so a fractional focus glides smoothly), negative offsets slide
     * the outgoing tile off-screen to the LEFT so it can never cover the hero.
     * [tileW] matches [tileX]: portrait decks travel by card width, folder decks by
     * slot width.
     */
    fun tileLeft(offset: Float, tileW: Float = TILE_W): Float =
        if (offset >= 0f) {
            if (offset <= 0f) 0f else {
                val step = kotlin.math.floor(offset).toInt()
                val frac = offset - step
                val a = tileX(step, tileW)
                val b = tileX(step + 1, tileW)
                a + (b - a) * frac
            }
        } else {
            // Full tile width of travel: at offset -1 the right edge sits exactly at the
            // hero's left edge (fully clear of it), and every point in between is left
            // of the hero's left edge in z-order terms (see [tileZ]).
            offset * tileW
        }

    /** Scale of the tile at [offset]: `0.79^offset` ahead, hero size while exiting. */
    fun tileScaleAt(offset: Float): Float =
        if (offset >= 0f) TILE_SCALE.pow(offset) else 1f

    /** How far the tile's centre sinks below the hero centre at [offset]. */
    fun tileDropAt(offset: Float): Float =
        if (offset >= 0f) TILE_DROP * (1f - tileScaleAt(offset)) else 0f

    /** Top edge of the tile's face at [offset], in reference units. */
    fun tileTop(offset: Float): Float =
        TILE_CENTER + tileDropAt(offset) - TILE_H * tileScaleAt(offset) / 2f

    /** Outgoing (offset < 0) tiles fade1 → 0 across their one-step exit. */
    fun tileAlpha(offset: Float): Float =
        if (offset >= 0f) 1f else (1f + offset).coerceIn(0f, 1f)

    /**
     * Draw order: the hero sits on top (0), ahead tiles recede behind it (`-offset`),
     * and an outgoing tile always draws *below* every tile to its right (`offset - 1`),
     * so it slides under the active/upcoming tiles and never covers them.
     */
    fun tileZ(offset: Float): Float =
        if (offset >= 0f) -offset else offset - 1f

    /** How far tile [step]'s center sinks below the focused tile's center. */
    fun tileDrop(step: Int): Float = TILE_DROP * (1f - tileScale(step))

    /** Last step worth rendering before [x] leaves a surface of [widthRef] reference px. */
    fun visibleSteps(widthRef: Float, tileW: Float = TILE_W): Int {
        var step = 0
        while (step < 40 && tileX(step, tileW) - tileX(0, tileW) < widthRef + tileW) step++
        return step
    }

    // ------------------------------------------------------------- bottom bar
    const val ACTIONS_H = 82f
    const val ACTIONS_INSET = 36f
    const val PAGER_BOTTOM = 16f
    const val PAGER_LEFT = 72f

    // ----------------------------------------------------------------- guide
    const val GUIDE_W = 542f
    const val GUIDE_H = 315f
    const val GUIDE_PEEK = 40f
    const val GUIDE_SCALE = 0.96f

    /** Horizontal offset of the guide page at distance [d] from the focused one. */
    fun guideOffset(d: Int): Float = GUIDE_PEEK * d

    /** Vertical scale of the guide page at distance [d]. */
    fun guideScale(d: Int): Float = GUIDE_SCALE.pow(d)
}
