package io.github.kalasyan.recompa.ui.nxe.details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.Release
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallError
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeButton
import io.github.kalasyan.recompa.ui.nxe.NxeChip
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.SectionTitle
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import io.github.kalasyan.recompa.ui.nxe.toast.NxeToastState
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * The Game Details screen — a glossy NXE panel that unfolds in place of the deck
 * (title scale-Y unfold + fade, exactly like the reference `NXEModal.Show()`), carrying:
 * the cover with gloss and floor reflection, Play / Download / Update with the download's
 * progress inside the button, the achievement-style toast hooks, the SAF game-files
 * wizard, Versions & Rollback, and Pin to Favorites.
 */
@Composable
fun GameDetailsModal(
    entry: GameEntry,
    favorite: Boolean,
    k: Float,
    toast: NxeToastState,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val manager = remember(context) {
        (context.applicationContext as RecompaApplication).installManager
    }
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val titlePop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        NxeSound.play("select")
        titlePop.snapTo(0f)
        titlePop.animateTo(1f, tween(250, easing = EaseOutCubic))
        progress.animateTo(1f, tween(250, easing = EaseOutCubic))
    }
    val close: () -> Unit = {
        NxeSound.play("back")
        scope.launch {
            progress.animateTo(0f, tween(200, easing = EaseIn))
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

    val palette = NxeColors.palette
    Box(Modifier.fillMaxSize()) {
        // Scrim: tap to dismiss.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value * 0.62f)
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures(onTap = { currentClose() }) },
        )
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .alpha(progress.value)
                .padding(horizontal = (24f * k).dp),
            horizontalAlignment = Alignment.Start,
        ) {
            // Title with the reference's unfold (scaleY 0 → 1) + fade.
            Text(
                text = entry.port.game,
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (44f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayerUnfold(titlePop.value)
                    .padding(start = (8f * k).dp, bottom = (10f * k).dp),
            )
            DetailsPanel(
                entry = entry,
                manager = manager,
                favorite = favorite,
                k = k,
                toast = toast,
                onFavorite = onFavorite,
                onClose = currentClose,
            )
        }
    }
}

private fun Modifier.graphicsLayerUnfold(progress: Float): Modifier = this.then(
    Modifier.graphicsLayer {
        scaleY = progress
        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
    }.alpha(progress),
)

/** The navy panel (`nxe_panel_bg`) with the scrollable sections. */
@Composable
private fun DetailsPanel(
    entry: GameEntry,
    manager: InstallManager,
    favorite: Boolean,
    k: Float,
    toast: NxeToastState,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
) {
    val phases by manager.phases.collectAsStateWithLifecycle()
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    var pickedRepo by remember(port.id) { mutableStateOf<String?>(null) }
    val fallbackFork = remember(port, revision) { pickFork(manager, port) }
    val selectedFork = port.versions.firstOrNull { it.repo == pickedRepo } ?: fallbackFork
    val phase = phases[port.id] ?: InstallPhase.Idle
    val palette = NxeColors.palette

    Box(
        Modifier
            .fillMaxWidth()
            .height((500f * k).dp)
            .clip(RoundedCornerShape((10f * k).dp)),
    ) {
        Image(
            painter = painterResource(R.drawable.nxe_panel_bg),
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )
        Row(Modifier.fillMaxSize().padding((20f * k).dp)) {
            // Cover with gloss + floor reflection.
            DetailsCover(entry = entry, k = k)
            Spacer(Modifier.width((22f * k).dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy((10f * k).dp),
            ) {
                DetailsHeader(
                    entry = entry,
                    manager = manager,
                    favorite = favorite,
                    phase = phase,
                    k = k,
                    onFavorite = onFavorite,
                    onClose = onClose,
                )
                DetailsActions(
                    entry = entry,
                    fork = selectedFork,
                    manager = manager,
                    k = k,
                    toast = toast,
                )
                port.description?.let { description ->
                    SectionTitle("About", k = k)
                    Text(
                        text = description.trim(),
                        fontFamily = NxeFont,
                        fontSize = (17f * k).sp,
                        color = NxeColors.textDim,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                DetailsVersions(
                    port = port,
                    selected = selectedFork,
                    onSelect = { pickedRepo = it.repo },
                    manager = manager,
                    k = k,
                )
                DetailsReleases(port = port, fork = selectedFork, manager = manager, k = k, toast = toast)
                DetailsFilesSection(port = port, fork = selectedFork, k = k)
                Spacer(Modifier.height((28f * k).dp))
            }
        }
    }
}

/** Installed version, else recommended, else the only one with a release. */
private fun pickFork(manager: InstallManager, port: Port): Fork {
    val versions = port.versions
    return manager.installedFork(port)?.takeIf { it in versions }
        ?: port.recommendedFork?.takeIf { it in versions }
        ?: versions.firstOrNull()
        ?: port.forks.first()
}

@Composable
private fun DetailsCover(entry: GameEntry, k: Float) {
    val faceW = 200f * k
    val faceH = 270f * k
    Column {
        Box(
            Modifier
                .width(faceW.dp)
                .height(faceH.dp)
                .clip(RoundedCornerShape((8f * k).dp)),
        ) {
            AsyncImage(
                model = entry.coverUrl,
                contentDescription = entry.port.game,
                contentScale = ContentScale.Crop,
                placeholder = painterResource(R.drawable.nxe_tile_face),
                error = painterResource(R.drawable.nxe_tile_face),
                modifier = Modifier.fillMaxSize(),
            )
            // Gloss across the top third.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((faceH * 0.34f).dp)
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                        ),
                    ),
            )
        }
        // Floor reflection.
        Box(
            Modifier
                .offset(y = (4f * k).dp)
                .width(faceW.dp)
                .height((60f * k).dp)
                .clipToBounds()
                .graphicsLayer { scaleY = -1f }
                .alpha(0.4f),
        ) {
            AsyncImage(
                model = entry.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.9f),
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun DetailsHeader(
    entry: GameEntry,
    manager: InstallManager,
    favorite: Boolean,
    phase: InstallPhase,
    k: Float,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
) {
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    val status = remember(manager, revision, port) { manager.status(port) }
    val palette = NxeColors.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = listOfNotNull(entry.typeName, entry.platformName, statusLabel(status, phase))
                    .joinToString(" · "),
                fontFamily = NxeFont,
                fontSize = (17f * k).sp,
                color = palette.emerald,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        GamepadHintRow(
            hints = listOf(PadHint("B", "Close")),
            modifier = Modifier.padding(end = (10f * k).dp),
        )
        NxeButton(
            label = if (favorite) "Pinned" else "Pin to Favorites",
            onClick = onFavorite,
            accent = favorite,
            compact = true,
            k = k,
        )
        Spacer(Modifier.width((8f * k).dp))
        NxeButton(label = "Close", onClick = onClose, accent = false, compact = true, k = k)
    }
}

private fun statusLabel(status: PortStatus, phase: InstallPhase): String =
    when (phase) {
        is InstallPhase.Downloading, is InstallPhase.Paused, InstallPhase.Verifying,
        InstallPhase.Installing, InstallPhase.AwaitingUser,
        -> installPhaseLabel(phase)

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

/**
 * Play / Install / Update for the picked version with live download progress inside the
 * button, pause / resume / cancel, the failure notes (downgrade and conflicts need an
 * uninstall first, wired straight through), and the held/blocked warnings. Completing a
 * download fires the achievement-style toast.
 */
@Composable
private fun DetailsActions(
    entry: GameEntry,
    fork: Fork,
    manager: InstallManager,
    k: Float,
    toast: NxeToastState,
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecompaApplication }
    val prefs = remember(app) { app.prefs }
    val phases by manager.phases.collectAsStateWithLifecycle()
    val revision by manager.revision.collectAsStateWithLifecycle()
    val port = entry.port
    val phase = phases[port.id] ?: InstallPhase.Idle
    val status = remember(port, fork, revision) { manager.status(port, fork) }
    val installedTag = remember(port, fork, revision) { manager.installedTag(port, fork) }
    val held = remember(port, fork, revision) { manager.isHeld(port, fork) }
    val statusEntry = entry.copy(status = status)
    val palette = NxeColors.palette

    // Toast when a download finishes (Installing → Idle with the package present).
    var wasBusy by remember(port.id) { mutableStateOf(false) }
    LaunchedEffect(phase) {
        val busy = phase is InstallPhase.Downloading || phase is InstallPhase.Installing ||
            phase is InstallPhase.Verifying
        if (busy) wasBusy = true
        if (wasBusy && phase is InstallPhase.Idle && status.installed) {
            wasBusy = false
            toast.show("Download complete", port.game)
        }
    }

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

    val primary = primaryAction(statusEntry, phase)
    val onClick: (() -> Unit)? = when (primary?.target) {
        PrimaryTarget.INSTALL -> {
            { toast.show("Downloading", port.game); manager.install(port, fork) }
        }
        PrimaryTarget.PLAY -> {
            {
                manager.launchIntent(port, fork)?.let { intent ->
                    context.startActivity(intent)
                    prefs.markPlayed(port.id)
                }
            }
        }
        PrimaryTarget.ALLOW -> { { startSafely(manager.unknownSourcesSettingsIntent()) } }
        PrimaryTarget.PAUSE -> { { manager.pause(port.id); toast.show("Paused", port.game) } }
        PrimaryTarget.RESUME -> { { manager.resume(port.id); toast.show("Resuming", port.game) } }
        PrimaryTarget.FINISH -> { { manager.uninstallToReinstall(port)?.let(startSafely) } }
        PrimaryTarget.RETRY -> { { manager.install(port, fork) } }
        PrimaryTarget.BUSY -> null
        null -> null
    }

    Row(horizontalArrangement = Arrangement.spacedBy((10f * k).dp), verticalAlignment = Alignment.CenterVertically) {
        if (primary != null) {
            Box {
                NxeButton(label = primary.label, onClick = onClick, k = k)
                // In-button progress strip while the download runs.
                val progress = when (phase) {
                    is InstallPhase.Downloading -> phase.progress
                    is InstallPhase.Paused -> phase.progress
                    else -> null
                }
                if (progress != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height((4f * k).dp)
                            .background(Color.Black.copy(alpha = 0.45f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .background(palette.emerald),
                        )
                    }
                } else if (phase is InstallPhase.Verifying || phase is InstallPhase.Installing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height((4f * k).dp),
                        color = palette.emerald,
                        trackColor = Color.Black.copy(alpha = 0.45f),
                    )
                }
            }
        }
        if (phase is InstallPhase.Downloading || phase is InstallPhase.Paused) {
            NxeButton(
                label = "Cancel",
                onClick = { manager.cancelDownload(port.id) },
                accent = false,
                compact = true,
                k = k,
            )
        }
    }

    // A failed attempt that Android only clears with an uninstall first.
    if (phase is InstallPhase.Failed && phase.error.needsUninstall()) {
        Text(
            text = errorLabel(phase.error) { it.message ?: "Error" },
            fontFamily = NxeFont,
            fontSize = (16f * k).sp,
            color = palette.warning,
        )
        NxeButton(
            label = "Uninstall and reinstall",
            onClick = { manager.uninstallToReinstall(port)?.let(startSafely) },
            compact = true,
            k = k,
        )
    } else if (phase is InstallPhase.Failed) {
        Text(
            text = errorLabel(phase.error) { it.message ?: "Error" },
            fontFamily = NxeFont,
            fontSize = (16f * k).sp,
            color = palette.warning,
        )
    }

    if (status.installed) {
        fork.blockedReason(installedTag)?.let { blocked ->
            Text(
                text = blocked.reason?.let {
                    stringResource(R.string.status_blocked_reason, installedTag.orEmpty(), it)
                } ?: stringResource(R.string.status_blocked, installedTag.orEmpty()),
                fontFamily = NxeFont,
                fontSize = (16f * k).sp,
                color = palette.warning,
            )
        }
        if (held) {
            Text(
                text = stringResource(R.string.status_held, installedTag.orEmpty()),
                fontFamily = NxeFont,
                fontSize = (16f * k).sp,
                color = NxeColors.muted,
            )
        }
    }
}

internal fun forkLabel(fork: Fork): String = fork.name ?: fork.repo

/** The version picker: every version of the game, single select, marks installed/recommended. */
@Composable
private fun DetailsVersions(
    port: Port,
    selected: Fork,
    onSelect: (Fork) -> Unit,
    manager: InstallManager,
    k: Float,
) {
    val revision by manager.revision.collectAsStateWithLifecycle()
    SectionTitle(stringResource(R.string.section_versions), k = k)
    Column(verticalArrangement = Arrangement.spacedBy((6f * k).dp)) {
        port.versions.forEach { fork ->
            val installed = remember(port, fork, revision) { manager.status(port, fork).installed }
            val chosen = fork.repo == selected.repo
            val palette = NxeColors.palette
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape((8f * k).dp))
                    .background(
                        if (chosen) palette.selectGreen.copy(alpha = 0.35f) else palette.glass.copy(alpha = 0.6f),
                    )
                    .clickable { NxeSound.play("select"); onSelect(fork) }
                    .padding(horizontal = (12f * k).dp, vertical = (8f * k).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = forkLabel(fork),
                        fontFamily = NxeFont,
                        fontSize = (19f * k).sp,
                        color = if (chosen) palette.emerald else palette.text,
                        maxLines = 1,
                    )
                    val details = listOfNotNull(
                        fork.repo.takeIf { fork.name != null },
                        fork.release?.tag,
                    ).joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(
                            text = details,
                            fontFamily = NxeFont,
                            fontSize = (15f * k).sp,
                            color = NxeColors.muted,
                            maxLines = 1,
                        )
                    }
                }
                if (fork == port.recommendedFork) {
                    NxeChip(label = "Recommended", k = k)
                    Spacer(Modifier.width((6f * k).dp))
                }
                if (installed) {
                    NxeChip(label = "Installed", k = k)
                }
            }
        }
    }
}

/**
 * The picked version's latest release and the earlier ones the catalog keeps: install
 * any of them to go back when an update breaks something (held so Update All leaves it
 * alone). The different-signing-key confirm uses the reference's dialog flow.
 */
@Composable
private fun DetailsReleases(
    port: Port,
    fork: Fork,
    manager: InstallManager,
    k: Float,
    toast: NxeToastState,
) {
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
    val palette = NxeColors.palette

    // After the system uninstall of a differently-signed build, install the chosen release.
    LaunchedEffect(status, pendingRelease) {
        val pending = pendingRelease
        if (pending != null && status == PortStatus.NotInstalled) {
            pendingRelease = null
            manager.install(port, fork, pending)
        }
    }

    SectionTitle("Releases", k = k)
    Text(
        text = stringResource(R.string.versions_help),
        fontFamily = NxeFont,
        fontSize = (16f * k).sp,
        color = NxeColors.muted,
    )
    if (phase is InstallPhase.Failed && phase.error == InstallError.Downgrade) {
        Text(
            text = stringResource(R.string.error_downgrade),
            fontFamily = NxeFont,
            fontSize = (16f * k).sp,
            color = palette.warning,
        )
    }
    (listOf(fork.release) + fork.history).filterNotNull().forEach { release ->
        ReleaseRow(
            release = release,
            latest = release == fork.release,
            installed = status.installed && release.tag == installedTag,
            enabled = canPick,
            k = k,
            onInstall = {
                toast.show("Installing", release.tag)
                manager.install(port, fork, release)
            },
        )
    }

    if (fork.formerLines.isNotEmpty()) {
        Spacer(Modifier.height((6f * k).dp))
        Text(
            text = stringResource(R.string.versions_former_title),
            fontFamily = NxeFont,
            fontSize = (19f * k).sp,
            color = palette.text,
        )
        Text(
            text = stringResource(R.string.versions_former_note),
            fontFamily = NxeFont,
            fontSize = (16f * k).sp,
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
                    k = k,
                    onInstall = {
                        if (normal) {
                            toast.show("Installing", release.tag)
                            manager.install(port, fork, release)
                        } else {
                            signatureTarget = release
                        }
                    },
                )
            }
        }
    }

    signatureTarget?.let { target ->
        androidx.compose.ui.window.Popup(
            onDismissRequest = { signatureTarget = null },
            alignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape((10f * k).dp))
                    .background(palette.panel)
                    .padding((20f * k).dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy((12f * k).dp)) {
                    Text(
                        text = "Different signing key",
                        fontFamily = NxeFont,
                        fontSize = (24f * k).sp,
                        color = palette.text,
                    )
                    Text(
                        text = stringResource(R.string.versions_former_note),
                        fontFamily = NxeFont,
                        fontSize = (16f * k).sp,
                        color = NxeColors.muted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy((10f * k).dp)) {
                        NxeButton(
                            label = "Uninstall and install",
                            onClick = {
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
                            },
                            compact = true,
                            k = k,
                        )
                        NxeButton(
                            label = "Cancel",
                            onClick = { signatureTarget = null },
                            accent = false,
                            compact = true,
                            k = k,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseRow(
    release: Release,
    latest: Boolean,
    installed: Boolean,
    enabled: Boolean,
    k: Float,
    onInstall: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = (3f * k).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((6f * k).dp),
            ) {
                Text(
                    text = release.name.ifBlank { release.tag },
                    fontFamily = NxeFont,
                    fontSize = (18f * k).sp,
                    color = NxeColors.palette.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (latest) NxeChip(label = stringResource(R.string.version_latest), k = k)
            }
            release.publishedAt?.take(10)?.let { date ->
                Text(
                    text = date,
                    fontFamily = NxeFont,
                    fontSize = (14f * k).sp,
                    color = NxeColors.muted,
                )
            }
        }
        if (installed) {
            NxeChip(label = "Installed", k = k)
        } else {
            NxeButton(
                label = stringResource(R.string.version_install),
                onClick = if (enabled) onInstall else null,
                compact = true,
                k = k,
            )
        }
    }
}
