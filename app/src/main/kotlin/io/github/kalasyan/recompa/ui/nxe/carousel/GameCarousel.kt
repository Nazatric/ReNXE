package io.github.kalasyan.recompa.ui.nxe.carousel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.painter.ColorPainter
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * External handle for the deck: the gamepad's DPAD left/right nudges the focused card
 * without reaching into the composable.
 */
class NxeCarouselController {
    /** Registered by [GameCarousel]; deltas are card counts (-1, +1, ...). */
    var nudge: ((Int) -> Unit)? = null

    fun nudgeBy(delta: Int) {
        nudge?.invoke(delta)
    }
}

/**
 * The horizontal 3D game card deck: angled covers on a virtual carousel that glides with
 * fling momentum and snaps card to card, taps on a side card center it, and a tap on the
 * centered hero card invokes [onHeroTap]. Cards are laid out and transformed inside
 * `offset`/`graphicsLayer` blocks, so dragging animates at draw time without recomposing
 * a single card; only the integer focus crossing re-composes the visible window.
 */
@Composable
fun GameCarousel(
    entries: List<GameEntry>,
    onHeroTap: (GameEntry) -> Unit,
    onFocusChange: (GameEntry) -> Unit,
    controller: NxeCarouselController? = null,
    modifier: Modifier = Modifier,
) {
    if (entries.isEmpty()) return
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val center = remember { Animatable(0f) }
    var boxWidthPx by remember { mutableIntStateOf(0) }
    var boxHeightPx by remember { mutableIntStateOf(0) }

    val lastIndex = entries.lastIndex
    val focus = remember(entries.size) {
        derivedStateOf { center.value.roundToInt().coerceIn(0, lastIndex.coerceAtLeast(0)) }
    }
    // Only cards near the focus compose; the window slides when the focus crosses.
    val window = remember(entries.size) {
        derivedStateOf {
            val f = focus.value
            (f - 5).coerceAtLeast(0)..(f + 5).coerceAtMost(lastIndex)
        }
    }

    val cardWidth: Dp = when {
        boxWidthPx == 0 -> 160.dp
        boxWidthPx / density.density >= 900f -> 200.dp
        boxWidthPx / density.density >= 600f -> 168.dp
        else -> 124.dp
    }
    val cardHeight = cardWidth * 1.5f
    val reflectionHeight = cardWidth * 0.52f
    val spacing = cardWidth * 0.78f

    val currentOnFocus by rememberUpdatedState(onFocusChange)
    val currentOnHeroTap by rememberUpdatedState(onHeroTap)
    LaunchedEffect(entries, focus.value) {
        entries.getOrNull(focus.value)?.let(currentOnFocus)
    }
    // Keep the deck inside the list when entries shrink underneath it.
    LaunchedEffect(entries.size) {
        val max = entries.lastIndex.toFloat()
        if (center.value > max) center.snapTo(max.coerceAtLeast(0f))
    }
    DisposableEffect(controller, entries) {
        controller?.nudge = { delta ->
            scope.launch {
                val target = (focus.value + delta).coerceIn(0f, lastIndex.toFloat())
                center.animateTo(
                    targetValue = target.roundToInt().toFloat(),
                    animationSpec = spring(
                        dampingRatio = 0.9f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
        onDispose { controller?.nudge = null }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { boxWidthPx = it.width; boxHeightPx = it.height }
            .pointerInput(entries) {
                detectTapGestures { position ->
                    if (entries.isEmpty()) return@detectTapGestures
                    val spacingPx = with(density) { spacing.toPx() }
                    val delta = (position.x - boxWidthPx / 2f) / spacingPx
                    val tapped = (center.value + delta).roundToInt().coerceIn(0, lastIndex)
                    if (tapped == focus.value) {
                        currentOnHeroTap(entries[tapped])
                    } else {
                        scope.launch {
                            center.animateTo(
                                targetValue = tapped.toFloat(),
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    }
                }
            }
            .pointerInput(entries, spacing) {
                var velocityPx = 0f
                var lastNanos = 0L
                detectDragGestures(
                    onDragStart = {
                        velocityPx = 0f
                        lastNanos = 0L
                    },
                    onDrag = { _, dragAmount ->
                        val now = System.nanoTime()
                        if (lastNanos != 0L) {
                            val seconds = (now - lastNanos) / 1_000_000_000f
                            if (seconds in 0.0001f..0.1f) {
                                velocityPx = velocityPx * 0.55f + (dragAmount.x / seconds) * 0.45f
                            }
                        }
                        lastNanos = now
                        val spacingPx = with(density) { spacing.toPx() }
                        val target = (center.value - dragAmount.x / spacingPx).coerceIn(0f, lastIndex.toFloat())
                        scope.launch { center.snapTo(target) }
                    },
                    onDragEnd = {
                        val spacingPx = with(density) { spacing.toPx() }
                        val velocityIndex = (-velocityPx / spacingPx).coerceIn(-20f, 20f)
                        velocityPx = 0f
                        lastNanos = 0L
                        scope.launch {
                            // Glide in the fling direction, then spring onto the nearest card.
                            center.animateDecay(velocityIndex, exponentialDecay(0.9f))
                            val settled = center.value.coerceIn(0f, lastIndex.toFloat())
                            if (settled != center.value) center.snapTo(settled)
                            center.animateTo(
                                targetValue = settled.roundToInt().toFloat(),
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                        }
                    },
                    onDragCancel = { velocityPx = 0f },
                )
            },
    ) {
        val cardWidthPx = with(density) { cardWidth.toPx() }
        val cardHeightPx = with(density) { cardHeight.toPx() }
        val reflectionHeightPx = with(density) { reflectionHeight.toPx() }
        val spacingPx = with(density) { spacing.toPx() }

        window.value.forEach { i ->
            val entry = entries[i]
            val isFocused = i == focus.value
            Box(
                modifier = Modifier
                    .offset {
                        val delta = i - center.value
                        IntOffset(
                            x = (boxWidthPx / 2f - cardWidthPx / 2f + delta * spacingPx).roundToInt(),
                            y = ((boxHeightPx - cardHeightPx) / 2f).roundToInt(),
                        )
                    }
                    .zIndex(20f - abs(i - focus.value))
                    .graphicsLayer {
                        val delta = i - center.value
                        val clamped = delta.coerceIn(-5f, 5f)
                        rotationY = -clamped * 20f
                        val depth = abs(clamped) / 5f
                        val scale = 1f - depth * 0.12f
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - depth * 0.85f
                        cameraDistance = 14f * this.density
                    },
            ) {
                DeckCard(
                    entry = entry,
                    width = cardWidth,
                    height = cardHeight,
                    reflectionHeight = reflectionHeight,
                    reflectionAlpha = if (isFocused) 0.30f else 0.12f,
                    focused = isFocused,
                )
            }
        }
    }
}

@Composable
private fun DeckCard(
    entry: GameEntry,
    width: Dp,
    height: Dp,
    reflectionHeight: Dp,
    reflectionAlpha: Float,
    focused: Boolean,
) {
    Column {
        CardFace(
            entry = entry,
            width = width,
            height = height,
            focused = focused,
            modifier = Modifier.width(width).height(height),
        )
        // Soft floor reflection: the bottom of the card, mirrored, fading into the stage.
        Box(
            modifier = Modifier
                .width(width)
                .height(reflectionHeight)
                .clipToBounds()
                .graphicsLayer { alpha = reflectionAlpha },
        ) {
            Box(
                modifier = Modifier
                    .width(width)
                    .height(height)
                    .graphicsLayer { scaleY = -1f },
            ) {
                CardFace(
                    entry = entry,
                    width = width,
                    height = height,
                    focused = false,
                    modifier = Modifier.width(width).height(height),
                )
            }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to NxeColors.black.copy(alpha = 0.92f),
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun CardFace(
    entry: GameEntry,
    width: Dp,
    height: Dp,
    focused: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(NxeColors.glass),
    ) {
        AsyncImage(
            model = entry.coverUrl,
            contentDescription = entry.port.game,
            contentScale = ContentScale.Crop,
            placeholder = ColorPainter(NxeColors.glass),
            error = ColorPainter(NxeColors.glass),
            modifier = Modifier.fillMaxSize(),
        )
        // Title over a scrim so a cover alone is still identifiable.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                )
                .padding(horizontal = 8.dp, vertical = 6.dp),
        ) {
            Text(
                text = entry.port.game,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 2,
            )
        }
        if (focused) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .border(1.5.dp, NxeColors.emerald, shape),
            )
        }
    }
}
