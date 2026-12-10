package io.github.kalasyan.recompa.ui.nxe.deck

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.channels.GestureArbiter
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
 * Stable composition key for one deck tile: port/id/label identity, never the slot
 * index. `TileDeck` wraps every composed tile in `key(deckKey(item))` so sliding the
 * window moves remembered state (notably the cover's load state) WITH its item —
 * every cover restarting to the green fallback on each swipe is structurally
 * impossible.
 */
internal fun deckKey(item: DeckItem): String = when (item) {
    is DeckItem.Game -> "game:${item.entry.port.id}"
    is DeckItem.Folder -> "folder:${item.id}"
    is DeckItem.Update -> "update:${item.update.entry.port.id}"
    is DeckItem.Download -> "download:${item.portId}"
    is DeckItem.Setting -> "setting:${item.id}"
    is DeckItem.Empty -> "empty:${item.label}"
}

/** Restores a persisted focus for the current deck: clamped, never stale, never negative. */
internal fun clampDeckFocus(saved: Int, count: Int): Int =
    if (count <= 0) 0 else saved.coerceIn(0, count - 1)

/**
 * The horizontal NXE tile deck: `NXEBladeLayoutGroup`'s exact math (scale `0.79^step`,
 * compound overlap `1 - 0.88^step` with the first step forced to `0.01`, downward drop
 * `145 × (1 - scale)`) with DOTween's glide replaced by an `Animatable` focus position —
 * dragging moves it continuously, a fling decays and springs card to card, a tap on a
 * side tile glides it to the front, a tap on the front tile opens it.
 *
 * Tiles are placed by real `offset`/`width`/`height` bounds at `offset = index − focus`:
 * ahead tiles step right shrinking behind the hero (`zIndex = −offset`), the outgoing
 * tile slides off-screen left fading out *below* every tile to its right
 * ([NxeLayout.tileZ]) — so touch bounds always equal the rendered pixels 1:1.
 * One gesture arbiter claims a drag only after touchSlop on the dominant horizontal
 * axis and dispatches a tap only when it actually lands on a tile (never consumed on a
 * miss), so channels/orb taps and the parent's vertical channel swipe keep working.
 * Only the window around the focus ever composes.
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
    initialFocus: Int = 0,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val focus = remember(deckId) { Animatable(clampDeckFocus(initialFocus, items.size).toFloat()) }
    var widthPx by remember { mutableFloatStateOf(0f) }

    val lastIndex = items.lastIndex
    // Face width the deck steps by: portrait cover cards run at their own card
    // width (235.7) so tile1→tile2 has no giant gap; decks containing a
    // folder/system face keep the wide NXE slot (464.3).
    val stepW = remember(items) {
        val hasWideFace = items.any {
            it is DeckItem.Folder || it is DeckItem.Setting || it is DeckItem.Empty
        }
        if (hasWideFace) NxeLayout.TILE_W else NxeLayout.TILE_H * (2f / 3f)
    }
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
                if (gesturesEnabled) base.pointerInput(items.size, deckId, k, stepW) {
                    // Single gesture arbiter: children (controls/orb/channels are
                    // composed above this Box) dispatch first, so anything they
                    // consume is skipped here. A tap dispatches only when it lands
                    // on a tile face; a drag is claimed only after touchSlop on the
                    // dominant horizontal axis (vertical stays unconsumed for the
                    // parent's channel swipe; a drag the edge strip already consumed
                    // is ignored).
                    val kPx = with(density) { k.dp.toPx() }
                    val unit = NxeLayout.TILE_W * kPx * 0.9f
                    val slop = viewConfiguration.touchSlop
                    var down = Offset.Zero
                    var prev = Offset.Zero
                    var tracking = false
                    var dragging = false
                    var abandoned = false
                    // One live drag-to job at a time: a queued snapTo would outlive the
                    // pointer-up and cancel the release fling (Animatable's MutatorMutex),
                    // freezing the deck. We cancel it explicitly before any release move.
                    var dragJob: kotlinx.coroutines.Job? = null
                    var velocityPx = 0f
                    var lastNanos = 0L
                    awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.isEmpty()) {
                            tracking = false
                            dragging = false
                            abandoned = false
                            continue
                        }
                        val change = event.changes[0]
                        when {
                            change.changedToDown() && !change.isConsumed -> {
                                down = change.position
                                prev = change.position
                                tracking = true
                                dragging = false
                                abandoned = false
                                velocityPx = 0f
                                lastNanos = 0L
                            }

                            tracking && change.pressed -> {
                                val dx = change.position.x - down.x
                                val dy = change.position.y - down.y
                                if (!dragging && !abandoned) {
                                    when {
                                        GestureArbiter.deckClaims(dx, dy, slop) -> {
                                            dragging = true
                                            lastNanos = 0L
                                        }
                                        GestureArbiter.deckAbandons(dx, dy, slop) -> abandoned = true
                                    }
                                }
                                if (dragging) {
                                    if (change.isConsumed) {
                                        // The edge strip (or a control) claimed this drag.
                                        abandoned = true
                                        dragging = false
                                    } else {
                                        val dragAmount = change.position.x - prev.x
                                        val now = System.nanoTime()
                                        if (lastNanos != 0L) {
                                            val seconds = (now - lastNanos) / 1_000_000_000f
                                            if (seconds in 0.0001f..0.1f) {
                                                velocityPx = velocityPx * 0.55f + (dragAmount / seconds) * 0.45f
                                            }
                                        }
                                        lastNanos = now
                                        val target = (focus.value - dragAmount / unit)
                                            .coerceIn(0f, currentItems.lastIndex.coerceAtLeast(0).toFloat())
                                        // AwaitPointerEventScope is a restricted coroutine: it
                                        // cannot call Animatable.snapTo directly. One replaceable
                                        // job instead of an unbounded queue (see dragJob above).
                                        dragJob?.cancel()
                                        dragJob = scope.launch { focus.snapTo(target) }
                                    }
                                }
                                prev = change.position
                            }

                            !change.pressed && tracking -> {
                                val wasDragging = dragging
                                val wasAbandoned = abandoned
                                tracking = false
                                dragging = false
                                abandoned = false
                                // Kill any in-flight drag snap before the release move runs.
                                dragJob?.cancel()
                                dragJob = null
                                if (wasDragging && !wasAbandoned && !change.isConsumed) {
                                    change.consume()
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
                                            NxeSound.play(
                                                if (target > previous) "panel_right" else "panel_left",
                                            )
                                        }
                                    }
                                } else if (!wasDragging && !wasAbandoned && !change.isConsumed) {
                                    // Tap: dispatch only on a hit; never consume a miss.
                                    val dist = (change.position - down).getDistance()
                                    if (dist < slop) {
                                        val list = currentItems
                                        val hit = hitTest(
                                            list, focus.value, kPx,
                                            change.position.x, change.position.y, widthPx,
                                            stepW,
                                        )
                                        if (hit != null) {
                                            change.consume()
                                            if (hit == focus.value.roundToInt()) {
                                                currentOnOpen(list[hit])
                                            } else {
                                                glideTo(hit)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                } else {
                    base
                }
            },
    ) {
        if (items.isEmpty()) return@Box

        val kPx = with(density) { k.dp.toPx() }
        window.value.forEach { index ->
            if (index !in items.indices) return@forEach
            val offset = index - focus.value
            if (offset < -1f) return@forEach // fully exited past the hero's left edge
            val alpha = NxeLayout.tileAlpha(offset)
            if (alpha <= 0.01f) return@forEach
            val scale = NxeLayout.tileScaleAt(offset)
            val xRef = NxeLayout.tileLeft(offset, stepW)
            val yRef = NxeLayout.tileTop(offset)
            // Cull tiles whose real bounds start past the right edge.
            if ((NxeLayout.DECK_LEFT + xRef) * kPx > widthPx) return@forEach
            val z = NxeLayout.tileZ(offset)
            val isFront = abs(offset) < 0.5f
            val item = items[index]
            // Identity key: the tile's remembered state (cover load chain) travels
            // with the ITEM when the window slides, never restarts per slot index.
            key(deckKey(item)) {
                TileFace(
                    item = item,
                    k = k,
                    scale = scale,
                    x = NxeLayout.DECK_LEFT + xRef,
                    y = yRef,
                    zIndexValue = z,
                    focused = isFront,
                    alphaValue = alpha,
                )
                if (item is DeckItem.Download && currentOnControl != null) {
                    DownloadControls(
                        item = item,
                        k = k,
                        x = NxeLayout.DECK_LEFT + xRef,
                        y = yRef,
                        scale = scale,
                        zIndexValue = z + 0.5f,
                        onControl = { c -> currentOnControl?.invoke(item, c) },
                    )
                }
            }
        }
    }
}

/** Pause / resume / cancel buttons drawn over a live download tile. */
@Composable
private fun DownloadControls(
    item: DeckItem.Download,
    k: Float,
    x: Float,
    y: Float,
    scale: Float,
    zIndexValue: Float,
    onControl: (DeckControl) -> Unit,
) {
    val btn = 40f
    val phase = item.phase
    val icons = when (phase) {
        is InstallPhase.Paused -> listOf(
            R.drawable.ic_ctl_play to DeckControl.RESUME,
            R.drawable.ic_ctl_stop to DeckControl.CANCEL,
        )
        else -> listOf(
            R.drawable.ic_ctl_pause to DeckControl.PAUSE,
            R.drawable.ic_ctl_stop to DeckControl.CANCEL,
        )
    }
    val totalW = icons.size * btn + (icons.size - 1) * 10f
    Row(
        modifier = Modifier
            .offset(
                // Sit inside the tile's real (scaled) top-right corner.
                x = ((x + (
                    (NxeLayout.TILE_W - NxeLayout.TILE_H * (2f / 3f)) / 2f +
                        NxeLayout.TILE_H * (2f / 3f) - totalW - 16f
                    ) * scale) * k).dp,
                y = ((y + 14f * scale) * k).dp,
            )
            .width((totalW * scale * k).dp)
            .height((btn * scale * k).dp)
            .zIndex(zIndexValue),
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
    stepW: Float = NxeLayout.TILE_W,
): Int? {
    if (kPx <= 0f || items.isEmpty()) return null
    val widthRef = widthPx / kPx
    val maxStep = NxeLayout.visibleSteps(widthRef, stepW).coerceAtMost(16)
    val center = floor(focusPos).toInt()
    // Nearest the focus first: wherever tiles overlap (hero vs the next step), the
    // nearest tile is the visually frontmost one and must win the hit.
    val order = ((center - 2)..(center + maxStep))
        .filter { it in items.indices }
        .sortedBy { abs(it - focusPos) }
    for (index in order) {
        val offset = index - focusPos
        if (offset < -1f) continue
        val scale = NxeLayout.tileScaleAt(offset)
        // Portrait game faces are case-sized and centred in the landscape slot; the
        // hit area matches the VISIBLE face, not the full4:3 slot.
        val faceRefW = when (items[index]) {
            is DeckItem.Game, is DeckItem.Update, is DeckItem.Download ->
                NxeLayout.TILE_H * (2f / 3f)
            else -> NxeLayout.TILE_W
        }
        val w = faceRefW * scale * kPx
        val h = NxeLayout.TILE_H * scale * kPx
        val left = (NxeLayout.DECK_LEFT + NxeLayout.tileLeft(offset, stepW) +
            (NxeLayout.TILE_W - faceRefW) / 2f * scale) * kPx
        val top = NxeLayout.tileTop(offset) * kPx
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
