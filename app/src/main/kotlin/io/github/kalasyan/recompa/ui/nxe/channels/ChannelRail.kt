package io.github.kalasyan.recompa.ui.nxe.channels

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import io.github.kalasyan.recompa.ui.nxe.NxeColors

/** The games-only channels of the NXE rail. */
enum class NxeChannel(val label: String, val subtitle: String) {
    MY_GAMES("My Games", "Installed, most recently played first"),
    ALL_GAMES("All Games", "The full live Recompa catalog"),
    FAVORITES("Favorites", "Games you starred"),
    UPDATES("Updates & Queue", "Pending updates and active downloads"),
}

/**
 * The vertical channel rail: tap a label, or swipe vertically anywhere on the rail, and the
 * selection snaps channel by channel with spring physics. Touch-first; gamepad d-pad input
 * drives the same [onSelect] callback later.
 */
@Composable
fun ChannelRail(
    selected: NxeChannel,
    onSelect: (NxeChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val rowPx = with(density) { 64.dp.toPx() }
    val currentSelected by rememberUpdatedState(selected)
    val currentOnSelect by rememberUpdatedState(onSelect)
    var dragAccum by remember { mutableFloatStateOf(0f) }
    var index by remember { mutableFloatStateOf(0f) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 16.dp)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = {
                        dragAccum = 0f
                        index = NxeChannel.entries.indexOf(currentSelected).toFloat()
                    },
                    onDrag = { _: Offset, dragAmount: Offset ->
                        dragAccum += dragAmount.y
                        val last = NxeChannel.entries.lastIndex.toFloat()
                        while (dragAccum <= -rowPx * 0.5f) {
                            index = (index + 1f).coerceAtMost(last)
                            currentOnSelect(NxeChannel.entries[index.toInt()])
                            dragAccum += rowPx
                        }
                        while (dragAccum >= rowPx * 0.5f) {
                            index = (index - 1f).coerceAtLeast(0f)
                            currentOnSelect(NxeChannel.entries[index.toInt()])
                            dragAccum -= rowPx
                        }
                    },
                    onDragEnd = { dragAccum = 0f },
                    onDragCancel = { dragAccum = 0f },
                )
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NxeChannel.entries.forEach { channel ->
            ChannelLabel(
                channel = channel,
                selected = channel == selected,
                onClick = { onSelect(channel) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
            )
        }
    }
}

@Composable
private fun ChannelLabel(
    channel: NxeChannel,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val highlight by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "channelHighlight",
    )
    val barAlpha by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "channelBar",
    )
    val background = animateColorAsState(
        targetValue = if (selected) NxeColors.glass else Color.Transparent,
        label = "channelBackground",
    )
    val currentOnClick by rememberUpdatedState(onClick)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 0.dp, topEnd = 8.dp, bottomEnd = 8.dp, bottomStart = 0.dp))
            .background(background.value)
            .graphicsLayer { translationX = (1f - highlight) * -12f * density }
            .pointerInput(channel) { detectTapGestures { currentOnClick() } },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(3.dp)
                .fillMaxHeight()
                .graphicsLayer { alpha = barAlpha }
                .background(NxeColors.emerald),
        )
        Column(modifier = Modifier.padding(start = 14.dp, end = 8.dp)) {
            Text(
                text = channel.label,
                style = MaterialTheme.typography.titleMedium,
                color = if (selected) NxeColors.text else NxeColors.muted,
            )
            Text(
                text = channel.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.muted.copy(alpha = if (selected) 0.9f else 0.45f),
                maxLines = 1,
            )
        }
    }
}

/**
 * The compact channel strip for portrait screens: the same four channels as a horizontally
 * scrollable row of glass chips with the same springy selection.
 */
@Composable
fun ChannelStrip(
    selected: NxeChannel,
    onSelect: (NxeChannel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NxeChannel.entries.forEach { channel ->
            val selectedHere = channel == selected
            val highlight by animateFloatAsState(
                targetValue = if (selectedHere) 1f else 0f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "stripHighlight",
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(NxeColors.glass)
                    .graphicsLayer {
                        scaleX = 0.96f + 0.04f * highlight
                        scaleY = 0.96f + 0.04f * highlight
                        alpha = 0.55f + 0.45f * highlight
                    }
                    .pointerInput(channel) { detectTapGestures { currentOnSelect(channel) } }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(
                    text = channel.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selectedHere) NxeColors.emerald else NxeColors.muted,
                )
            }
        }
    }
}
