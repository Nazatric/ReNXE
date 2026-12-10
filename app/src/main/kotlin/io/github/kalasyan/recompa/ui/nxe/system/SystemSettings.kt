package io.github.kalasyan.recompa.ui.nxe.system

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.BuildConfig
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.data.StorageChoice
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import io.github.kalasyan.recompa.ui.nxe.nxeCutoutPadding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * The System channel's actions — the single source of truth shared by the deck
 * tiles, the Guide's Settings blade, the focused dialogs and the unit tests.
 * There is deliberately **no** Home Launcher action: ReNXE is a standalone game
 * launcher, never a home screen.
 */
internal sealed interface SystemAction {
    data object Audio : SystemAction
    data object Storage : SystemAction
    data object Display : SystemAction
    data object Refresh : SystemAction
    data object Wallpaper : SystemAction
    data object About : SystemAction

    companion object {
        fun resolve(id: String): SystemAction? = when (id) {
            "audio" -> Audio
            "storage" -> Storage
            "display" -> Display
            "refresh" -> Refresh
            "wallpaper" -> Wallpaper
            "about" -> About
            else -> null
        }
    }
}

/**
 * Runs one System action behind an exception boundary. Whatever the handler
 * throws — a prefs write, a PackageManager query, the toast or the sound cue —
 * surfaces as [onFailure] instead of escaping into the pointer-input callback
 * and killing the process. Cancellation still propagates to its coroutine.
 */
internal fun guardSystemAction(name: String, onFailure: (String) -> Unit, action: () -> Unit) {
    try {
        action()
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        onFailure(name)
    }
}

/** Every storage choice, in cycle order, for the picker rows. */
internal fun storageOptions(): List<StorageChoice> = StorageChoice.entries.toList()

internal fun storageLabel(choice: StorageChoice): String = when (choice) {
    StorageChoice.INTERNAL -> "Internal"
    else -> choice.name.lowercase().replaceFirstChar { it.uppercase() }
}

/**
 * The focused NXE dialog chrome: scrim + a centered glass panel with the title,
 * content and the A/B legends. Replaces the old full-screen System Settings list
 * overlay — dialogs only open when user input is actually needed.
 */
@Composable
private fun SystemDialogFrame(
    title: String,
    k: Float,
    onClose: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        NxeSound.play("select")
        progress.animateTo(1f, tween(220, easing = EaseOutCubic))
    }
    val close: () -> Unit = {
        NxeSound.play("back")
        scope.launch {
            progress.animateTo(0f, tween(160, easing = EaseIn))
            onClose()
        }
    }
    val currentClose by rememberUpdatedState(close)
    BackHandler(onBack = close)
    val palette = NxeColors.palette

    Box(Modifier.fillMaxSize().zIndex(85f)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value * 0.72f)
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures(onTap = { currentClose() }) },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .nxeCutoutPadding()
                .alpha(progress.value)
                .padding(start = (110f * k).dp, top = (64f * k).dp, end = (110f * k).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (44f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = (20f * k).dp),
            )
            // The focused panel itself.
            Box(
                Modifier
                    .fillMaxWidth(0.62f)
                    .clip(RoundedCornerShape((8f * k).dp))
                    // Solid frosted panel — background tiles can never bleed through.
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF161E26), Color(0xFF0F151B))),
                    )
                    .border(
                        (1.2f * k).dp,
                        Color.White.copy(alpha = 0.22f),
                        RoundedCornerShape((8f * k).dp),
                    ),
            ) {
                // Real NXE glass trim from benderthemes (slot-glass) over the solid fill.
                Image(
                    painter = painterResource(R.drawable.nxe_slot_glass),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.matchParentSize().alpha(0.20f),
                )
                Box(Modifier.padding((26f * k).dp)) {
                    content(Modifier)
                }
            }
            Spacer(Modifier.height((18f * k).dp))
            GamepadHintRow(
                hints = listOf(PadHint("A", "Select"), PadHint("B", "Back")),
                modifier = Modifier.align(Alignment.Start),
            )
        }
    }
}

/** Download Storage picker — the one dialog that needs a choice. */
@Composable
fun NxeStorageDialog(
    k: Float,
    current: StorageChoice,
    onSelect: (StorageChoice) -> Unit,
    onClose: () -> Unit,
) {
    val palette = NxeColors.palette
    var selected by remember { mutableStateOf(current) }
    SystemDialogFrame(title = "Download Storage", k = k, onClose = onClose) { inner ->
        Column(inner.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((8f * k).dp)) {
            Text(
                text = "Where port downloads are written before installation. " +
                    "Individual games can override this on their details page.",
                color = palette.textDim,
                fontFamily = NxeFont,
                fontSize = (19f * k).sp,
                lineHeight = (26f * k).sp,
                modifier = Modifier.padding(bottom = (10f * k).dp),
            )
            storageOptions().forEach { choice ->
                val active = choice == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height((52f * k).dp)
                        .clip(RoundedCornerShape((26f * k).dp))
                        .background(
                            if (active) {
                                Brush.verticalGradient(
                                    listOf(palette.selectGreen, palette.selectGreenDeep),
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .clickable {
                            selected = choice
                            NxeSound.play("select")
                            onSelect(choice)
                        }
                        .padding(horizontal = (22f * k).dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = storageLabel(choice),
                        color = if (active) Color.White else palette.text,
                        fontFamily = NxeFont,
                        fontSize = (23f * k).sp,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    if (choice == current) {
                        Text(
                            text = "Current",
                            color = if (active) Color.White.copy(alpha = 0.9f) else palette.textDim,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = (17f * k).sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** About / Credits — version, provenance and the no-telemetry note. */
@Composable
fun NxeAboutDialog(k: Float, onClose: () -> Unit) {
    val palette = NxeColors.palette
    SystemDialogFrame(title = "About / Credits", k = k, onClose = onClose) { inner ->
        Column(inner.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy((9f * k).dp)) {
            Text(
                text = "ReNXE ${BuildConfig.VERSION_NAME}",
                color = palette.emerald,
                fontFamily = NxeFont,
                fontSize = (25f * k).sp,
                maxLines = 1,
            )
            Text(
                text = "A faithful NXE dashboard for the live Recompa catalog — " +
                    "no telemetry, no ads.",
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (19f * k).sp,
                lineHeight = (26f * k).sp,
            )
            Text(
                text = "UI, geometry and sounds",
                color = palette.textDim,
                fontFamily = FontFamily.SansSerif,
                fontSize = (17f * k).sp,
                modifier = Modifier.padding(top = (6f * k).dp),
            )
            credits().forEach { line ->
                Text(
                    text = line,
                    color = palette.text,
                    fontFamily = NxeFont,
                    fontSize = (19f * k).sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "Backend: kalasyan/recompa (catalog, ports, installs).",
                color = palette.textDim,
                fontFamily = FontFamily.SansSerif,
                fontSize = (17f * k).sp,
                lineHeight = (24f * k).sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(top = (6f * k).dp),
            )
        }
    }
}

/** The credit list, shared with the README. */
internal fun credits(): List<String> = listOf(
    "riquenunes/pegasus-theme-npe — NXE background, panels, details",
    "ZivvoZ/dashx360 (zivvoz / DashX360) — Guide chrome, sounds, icons",
)
