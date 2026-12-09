package io.github.kalasyan.recompa.ui.nxe.carousel

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import kotlin.math.roundToInt

/** One line of text for an install phase, used by the pills and the queue rows. */
fun installPhaseLabel(phase: InstallPhase): String = when (phase) {
    is InstallPhase.Downloading -> {
        val progress = phase.progress
        if (progress != null) "Downloading ${(progress * 100).roundToInt()}%" else "Downloading…"
    }
    is InstallPhase.Paused -> {
        val progress = phase.progress
        if (progress != null) "Paused · ${(progress * 100).roundToInt()}%" else "Paused"
    }
    InstallPhase.Verifying -> "Verifying…"
    InstallPhase.Installing -> "Installing…"
    InstallPhase.AwaitingUser -> "Confirm on screen"
    InstallPhase.NeedsPermission -> "Allow installs"
    is InstallPhase.ReadyToReplace -> "Finish update"
    is InstallPhase.Failed -> "Retry"
    InstallPhase.Idle -> ""
}

/**
 * The clean glass touch pills beneath the focused hero card: the primary action follows the
 * game's install state and live download phase, plus Favorite. Controller glyphs never show
 * here — prompts appear only once a physical gamepad sends input (Milestone 4).
 */
@Composable
fun HeroActionPills(
    entry: GameEntry?,
    phase: InstallPhase?,
    favorite: Boolean,
    onInstall: () -> Unit,
    onPlay: () -> Unit,
    onAllow: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onUninstallToReinstall: () -> Unit,
    onFavorite: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entry != null) {
            PrimaryPill(
                entry = entry,
                phase = phase,
                onInstall = onInstall,
                onPlay = onPlay,
                onAllow = onAllow,
                onPause = onPause,
                onResume = onResume,
                onUninstallToReinstall = onUninstallToReinstall,
            )
            GlassPill(
                label = if (favorite) "Favorited" else "Favorite",
                onClick = onFavorite,
                leading = {
                    Icon(
                        imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                        tint = if (favorite) NxeColors.emerald else NxeColors.muted,
                        modifier = Modifier.padding(end = 6.dp),
                    )
                },
            )
        }
    }
}

/**
 * The single primary action pill for a game's install state and live phase — shared by the
 * dashboard's action row and the Game Blade.
 */
@Composable
internal fun PrimaryPill(
    entry: GameEntry,
    phase: InstallPhase?,
    onInstall: () -> Unit,
    onPlay: () -> Unit,
    onAllow: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onUninstallToReinstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primary = primaryAction(entry, phase) ?: return
    val onClick: (() -> Unit)? = when (primary.target) {
        PrimaryTarget.INSTALL -> onInstall
        PrimaryTarget.PLAY -> onPlay
        PrimaryTarget.ALLOW -> onAllow
        PrimaryTarget.PAUSE -> onPause
        PrimaryTarget.RESUME -> onResume
        PrimaryTarget.FINISH -> onUninstallToReinstall
        PrimaryTarget.RETRY -> onInstall
        PrimaryTarget.BUSY -> null
    }
    GlassPill(label = primary.label, onClick = onClick, modifier = modifier)
}

internal enum class PrimaryTarget { INSTALL, PLAY, ALLOW, PAUSE, RESUME, FINISH, RETRY, BUSY }

internal data class PrimaryAction(val label: String, val target: PrimaryTarget)

internal fun primaryAction(entry: GameEntry, phase: InstallPhase?): PrimaryAction? {
    val status = entry.status
    val installed = status.installed
    val hasRelease = entry.port.versions.isNotEmpty()
    return when (phase) {
        is InstallPhase.Downloading -> PrimaryAction(installPhaseLabel(phase), PrimaryTarget.PAUSE)
        is InstallPhase.Paused -> PrimaryAction("Resume", PrimaryTarget.RESUME)
        InstallPhase.Verifying -> PrimaryAction("Verifying…", PrimaryTarget.BUSY)
        InstallPhase.Installing -> PrimaryAction("Installing…", PrimaryTarget.BUSY)
        InstallPhase.AwaitingUser -> PrimaryAction("Confirm on screen", PrimaryTarget.BUSY)
        InstallPhase.NeedsPermission -> PrimaryAction("Allow installs", PrimaryTarget.ALLOW)
        is InstallPhase.ReadyToReplace -> PrimaryAction("Finish update", PrimaryTarget.FINISH)
        is InstallPhase.Failed -> PrimaryAction("Retry", PrimaryTarget.RETRY)
        InstallPhase.Idle, null -> when {
            status is PortStatus.UpdateAvailable -> PrimaryAction("Update", PrimaryTarget.INSTALL)
            installed -> PrimaryAction("Play", PrimaryTarget.PLAY)
            hasRelease -> PrimaryAction("Install", PrimaryTarget.INSTALL)
            else -> null
        }
    }
}

/**
 * A glass pill. [onClick] null renders the pill dimmed and inert — a status, not a button.
 */
@Composable
fun GlassPill(
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    accent: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(NxeColors.glass.copy(alpha = 0.88f))
            .border(
                width = 1.dp,
                color = if (accent && onClick != null) NxeColors.emerald.copy(alpha = 0.65f) else NxeColors.hairline,
                shape = shape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        io.github.kalasyan.recompa.ui.nxe.audio.NxeSound.play("ui_select")
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .alpha(if (onClick != null) 1f else 0.6f)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading?.invoke()
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (accent && onClick != null) NxeColors.emerald else NxeColors.text,
        )
    }
}
