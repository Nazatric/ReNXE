package io.github.kalasyan.recompa.ui.nxe.channels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The touch-arbitration contract the user tested on a phone: taps never move the
 * deck, a diagonal drag (`dx=40dp, dy=35dp`) never switches channels, and a channel
 * only steps on a deliberate vertical swipe (2.2x dominance past 64 dp).
 */
class GestureArbiterTest {

    // ---- taps stay dead-still ------------------------------------------------

    @Test
    fun `tiny movement inside touch slop never claims the deck`() {
        assertFalse(GestureArbiter.deckClaims(dx = 6f, dy = 2f, touchSlopPx = 8f))
        assertFalse(GestureArbiter.deckClaims(dx = 0f, dy = 0f, touchSlopPx = 8f))
        assertFalse(GestureArbiter.deckClaims(dx = 7f, dy = 7f, touchSlopPx = 8f))
    }

    @Test
    fun `a tap never switches channels`() {
        assertFalse(GestureArbiter.channelSwitches(dx = 3f, dy = 5f))
        assertFalse(GestureArbiter.channelSwitches(dx = 0f, dy = 20f))
    }

    // ---- the tested diagonal -------------------------------------------------

    @Test
    fun `diagonal dx40 dy35 never switches the channel`() {
        // The user's exact failing gesture: mostly horizontal with a fat vertical
        // component. 35 < 2.2 * 40, so it is not a channel swipe...
        assertFalse(GestureArbiter.channelSwitches(dx = 40f, dy = 35f))
        // ...and it is not a deck swipe either: 40 < 1.5 * 35 is false, so the deck
        // must keep waiting instead of stealing it (40 > 1.5 * 35 would claim).
        assertFalse(GestureArbiter.deckClaims(dx = 40f, dy = 35f, touchSlopPx = 8f))
    }

    @Test
    fun `the same diagonal does not abandon the deck either`() {
        // 35 < 2.2 * 40: not vertical dominance, so the deck keeps waiting for the
        // gesture to declare itself instead of dying mid-drag.
        assertFalse(GestureArbiter.deckAbandons(dx = 40f, dy = 35f, touchSlopPx = 8f))
    }

    // ---- clean axes ----------------------------------------------------------

    @Test
    fun `clean horizontal past slop claims the deck`() {
        assertTrue(GestureArbiter.deckClaims(dx = 30f, dy = 4f, touchSlopPx = 8f))
        assertTrue(GestureArbiter.deckClaims(dx = 30f, dy = 19f, touchSlopPx = 8f)) // 30 > 1.5 * 19
    }

    @Test
    fun `clean vertical past dominance and 64dp switches the channel`() {
        assertTrue(GestureArbiter.channelSwitches(dx = 5f, dy = 80f))   // 80 > 11, > 64
        assertTrue(GestureArbiter.channelSwitches(dx = 30f, dy = 70f))  // 70 > 66, > 64
        assertTrue(GestureArbiter.channelSwitches(dx = -10f, dy = -90f)) // signs are irrelevant
    }

    @Test
    fun `vertical dominance below the 64dp minimum does not switch`() {
        assertFalse(GestureArbiter.channelSwitches(dx = 0f, dy = 40f))  // short of 64
        assertFalse(GestureArbiter.channelSwitches(dx = 4f, dy = 64f))  // not strictly past 64
    }

    @Test
    fun `deck only abandons on clear vertical dominance`() {
        assertTrue(GestureArbiter.deckAbandons(dx = 10f, dy = 70f, touchSlopPx = 8f)) // 70 > 22
        assertFalse(GestureArbiter.deckAbandons(dx = 30f, dy = 40f, touchSlopPx = 8f)) // 40 < 66
        assertFalse(GestureArbiter.deckAbandons(dx = 20f, dy = 5f, touchSlopPx = 8f))  // horizontal
    }

    @Test
    fun `deck claim requires explicit horizontal dominance (1_5x)`() {
        // Equal axes: neither side wins — no claim, no abandon, no switch.
        assertFalse(GestureArbiter.deckClaims(dx = 50f, dy = 50f, touchSlopPx = 8f))
        assertFalse(GestureArbiter.deckAbandons(dx = 50f, dy = 50f, touchSlopPx = 8f))
        assertFalse(GestureArbiter.channelSwitches(dx = 50f, dy = 50f))
        // Just over the line claims.
        assertTrue(GestureArbiter.deckClaims(dx = 50f, dy = 30f, touchSlopPx = 8f))
    }
}
