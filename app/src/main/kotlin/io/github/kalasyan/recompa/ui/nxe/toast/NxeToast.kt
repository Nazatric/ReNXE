package io.github.kalasyan.recompa.ui.nxe.toast

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import kotlinx.coroutines.delay

/**
 * The achievement-style toast pill, modelled on dashx360's `SignInToast` (rounded pill
 * with a glow border, two text lines, scale-and-fade entrance, auto dismissal) and
 * positioned like the NXE notification area — bottom centre of the screen.
 */
class NxeToastState {
    var visible by mutableStateOf(false)
        internal set
    var line1 by mutableStateOf("")
        internal set
    var line2 by mutableStateOf("")
        internal set
    /** Bumped on every show so the host restarts its auto-dismiss timer. */
    var stamp by mutableStateOf(0)
        internal set

    fun show(first: String, second: String = "") {
        line1 = first
        line2 = second
        visible = true
        stamp++
        NxeSound.play("select")
    }

    /** Hide immediately (refresh finished): the host fades it out at once. */
    fun dismiss() {
        visible = false
    }
}

@Composable
fun rememberToastState(): NxeToastState = remember { NxeToastState() }

@Composable
fun NxeToastHost(state: NxeToastState, scale: Float, modifier: Modifier = Modifier) {
    val alpha = remember { Animatable(0f) }
    val pop = remember { Animatable(0.6f) }
    LaunchedEffect(state.stamp) {
        if (!state.visible) return@LaunchedEffect
        alpha.snapTo(0f)
        pop.snapTo(0.6f)
        alpha.animateTo(1f, tween(180, easing = EaseOutQuad))
        pop.animateTo(1f, tween(320, easing = EaseOutBack))
        // Auto-dismiss at2.5s, polling so an external dismiss() (refresh
        // finished) fades it out immediately instead of waiting the full beat.
        var waited = 0
        while (waited < 2500 && state.visible) {
            delay(50)
            waited += 50
        }
        state.visible = false
        alpha.animateTo(0f, tween(220))
    }
    if (!state.visible && alpha.value == 0f) return
    val palette = NxeColors.palette
    val w = 319f * scale
    val h = 79f * scale
    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(90f),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .offset(y = (-60f * scale).dp)
                .width(w.dp)
                .height(h.dp)
                .scale(pop.value)
                .alpha(alpha.value)
                .clip(RoundedCornerShape(50))
                .background(
                    Brush.verticalGradient(
                        listOf(palette.panel.copy(alpha = 0.97f), Color(0xFF141A21)),
                    ),
                )
                .border(2.dp, palette.emerald.copy(alpha = 0.85f), RoundedCornerShape(50))
                .padding(horizontal = (20f * scale).dp, vertical = (8f * scale).dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.Text(
                text = state.line1,
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (22f * scale).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (state.line2.isNotBlank()) {
                androidx.compose.material3.Text(
                    text = state.line2,
                    color = palette.emerald,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (17f * scale).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
