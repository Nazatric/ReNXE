package io.github.kalasyan.recompa.ui.nxe.blade

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.Release
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallError
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.carousel.GlassPill
import io.github.kalasyan.recompa.ui.nxe.carousel.PrimaryPill
import io.github.kalasyan.recompa.ui.nxe.carousel.installPhaseLabel

internal fun forkLabel(fork: Fork): String = fork.name ?: fork.repo

/**
 * Play / Install / Update for the picked version with live download progress, pause,
 * resume and cancel, the failure notes (downgrade and conflicts need an uninstall first,
 * which this wires straight through), and the held/blocked warnings.
 */
@Composable
internal fun BladeActionsSection(entry: GameEntry, fork: Fork, manager: InstallManager) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as io.github.kalasyan.recompa.RecompaApplication }
    val prefs = remember(app) { app.prefs }
    val phases by manager.phases.collectAsStateWithLifecycle()
    val revision by manager.revision.collectAsStateWithLifecycle()
    val port = entry.port
    val phase = phases[port.id] ?: InstallPhase.Idle
    val status = remember(port, fork, revision) { manager.status(port, fork) }
    val installedTag = remember(port, fork, revision) { manager.installedTag(port, fork) }
    val held = remember(port, fork, revision) { manager.isHeld(port, fork) }
    val statusEntry = entry.copy(status = status)

    // The user came back from uninstalling a build Android would not update: install the
    // release the failed attempt asked for.
    LaunchedEffect(status) {
        if (status == PortStatus.NotInstalled) manager.resumeReinstall(port)
    }

    val startSafely: (android.content.Intent) -> Unit = { intent ->
        try {
            context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: android.content.ActivityNotFoundException) {
            // Nothing on this device can handle it: the action does nothing.
        }
    }

    PrimaryPill(
        entry = statusEntry,
        phase = phase,
        onInstall = { manager.install(port, fork) },
        onPlay = {
            manager.launchIntent(port, fork)?.let { intent ->
                context.startActivity(intent)
                prefs.markPlayed(port.id)
            }
        },
        onAllow = { startSafely(manager.unknownSourcesSettingsIntent()) },
        onPause = { manager.pause(port.id) },
        onResume = { manager.resume(port.id) },
        onUninstallToReinstall = { manager.uninstallToReinstall(port)?.let(startSafely) },
    )

    // Live download / install progress under the pill.
    if (phase is InstallPhase.Downloading || phase is InstallPhase.Paused ||
        phase is InstallPhase.Verifying || phase is InstallPhase.Installing ||
        phase is InstallPhase.AwaitingUser
    ) {
        val progress = when (phase) {
            is InstallPhase.Downloading -> phase.progress
            is InstallPhase.Paused -> phase.progress
            else -> null
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = NxeColors.emerald,
                    trackColor = NxeColors.hairline,
                )
            } else if (phase !is InstallPhase.AwaitingUser) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp),
                    color = NxeColors.emerald,
                    trackColor = NxeColors.hairline,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = installPhaseLabel(phase),
                    style = MaterialTheme.typography.labelSmall,
                    color = NxeColors.emerald,
                )
                if (phase is InstallPhase.Downloading || phase is InstallPhase.Paused) {
                    GlassPill(label = "Cancel", onClick = { manager.cancelDownload(port.id) }, accent = false)
                }
            }
        }
    }

    // A failed attempt that Android only clears with an uninstall first.
    if (phase is InstallPhase.Failed && phase.error.needsUninstall()) {
        Text(
            text = errorLabel(phase.error),
            style = MaterialTheme.typography.bodySmall,
            color = NxeColors.warning,
        )
        GlassPill(
            label = "Uninstall and reinstall",
            onClick = { manager.uninstallToReinstall(port)?.let(startSafely) },
        )
    } else if (phase is InstallPhase.Failed) {
        Text(
            text = errorLabel(phase.error),
            style = MaterialTheme.typography.bodySmall,
            color = NxeColors.warning,
        )
        GlassPill(label = "Retry", onClick = { manager.install(port, fork) })
    }

    if (status.installed) {
        fork.blockedReason(installedTag)?.let { blocked ->
            Text(
                text = blocked.reason?.let {
                    stringResource(R.string.status_blocked_reason, installedTag.orEmpty(), it)
                } ?: stringResource(R.string.status_blocked, installedTag.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = NxeColors.warning,
            )
        }
        if (held) {
            Text(
                text = stringResource(R.string.status_held, installedTag.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = NxeColors.muted,
            )
        }
    }
}

private fun InstallError.needsUninstall(): Boolean = when (this) {
    InstallError.Downgrade, is InstallError.Conflict, is InstallError.Check -> true
    else -> false
}

@Composable
private fun errorLabel(error: InstallError): String = when (error) {
    InstallError.Network -> stringResource(R.string.error_network)
    InstallError.GitHub -> stringResource(R.string.error_download_github)
    InstallError.InvalidApk -> stringResource(R.string.error_invalid_apk)
    is InstallError.Check -> stringResource(R.string.error_wrong_signer)
    is InstallError.Blocked -> stringResource(R.string.error_blocked)
    is InstallError.Aborted -> stringResource(R.string.error_aborted)
    is InstallError.Conflict -> stringResource(R.string.error_conflict)
    is InstallError.Incompatible -> stringResource(R.string.error_incompatible)
    InstallError.Downgrade -> stringResource(R.string.error_downgrade)
    InstallError.Storage -> stringResource(R.string.error_storage)
    is InstallError.NoSpace -> stringResource(R.string.error_no_space)
    is InstallError.Other -> error.message ?: stringResource(R.string.error_other)
}

/**
 * The version picker: every version of the game, single select, installed and recommended
 * marked — the blade's release list follows the pick.
 */
@Composable
internal fun BladeVersionsSection(
    port: Port,
    selected: Fork,
    onSelect: (Fork) -> Unit,
    manager: InstallManager,
) {
    val revision by manager.revision.collectAsStateWithLifecycle()
    SectionTitle(stringResource(R.string.section_versions))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        port.versions.forEach { fork ->
            val installed = remember(port, fork, revision) { manager.status(port, fork).installed }
            val chosen = fork.repo == selected.repo
            val shape = RoundedCornerShape(8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(NxeColors.glass.copy(alpha = if (chosen) 0.95f else 0.6f))
                    .border(
                        width = 1.dp,
                        color = if (chosen) NxeColors.emerald else NxeColors.hairline,
                        shape = shape,
                    )
                    .clickable { onSelect(fork) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = forkLabel(fork),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (chosen) NxeColors.emerald else NxeColors.text,
                        maxLines = 1,
                    )
                    val details = listOfNotNull(
                        fork.repo.takeIf { fork.name != null },
                        fork.release?.tag,
                    ).joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            style = MaterialTheme.typography.labelSmall,
                            color = NxeColors.muted,
                            maxLines = 1,
                        )
                    }
                }
                if (fork == port.recommendedFork) {
                    BladePill(label = "Recommended", onClick = null, accent = false)
                    Spacer(Modifier.width(6.dp))
                }
                if (installed) {
                    BladePill(label = "Installed", onClick = null, accent = false)
                }
            }
        }
    }
}

/**
 * The picked version's latest release and the earlier ones the catalog keeps: install any
 * of them to go back when an update breaks something (held so Update All leaves it alone).
 */
@Composable
internal fun BladeReleasesSection(port: Port, fork: Fork, manager: InstallManager) {
    val context = LocalContext.current
    val phases by manager.phases.collectAsStateWithLifecycle()
    val revision by manager.revision.collectAsStateWithLifecycle()
    val status = remember(port, fork, revision) { manager.status(port, fork) }
    val installedTag = remember(port, fork, revision) { manager.installedTag(port, fork) }
    val phase = phases[port.id] ?: InstallPhase.Idle
    val busy = phase !is InstallPhase.Idle && phase !is InstallPhase.Failed &&
        phase != InstallPhase.NeedsPermission
    val canPick = !busy && (status is PortStatus.NotInstalled || status is PortStatus.UpToDate ||
        status is PortStatus.UpdateAvailable)
    var signatureTarget by remember(port.id) { mutableStateOf<Release?>(null) }
    var pendingRelease by remember(port.id) { mutableStateOf<Release?>(null) }

    // After the system uninstall of a differently-signed build, install the chosen release.
    LaunchedEffect(status, pendingRelease) {
        val pending = pendingRelease
        if (pending != null && status == PortStatus.NotInstalled) {
            pendingRelease = null
            manager.install(port, fork, pending)
        }
    }

    SectionTitle("Releases")
    Text(
        text = stringResource(R.string.versions_help),
        style = MaterialTheme.typography.bodySmall,
        color = NxeColors.muted,
    )
    if (phase is InstallPhase.Failed && phase.error == InstallError.Downgrade) {
        Text(
            text = stringResource(R.string.error_downgrade),
            style = MaterialTheme.typography.bodySmall,
            color = NxeColors.warning,
        )
    }
    (listOf(fork.release) + fork.history).filterNotNull().forEach { release ->
        ReleaseRow(
            release = release,
            latest = release == fork.release,
            installed = status.installed && release.tag == installedTag,
            enabled = canPick,
            onInstall = { manager.install(port, fork, release) },
        )
    }

    if (fork.formerLines.isNotEmpty()) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.versions_former_title),
            style = MaterialTheme.typography.titleSmall,
            color = NxeColors.text,
        )
        Text(
            text = stringResource(R.string.versions_former_note),
            style = MaterialTheme.typography.bodySmall,
            color = NxeColors.muted,
        )
        val installedLine = (status as? PortStatus.SignatureChanged)?.line
            ?: (status as? PortStatus.PackageChanged)?.line
        fork.formerLines.forEach { line ->
            (listOf(line.release) + line.history).filterNotNull().forEach { release ->
                val normal = status is PortStatus.NotInstalled ||
                    (installedLine != null &&
                        installedLine.signerSha256.equals(line.signerSha256, ignoreCase = true))
                ReleaseRow(
                    release = release,
                    latest = false,
                    installed = status.installed && release.tag == installedTag,
                    enabled = !busy,
                    onInstall = {
                        if (normal) manager.install(port, fork, release)
                        else signatureTarget = release
                    },
                )
            }
        }
    }

    signatureTarget?.let { target ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { signatureTarget = null },
            containerColor = NxeColors.glass,
            title = { Text("Different signing key", color = NxeColors.text) },
            text = {
                Text(
                    text = stringResource(R.string.versions_former_note),
                    color = NxeColors.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                GlassPill(label = "Uninstall and install", onClick = {
                    signatureTarget = null
                    pendingRelease = target
                    manager.uninstallToReinstall(port)?.let { intent ->
                        try {
                            context.startActivity(
                                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (e: android.content.ActivityNotFoundException) {
                            pendingRelease = null
                        }
                    }
                })
            },
            dismissButton = {
                GlassPill(label = "Cancel", onClick = { signatureTarget = null }, accent = false)
            },
        )
    }
}

@Composable
private fun ReleaseRow(
    release: Release,
    latest: Boolean,
    installed: Boolean,
    enabled: Boolean,
    onInstall: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = release.name.ifBlank { release.tag },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NxeColors.text,
                    maxLines = 1,
                )
                if (latest) {
                    BladePill(label = stringResource(R.string.version_latest), onClick = null)
                }
            }
            release.publishedAt?.take(10)?.let { date ->
                Text(
                    text = date,
                    style = MaterialTheme.typography.labelSmall,
                    color = NxeColors.muted,
                )
            }
        }
        if (installed) {
            BladePill(label = "Installed", onClick = null, accent = false)
        } else {
            BladePill(
                label = stringResource(R.string.version_install),
                onClick = if (enabled) onInstall else null,
            )
        }
    }
}
