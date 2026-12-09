package io.github.kalasyan.recompa.ui.nxe.gamepad

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kalasyan.recompa.ui.nxe.NxeColors

/**
 * The session's physical gamepad state. The Activity forwards gamepad key events here
 * ([onKeyEvent] returns true when consumed); the first real gamepad button marks the
 * session active, which flips the UI to show controller glyph prompts. DPAD events are
 * only claimed after a gamepad button was seen, so a physical keyboard keeps its arrows.
 */
object GamepadBus {
    const val BUTTON_A = 96 // KEYCODE_BUTTON_A
    const val BUTTON_B = 97 // KEYCODE_BUTTON_B
    const val BUTTON_L1 = 102 // KEYCODE_BUTTON_L1
    const val BUTTON_R1 = 103 // KEYCODE_BUTTON_R1
    const val BUTTON_START = 108 // KEYCODE_BUTTON_START
    const val BUTTON_SELECT = 109 // KEYCODE_BUTTON_SELECT

    private const val DPAD_UP = 19
    private const val DPAD_DOWN = 20
    private const val DPAD_LEFT = 21
    private const val DPAD_RIGHT = 22

    private val buttons = setOf(BUTTON_A, BUTTON_B, BUTTON_L1, BUTTON_R1, BUTTON_START, BUTTON_SELECT)
    private val dpad = setOf(DPAD_UP, DPAD_DOWN, DPAD_LEFT, DPAD_RIGHT)

    /** Set by the dashboard: (keyCode, isRepeat) -> consumed. Main thread only. */
    @Volatile
    var handler: ((Int, Boolean) -> Boolean)? = null

    private val _active = mutableStateOf(false)

    /** True once a physical gamepad button was pressed this session (glyph prompts show). */
    val active: State<Boolean> get() = _active

    fun onKeyEvent(keyCode: Int, isRepeat: Boolean): Boolean {
        val isButton = keyCode in buttons
        if (isButton) _active.value = true
        val current = handler ?: return false
        return when {
            isButton -> current(keyCode, isRepeat)
            _active.value && keyCode in dpad -> current(keyCode, isRepeat)
            else -> false
        }
    }

    /** The dashboard's own navigation keys, shared with the prompt hints. */
    fun isDpadUp(keyCode: Int) = keyCode == DPAD_UP
    fun isDpadDown(keyCode: Int) = keyCode == DPAD_DOWN
    fun isDpadLeft(keyCode: Int) = keyCode == DPAD_LEFT
    fun isDpadRight(keyCode: Int) = keyCode == DPAD_RIGHT
}

/** One glyph + label hint, e.g. ("A", "Open"). */
data class PadHint(val key: String, val label: String)

/**
 * A row of controller hints that only exists while a physical gamepad has been used —
 * touch users never see it (prompts auto-switch, no glyphs before input).
 */
@Composable
fun GamepadHintRow(
    hints: List<PadHint>,
    modifier: Modifier = Modifier,
) {
    val active = GamepadBus.active.value
    AnimatedVisibility(
        visible = active && hints.isNotEmpty(),
        enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            hints.forEach { hint ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PadGlyph(hint.key)
                    Text(
                        text = hint.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = NxeColors.muted,
                    )
                }
            }
        }
    }
}

/** A letter in a thin ring — the clean vector stand-in for a controller face button. */
@Composable
private fun PadGlyph(key: String, glyphSize: Dp = 20.dp) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val hairline = NxeColors.hairline
    val ringRadius = with(density) { glyphSize.toPx() / 2f - 1.dp.toPx() }
    val strokeWidth = with(density) { 1.5.dp.toPx() }
    Box(Modifier.size(glyphSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(glyphSize)) {
            drawCircle(
                color = hairline,
                radius = ringRadius,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                center = Offset(this.size.width / 2f, this.size.height / 2f),
            )
        }
        Text(
            text = key,
            style = MaterialTheme.typography.labelSmall,
            color = NxeColors.emerald,
        )
    }
}
