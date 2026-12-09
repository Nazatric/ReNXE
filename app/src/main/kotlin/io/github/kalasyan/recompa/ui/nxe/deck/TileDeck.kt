package io.github.kalasyan.recompa.ui.nxe.deck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** What one tile in the deck stands for. */
sealed interface DeckItem {
    /** A game: cover art, opens the Game Details blade. */
    data class Game(val entry: io.github.kalasyan.recompa.ui.nxe.GameEntry) : DeckItem

    /** A folder tile (Game Store platform/genre groups, System entries). */
    data class Folder(
        val id: String,
        val label: String,
        val sub: String?,
        val iconRes: Int?,
        val accent: Boolean = false,
    ) : DeckItem

    /** A pending update with its installed → new version line. */
    data class Update(val update: io.github.kalasyan.recompa.ui.nxe.UpdateEntry) : DeckItem

    /** A live download with progress and pause/resume/cancel controls. */
    data class Download(
        val entry: io.github.kalasyan.recompa.ui.nxe.GameEntry,
        val portId: String,
        val phase: InstallPhase,
    ) : DeckItem

    /** A single action tile (settings entries). */
    data class Setting(
        val id: String,
        val label: String,
        val sub: String?,
        val iconRes: Int,
    ) : DeckItem

    /** Empty-channel placeholder. */
    data class Empty(val label: String, val sub: String?) : DeckItem
}

val DeckItem.title: String
    get() = when (this) {
        is DeckItem.Game -> entry.port.game
        is DeckItem.Folder -> label
        is DeckItem.Update -> update.entry.port.game
        is DeckItem.Download -> entry.port.game
        is DeckItem.Setting -> label
        is DeckItem.Empty -> label
    }

val DeckItem.topLine: String?
    get() = when (this) {
        is DeckItem.Update -> listOfNotNull(update.installedTag, update.newTag)
            .let { if (it.size == 2) "${it[0]} → ${it[1]}" else it.lastOrNull() }
        else -> null
    }

val DeckItem.progress: Float?
    get() = when (this) {
        is DeckItem.Download -> when (val p = phase) {
            is InstallPhase.Downloading -> p.progress
            is InstallPhase.Paused -> p.progress
            else -> null
        }
        else -> null
    }

enum class DeckControl { PAUSE, RESUME, CANCEL }

/**
 * The horizontal NXE tile deck: `NXEBladeLayoutGroup`'s exact math (scale `0.79^step`,
 * compound overlap `1 - 0.88^step` with the first step forced to `0.01`, downward drop
 * `145 × (1 - scale)`) with DOTween's glide replaced by an `Animatable` focus position —
 * dragging moves it continuously, a fling decays and springs card to card, a tap on a
 * side tile glides it to the front, a tap on the front tile opens it. Cards are laid out
 * inside `offset`/`graphicsLayer`, so dragging animates at draw time; only the window
 * around the focus ever composes.
 */
@Composable
fun TileDeck(
    items: List<DeckItem>,
    k: Float,
    deckId: String,
    onOpen: (DeckItem) -> Unit,
    onFocusChange: (Int) -> Unit = {},
    onControl: ((DeckItem.Download, DeckControl) -> Unit)? = null,
    controller: TileDeckController? = null,
    gesturesEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focus = remember(deckId) { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }

    val lastIndex = items.lastIndex
    val focusIndex = remember {
        derivedStateOf { focus.value.roundToInt().coerceIn(0, items.lastIndex.coerceAtLeast(0)) }
    }
    val window = remember(deckId) {
        derivedStateOf {
            val start = (floor(focus.value).toInt() - 2).coerceAtLeast(0)
            val end = floor(focus.value).toInt() + 16
            start..end
        }
    }

    LaunchedEffect(items.size) {
        if (focus.value > items.lastIndex) focus.snapTo(items.lastIndex.coerceAtLeast(0).toFloat())
    }
    val currentOnFocus by rememberUpdatedState(onFocusChange)
    LaunchedEffect(focus.value) {
        currentOnFocus(focus.value.roundToInt().coerceIn(0, items.lastIndex.coerceAtLeast(0)))
    }

    val currentOnOpen by rememberUpdatedState(onOpen)
    val currentOnControl by rememberUpdatedState(onControl)
    val currentItems by rememberUpdatedState(items)

    /** Glide the deck so tile [target] becomes the front tile. */
    fun glideTo(target: Int, withSound: Boolean = true) {
        if (items.isEmpty()) return
        val t = target.coerceIn(0, items.lastIndex)
        val previous = focus.value.roundToInt()
        if (withSound && t != previous) {
            NxeSound.play(if (t > previous) "panel_right" else "panel_left")
        }
        scope.launch {
            focus.animateTo(
                targetValue = t.toFloat(),
                animationSpec = spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }

    DisposableEffect(controller, items.size, deckId) {
        controller?.nudge = { delta -> glideTo(focusIndex.value + delta) }
        onDispose { controller?.nudge = null }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { widthPx = it.width.toFloat() }
            .let { base ->
                if (gesturesEnabled) base.pointerInput(items.size, deckId) {
                detectTapGestures { position ->
                    val list = currentItems
                    if (list.isEmpty()) return@detectTapGestures
                    val kPx = with(density) { k.dp.toPx() }
                    val hit = hitTest(list, focus.value, kPx, position.x, position.y, widthPx)
                    if (hit != null) {
                        if (hit == focus.value.roundToInt()) {
                            currentOnOpen(list[hit])
                        } else {
                            glideTo(hit)
                        }
                    }
                }
            }
              .pointerInput(items.size, deckId) {
                var velocityPx = 0f
                var lastNanos = 0L
                detectHorizontalDragGestures(
                    onDragStart = { velocityPx = 0f; lastNanos = 0L },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val now = System.nanoTime()
                        if (lastNanos != 0L) {
                            val seconds = (now - lastNanos) / 1_000_000_000f
                            if (seconds in 0.0001f..0.1f) {
                                velocityPx = velocityPx * 0.55f + (dragAmount.x / seconds) * 0.45f
                            }
                        }
                        lastNanos = now
                        val kPx = with(density) { k.dp.toPx() }
                        val unit = NxeLayout.TILE_W * kPx * 0.9f
                        val target = (focus.value - dragAmount.x / unit)
                            .coerceIn(0f, currentItems.lastIndex.coerceAtLeast(0).toFloat())
                        scope.launch { focus.snapTo(target) }
                    },
                    onDragEnd = {
                        val kPx = with(density) { k.dp.toPx() }
                        val unit = NxeLayout.TILE_W * kPx * 0.9f
                        val velocityIndex = (-velocityPx / unit).coerceIn(-20f, 20f)
                        velocityPx = 0f
                        lastNanos = 0L
                        val previous = focus.value.roundToInt()
                        scope.launch {
                            focus.animateDecay(velocityIndex, exponentialDecay(0.9f))
                            val settled = focus.value
                                .coerceIn(0f, currentItems.lastIndex.coerceAtLeast(0).toFloat())
                            if (settled != focus.value) focus.snapTo(settled)
                            val target = settled.roundToInt()
                            focus.animateTo(
                                targetValue = target.toFloat(),
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            if (target != previous) {
                                NxeSound.play(if (target > previous) "panel_right" else "panel_left")
                            }
                        }
                    },
                    onDragCancel = { velocityPx = 0f },
                )
                } else {
                    base
                }
            },
    ) {
        if (items.isEmpty()) return@Box

        window.value.forEach { index ->
            if (index !in items.indices) return@forEach
            val base = index.coerceIn(0, items.lastIndex.coerceAtLeast(0))
            val neighbor = (base + 1).coerceAtMost(items.lastIndex.coerceAtLeast(0))
            val t = (focus.value - base).coerceIn(0f, 1f)
            val xRef = lerp(NxeLayout.tileX(base), NxeLayout.tileX(neighbor), t)
            val scale = lerp(NxeLayout.tileScale(base), NxeLayout.tileScale(neighbor), t)
            val dropRef = lerp(NxeLayout.tileDrop(base), NxeLayout.tileDrop(neighbor), t)
            val yRef = NxeLayout.TILE_CENTER - NxeLayout.TILE_H / 2f + dropRef
            val isFront = abs(focus.value - base) < 0.5f
            TileFace(
                item = items[index],
                k = k,
                scale = scale,
                x = NxeLayout.DECK_LEFT + xRef,
                y = yRef,
                zIndexValue = 100f - index,
                focused = isFront,
            )
            val item = items[index]
            if (item is DeckItem.Download && currentOnControl != null) {
                DownloadControls(
                    item = item,
                    k = k,
                    x = NxeLayout.DECK_LEFT + xRef,
                    y = yRef,
                    scale = scale,
                    onControl = { c -> currentOnControl?.invoke(item, c) },
                )
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/** Pause / resume / cancel buttons drawn over a live download tile. */
@Composable
private fun DownloadControls(
    item: DeckItem.Download,
    k: Float,
    x: Float,
    y: Float,
    scale: Float,
    onControl: (DeckControl) -> Unit,
) {
    val btn = 40f
    val phase = item.phase
    val icons = when (phase) {
        is InstallPhase.Paused -> listOf(
            R.drawable.nxe_ctl_play to DeckControl.RESUME,
            R.drawable.nxe_ctl_stop to DeckControl.CANCEL,
        )
        else -> listOf(
            R.drawable.nxe_ctl_pause to DeckControl.PAUSE,
            R.drawable.nxe_ctl_stop to DeckControl.CANCEL,
        )
    }
    val totalW = icons.size * btn + (icons.size - 1) * 10f
    Row(
        modifier = Modifier
            .offset(
                x = ((x + NxeLayout.TILE_W - totalW - 16f) * k).dp,
                y = ((y + 14f) * k).dp,
            )
            .width((totalW * scale * k).dp)
            .height((btn * scale * k).dp)
            .zIndex(140f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icons.forEach { (res, control) ->
            Box(
                modifier = Modifier
                    .width((btn * scale * k).dp)
                    .height((btn * scale * k).dp)
                    .clickable { onControl(control) },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(res),
                    contentDescription = control.name,
                    modifier = Modifier
                        .width((28f * scale * k).dp)
                        .height((28f * scale * k).dp),
                )
            }
            Box(Modifier.width((10f * scale * k).dp))
        }
    }
}

private fun hitTest(
    items: List<DeckItem>,
    focusPos: Float,
    kPx: Float,
    px: Float,
    py: Float,
    widthPx: Float,
): Int? {
    if (kPx <= 0f || items.isEmpty()) return null
    val base = focusPos.toInt().coerceIn(0, items.lastIndex.coerceAtLeast(0))
    val widthRef = widthPx / kPx
    val maxStep = NxeLayout.visibleSteps(widthRef).coerceAtMost(16)
    for (step in -3..maxStep) {
        val index = base + step
        if (index !in items.indices) continue
        val b = index
        val n = (b + 1).coerceAtMost(items.lastIndex)
        val tt = (focusPos - b).coerceIn(0f, 1f)
        val xRef = lerp(NxeLayout.tileX(b), NxeLayout.tileX(n), tt)
        val scale = lerp(NxeLayout.tileScale(b), NxeLayout.tileScale(n), tt)
        val dropRef = lerp(NxeLayout.tileDrop(b), NxeLayout.tileDrop(n), tt)
        val w = NxeLayout.TILE_W * scale * kPx
        val h = NxeLayout.TILE_H * scale * kPx
        val left = (NxeLayout.DECK_LEFT + xRef) * kPx
        val top = (NxeLayout.TILE_CENTER - NxeLayout.TILE_H / 2f + dropRef) * kPx
        if (px in left..(left + w) && py in top..(top + h)) return index
    }
    return null
}

/** External handle: the gamepad's DPAD left/right nudges the front tile. */
class TileDeckController {
    /** Registered by [TileDeck]; deltas are tile counts (-1, +1, …). */
    var nudge: ((Int) -> Unit)? = null

    fun nudgeBy(delta: Int) {
        nudge?.invoke(delta)
    }
}
