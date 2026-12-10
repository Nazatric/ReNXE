package io.github.kalasyan.recompa.ui.nxe

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound

/**
 * The dashboard's button, styled after the reference's highlighted settings row: a
 * glossy green pill for primary actions, a dark glass pill for secondary ones, and a
 * dimmed inert state for statuses. [onClick] null renders the pill dimmed.
 */
@Composable
fun NxeButton(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Boolean = true,
    compact: Boolean = false,
    glow: Boolean = false,
    k: Float = 1f,
) {
    val palette = NxeColors.palette
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                when {
                    onClick == null -> Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.06f)),
                    )
                    accent -> Brush.verticalGradient(
                        listOf(palette.selectGreen, palette.selectGreenDeep),
                    )
                    else -> Brush.verticalGradient(
                        listOf(palette.panel.copy(alpha = 0.92f), Color(0xFF141A21)),
                    )
                },
            )
            .border(
                width = 1.dp,
                color = when {
                    onClick == null -> palette.hairline
                    accent -> Color.White.copy(alpha = 0.35f)
                    else -> palette.panelEdge
                },
                shape = shape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        NxeSound.play("select")
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .alpha(if (onClick != null) 1f else 0.55f)
            .padding(horizontal = if (compact) 12.dp else 18.dp, vertical = if (compact) 6.dp else 10.dp)
            // Glowing green focus halo — outermost so the blur is never clipped away.
            .then(
                if (glow && onClick != null) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = shape,
                        ambientColor = palette.emerald,
                        spotColor = palette.emerald,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (accent && onClick != null) Color.White else palette.text,
            fontFamily = NxeFont,
            fontSize = ((if (compact) 17f else 21f) * k).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A dimmable status chip (Installed / Recommended / Optional …). */
@Composable
fun NxeChip(label: String, modifier: Modifier = Modifier, k: Float = 1f) {
    val palette = NxeColors.palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(palette.glass)
            .border(1.dp, palette.hairline, RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            // High-contrast tag: near-white on the glass chip, never dim-on-dim.
            color = Color(0xFFF0F4F8),
            fontFamily = FontFamily.SansSerif,
            fontSize = (16f * k).sp,
            maxLines = 1,
        )
    }
}

/** An uppercase section header, NXE blade style. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, k: Float = 1f) {
    val palette = NxeColors.palette
    Text(
        text = text.uppercase(),
        color = palette.emerald,
        fontFamily = NxeFont,
        fontSize = (16f * k).sp,
        modifier = modifier.padding(top = (8f * k).dp),
    )
}

/** Full-width spacer used between modal sections. */
@Composable
fun SectionGap() {
    Box(Modifier.fillMaxWidth().padding(top = 4.dp))
}
