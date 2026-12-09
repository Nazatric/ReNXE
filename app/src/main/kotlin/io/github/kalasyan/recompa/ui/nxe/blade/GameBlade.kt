package io.github.kalasyan.recompa.ui.nxe.blade

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.painter.ColorPainter
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.carousel.GlassPill
import io.github.kalasyan.recompa.ui.nxe.carousel.installPhaseLabel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The Game Blade: an NXE-style panel that slides in from the right edge when the focused
 * hero card is tapped. It carries the live install actions with download progress, the
 * version picker with full release history (rollback to any earlier release), and the
 * SAF game-files wizard — the reliability paths official Recompa keeps, in blade form.
 *
 * Dismissed with the close button, the scrim, the system back gesture, or a rightward
 * drag on the header.
 */
@Composable
fun GameBlade(
    entry: GameEntry,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
    panelFraction: Float,
) {
    val context = LocalContext.current
    val manager = remember(context) {
        (context.applicationContext as RecompaApplication).installManager
    }
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        NxeSound.play("ui_blade_open")
        progress.animateTo(1f, tween(durationMillis = 280, easing = EaseOutCubic))
    }
    val close: () -> Unit = {
        NxeSound.play("ui_blade_close")
        scope.launch {
            progress.animateTo(0f, tween(durationMillis = 200, easing = EaseIn))
            onClose()
        }
    }
    val currentClose by rememberUpdatedState(close)
    BackHandler(onBack = close)

    // Coming back from the system UI (or the uninstall a failure asks for): refresh the
    // package state and continue any install the user already confirmed.
    LifecycleResumeEffect(manager) {
        manager.refresh()
        manager.resumeReinstall(entry.port)
        onPauseOrDispose { }
    }

    Box(Modifier.fillMaxSize()) {
        // Scrim: tap to dismiss.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value * 0.62f)
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { currentClose() })
                },
        )
        BladePanel(
            entry = entry,
            manager = manager,
            favorite = favorite,
            onFavorite = onFavorite,
            onClose = currentClose,
            panelFraction = panelFraction,
            openProgress = progress.value,
        )
    }
}

/** The sliding panel itself: header with grab-to-close, then the scrollable blade sections. */
@Composable
private fun BladePanel(
    entry: GameEntry,
    manager: InstallManager,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
    panelFraction: Float,
    openProgress: Float,
) {
    val phases by manager.phases.collectAsStateWithLifecycle()
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    var pickedRepo by remember(port.id) { mutableStateOf<String?>(null) }
    val fallbackFork = remember(port, revision) { pickFork(manager, port) }
    val selectedFork = port.versions.firstOrNull { it.repo == pickedRepo } ?: fallbackFork
    val phase = phases[port.id] ?: InstallPhase.Idle

    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .align(Alignment.CenterEnd)
            .fillMaxHeight()
            .fillMaxWidth(panelFraction)
            .alpha(openProgress)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val width = placeable.width
                layout(width, placeable.height) {
                    placeable.placeRelative(((1f - openProgress) * width).roundToInt(), 0)
                }
            }
            .background(NxeColors.black.copy(alpha = 0.94f))
            .pointerInput(Unit) {
                var accumulated = 0f
                val threshold = with(this) { 140.dp.toPx() }
                detectDragGestures(onDrag = { change, drag ->
                    change.consume()
                    accumulated = (accumulated + drag.x).coerceAtLeast(0f)
                    if (accumulated >= threshold) {
                        accumulated = 0f
                        onClose()
                    }
                })
            },
    ) {
        BladeHeader(
            entry = entry,
            manager = manager,
            favorite = favorite,
            onFavorite = onFavorite,
            onClose = onClose,
            phase = phase,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            BladeActionsSection(entry = entry, fork = selectedFork, manager = manager)
            entry.port.description?.let { description ->
                SectionTitle("About")
                Text(
                    text = description.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = NxeColors.muted,
                )
            }
            BladeVersionsSection(
                port = port,
                selected = selectedFork,
                onSelect = { pickedRepo = it.repo },
                manager = manager,
            )
            BladeReleasesSection(port = port, fork = selectedFork, manager = manager)
            BladeFilesSection(port = port, fork = selectedFork)
            Spacer(Modifier.height(28.dp))
        }
    }
    }
}

/** The installed version of a port, else the recommended one, else the only one with a release. */
private fun pickFork(manager: InstallManager, port: Port): Fork {
    val versions = port.versions
    return manager.installedFork(port)?.takeIf { it in versions }
        ?: port.recommendedFork?.takeIf { it in versions }
        ?: versions.firstOrNull()
        ?: port.forks.first()
}

@Composable
private fun BladeHeader(
    entry: GameEntry,
    manager: InstallManager,
    favorite: Boolean,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
    phase: InstallPhase,
) {
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    val status = remember(manager, revision, port) { manager.status(port) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Cover
        Box(
            modifier = Modifier
                .width(86.dp)
                .height(116.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(NxeColors.glass),
        ) {
            AsyncImage(
                model = entry.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(NxeColors.glass),
                error = ColorPainter(NxeColors.glass),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = port.game,
                style = MaterialTheme.typography.titleLarge,
                color = NxeColors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    entry.typeName,
                    entry.platformName,
                    statusLabel(status, phase),
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow(
            hints = listOf(io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint("B", "Close")),
        )
        Spacer(Modifier.width(8.dp))
        IconButton(onClick = onFavorite) {
            Icon(
                imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = null,
                tint = if (favorite) NxeColors.emerald else NxeColors.muted,
            )
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = NxeColors.muted)
        }
    }
}

private fun statusLabel(status: PortStatus, phase: InstallPhase): String =
    when (phase) {
        is InstallPhase.Downloading, is InstallPhase.Paused, InstallPhase.Verifying,
        InstallPhase.Installing, InstallPhase.AwaitingUser ->
            installPhaseLabel(phase)

        else -> when (status) {
            PortStatus.NotInstalled -> "Not installed"
            PortStatus.UpToDate -> "Up to date"
            is PortStatus.UpdateAvailable -> "Update ${status.tag} ready"
            PortStatus.UnknownSigner -> "Unknown signer"
            is PortStatus.OtherFork -> "Another version installed"
            is PortStatus.SignatureChanged -> "Signing changed"
            is PortStatus.PackageChanged -> "Package changed"
        }
    }

/** A small uppercase section header, NXE blade style. */
@Composable
internal fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = NxeColors.emerald,
    )
}

/** A dimmable glass pill used across the blade sections. */
@Composable
internal fun BladePill(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Boolean = true,
) = GlassPill(label = label, onClick = onClick, modifier = modifier, accent = accent)
