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
    const val DECK_LEFT = 95f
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

    /** Left edge of tile [step] (0 = focused), relative to [DECK_LEFT]. */
    fun tileX(step: Int): Float {
        var x = 0f
        for (i in 1..step) {
            x += TILE_W * tileScale(i - 1) * (1f - tileOverlap(i))
        }
        return x
    }

    /** How far tile [step]'s center sinks below the focused tile's center. */
    fun tileDrop(step: Int): Float = TILE_DROP * (1f - tileScale(step))

    /** Last step worth rendering before [x] leaves a surface of [widthRef] reference px. */
    fun visibleSteps(widthRef: Float): Int {
        var step = 0
        while (step < 40 && tileX(step) - tileX(0) < widthRef + TILE_W) step++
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
