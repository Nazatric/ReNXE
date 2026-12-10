package io.github.kalasyan.recompa.ui.nxe.channels

import kotlin.math.abs

/**
 * Strict axis arbitration between the horizontal tile deck and the vertical channel
 * swipe, so a diagonal thumb never fires the wrong gesture.
 *
 * Pure JVM: the numbers here are unit-tested directly (`GestureArbiterTest`).
 *
 * Rules:
 *  - the deck claims a drag only after [deckClaimPx] of horizontal movement that is at
 *    least [DECK_DOMINANCE]× the vertical movement — a tap never moves the carousel,
 *    and a channel swipe can never be stolen by a slightly horizontal drag;
 *  - the deck only *abandons* once vertical movement clearly dominates (at least
 *    [CHANNEL_DOMINANCE]× horizontal), otherwise it keeps waiting for the gesture to
 *    declare itself — no more mid-swipe deaths from a10 px wobble;
 *  - a channel switch fires only at [CHANNEL_DOMINANCE]× vertical dominance AND past
 *    [CHANNEL_MIN_DP] of travel — `dx=40dp, dy=35dp` triggers nothing.
 */
object GestureArbiter {

    /** Horizontal movement must exceed vertical by this factor for the deck to claim. */
    const val DECK_DOMINANCE = 1.5f

    /** Vertical movement must exceed horizontal by this factor to switch channels. */
    const val CHANNEL_DOMINANCE = 2.2f

    /** Minimum deliberate vertical travel, in dp, before a channel may switch. */
    const val CHANNEL_MIN_DP = 64f

    /** The deck may start tracking a horizontal drag. */
    fun deckClaims(dx: Float, dy: Float, touchSlopPx: Float): Boolean =
        abs(dx) > touchSlopPx && abs(dx) > DECK_DOMINANCE * abs(dy)

    /** The gesture is vertical enough that the deck should stop waiting. */
    fun deckAbandons(dx: Float, dy: Float, touchSlopPx: Float): Boolean =
        abs(dy) > touchSlopPx && abs(dy) >= CHANNEL_DOMINANCE * abs(dx)

    /** One deliberate vertical swipe steps the channel rail. */
    fun channelSwitches(dx: Float, dy: Float, minDp: Float = CHANNEL_MIN_DP): Boolean =
        abs(dy) > CHANNEL_DOMINANCE * abs(dx) && abs(dy) > minDp
}
