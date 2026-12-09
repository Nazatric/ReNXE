package io.github.kalasyan.recompa.ui.nxe.details

import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallError
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import kotlin.math.roundToInt

/** One line of text for an install phase, used by the in-button progress and queue rows. */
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

internal enum class PrimaryTarget { INSTALL, PLAY, ALLOW, PAUSE, RESUME, FINISH, RETRY, BUSY }

internal data class PrimaryAction(val label: String, val target: PrimaryTarget)

/**
 * The single primary action for a game's install state and live phase — Play, Download,
 * Update, with the download's own progress shown inside the button while it runs.
 */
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

/** A failed attempt that Android only clears with an uninstall first. */
internal fun InstallError.needsUninstall(): Boolean = when (this) {
    InstallError.Downgrade, is InstallError.Conflict, is InstallError.Check -> true
    else -> false
}

internal fun errorLabel(error: InstallError, fallback: (InstallError.Other) -> String): String =
    when (error) {
        InstallError.Network -> "Network error"
        InstallError.GitHub -> "Download failed"
        InstallError.InvalidApk -> "Invalid APK"
        is InstallError.Check -> "Wrong signing key"
        is InstallError.Blocked -> "Blocked by the catalog"
        is InstallError.Aborted -> "Cancelled"
        is InstallError.Conflict -> "Another build is installed"
        is InstallError.Incompatible -> "Not compatible with this device"
        InstallError.Downgrade -> "Newer version installed"
        InstallError.Storage -> "Storage error"
        is InstallError.NoSpace -> "Not enough space"
        is InstallError.Other -> fallback(error)
    }
