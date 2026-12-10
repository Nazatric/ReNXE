package io.github.kalasyan.recompa.ui.nxe.channels

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import kotlin.math.abs

/**
 * The channel text stack — pegasus-theme-npe's `platformsList` path, ported exactly:
 * the focused channel sits at the bottom of a box at (92, 74) sized149 tall, the next
 * channels climb the two-segment path (scale1 →0.39 →0, opacity1 →0.2 →0) as a ring, so
 * all five channels stay on screen with the active one big and white at the bottom.
 *
 * Vertical swipes (from the parent gesture) and taps on a dimmed channel title switch
 * the channel, each with the reference's `snd_channelup` / `snd_channeldown` cue.
 */
@Composable
fun ChannelStack(
    titles: List<String>,
    active: Int,
    k: Float,
    onSwitch: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val slots = remember { NxeLayout.channelSlots() }
    val palette = NxeColors.palette
    if (titles.isEmpty()) return
    Box(modifier = modifier.fillMaxSize().zIndex(60f)) {
        // Ring: distance d above the focused channel wraps through the list.
        for (d in 0 until NxeLayout.CH_VISIBLE) {
            val index = (active + d) % titles.size
            val slot = slots[d]
            if (slot.alpha <= 0.01f || slot.scale <= 0.02f) continue
            val top = (NxeLayout.CH_TOP + slot.y) * k
            Text(
                text = titles[index],
                color = palette.text.copy(alpha = slot.alpha),
                fontFamily = NxeFont,
                fontSize = (NxeLayout.CH_FONT * slot.scale * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                // Soft dark drop shadow keeps white channel names legible over the
                // bright sky and any tile that slides near the rail.
                style = TextStyle(
                    shadow = Shadow(
                        color = Color.Black.copy(alpha = 0.65f),
                        offset = Offset(1f, 2f),
                        blurRadius = 6f,
                    ),
                ),
                modifier = Modifier
                    .offset(x = (NxeLayout.CH_LEFT * k).dp, y = top.dp)
                    .width((760f * k).dp)
                    .pointerInput(index, titles.size) {
                        detectTapGestures {
                            if (index != active) onSwitch(index) else NxeSound.play("focus")
                        }
                    },
            )
        }
    }
}

/**
 * Vertical swipe zone: one channel step per deliberate upward/downward swipe, under
 * [GestureArbiter]'s strict rules — vertical must dominate by2.2× horizontal and
 * travel at least64 dp, so a diagonal drag on a tile can never switch channels.
 * Attached by the dashboard over the whole screen; the deck claims clearly horizontal
 * drags first, so this only ever sees vertical intent.
 */
fun Modifier.channelSwipe(
    enabled: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
): Modifier = if (!enabled) this else this.pointerInput(Unit) {
    var consumed = false
    var totalY = 0f
    var totalX = 0f
    detectVerticalDragGestures(
        onDragStart = {
            consumed = false
            totalY = 0f
            totalX = 0f
        },
        onVerticalDrag = { change, dragAmount ->
            if (consumed) return@detectVerticalDragGestures
            totalY += dragAmount
            totalX += change.position.x - change.previousPosition.x
            val minPx = with(this) { GestureArbiter.CHANNEL_MIN_DP.dp.toPx() }
            if (GestureArbiter.channelSwitches(abs(totalX), abs(totalY), minPx)) {
                consumed = true
                change.consume()
                if (totalY < 0) onUp() else onDown()
            }
            // Deliberately NOT consumed otherwise: a drift that never reaches vertical
            // dominance must leave the horizontal deck free to claim the gesture.
        },
        onDragEnd = {
            consumed = false
            totalY = 0f
            totalX = 0f
        },
        onDragCancel = {
            consumed = false
            totalY = 0f
            totalX = 0f
        },
    )
}
