package io.github.kalasyan.recompa.ui.nxe.horizon

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import io.github.kalasyan.recompa.ui.nxe.NxeColors

/**
 * The NXE stage: a curved reflective horizon drawn behind the deck. The sky picks up a
 * subtle tint from the focused game's cover art ([tint]); [oled] switches to the
 * Pure-Black Horizon Mode — a `#000000` stage with only crisp emerald/glass accents.
 */
@Composable
fun HorizonCanvas(
    tint: Color,
    oled: Boolean,
    modifier: Modifier = Modifier,
) {
    val animatedTint by animateColorAsState(
        targetValue = if (oled) NxeColors.black else tint,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "skyTint",
    )
    val horizonGlow by animateFloatAsState(
        targetValue = if (oled) 0.55f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "horizonGlow",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val horizonY = h * 0.58f
        val curve = h * 0.075f

        // Sky: black at the top, the cover's tint gathered just above the horizon.
        val sky = if (oled) {
            NxeColors.black
        } else {
            lerp(NxeColors.black, animatedTint.copy(alpha = 0.45f), 1f)
        }
        drawRect(
            brush = Brush.verticalGradient(
                0f to NxeColors.black,
                0.62f to sky,
                1f to lerp(sky, NxeColors.black, 0.35f),
            ),
        )

        // Floor: a reflective plane falling away below the horizon.
        drawRect(
            brush = Brush.verticalGradient(
                horizonY to lerp(NxeColors.black, animatedTint.copy(alpha = 0.22f), if (oled) 0f else 1f),
                h to NxeColors.black,
            ),
            topLeft = Offset(0f, horizonY - curve),
            size = androidx.compose.ui.geometry.Size(w, h - horizonY + curve),
        )

        // The curve itself: a shallow arc, brighter at the crest.
        val horizon = Path().apply {
            moveTo(0f, horizonY + curve)
            quadraticTo(w / 2f, horizonY - curve, w, horizonY + curve)
        }
        val horizonColor = lerp(NxeColors.emerald, Color.White, 0.55f)
            .copy(alpha = 0.32f * horizonGlow)
        drawPath(
            path = horizon,
            color = horizonColor,
            style = Stroke(width = 2.5f * density, cap = StrokeCap.Round),
        )
        drawPath(
            path = horizon,
            color = NxeColors.emerald.copy(alpha = 0.12f * horizonGlow),
            style = Stroke(width = 10f * density, cap = StrokeCap.Round),
        )

        // A soft reflection sheen on the floor right under the crest.
        clipPath(
            path = Path().apply {
                moveTo(0f, horizonY + curve)
                quadraticTo(w / 2f, horizonY - curve, w, horizonY + curve)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            },
        ) {
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.06f * horizonGlow),
                    0.45f to Color.Transparent,
                ),
                topLeft = Offset(0f, horizonY),
                size = androidx.compose.ui.geometry.Size(w, h - horizonY),
            )
        }
    }
}
