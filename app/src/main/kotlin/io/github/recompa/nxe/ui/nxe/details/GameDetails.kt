package io.github.recompa.nxe.ui.nxe.details

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseIn
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.recompa.nxe.R
import io.github.recompa.nxe.RecompaApplication
import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.Release
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.install.InstallError
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.recompa.nxe.ui.nxe.GameEntry
import io.github.recompa.nxe.ui.nxe.NxeButton
import io.github.recompa.nxe.ui.nxe.NxeChip
import io.github.recompa.nxe.ui.nxe.NxeColors
import io.github.recompa.nxe.ui.nxe.NxeFont
import io.github.recompa.nxe.ui.nxe.CoverArt
import io.github.recompa.nxe.ui.nxe.NxeCoverImage
import io.github.recompa.nxe.ui.nxe.nxeCutoutPadding
import io.github.recompa.nxe.ui.nxe.SectionTitle
import io.github.recompa.nxe.ui.nxe.audio.NxeSound
import io.github.recompa.nxe.ui.nxe.gamepad.GamepadHintRow
import io.github.recompa.nxe.ui.nxe.gamepad.PadHint
import io.github.recompa.nxe.ui.nxe.toast.NxeToastState
import kotlinx.coroutines.launch

/**
 * Game Details — a full-screen immersive NXE/NPE view (never a floating grey popup):
 * the artwork bleeds edge-to-edge behind the notch (blurred + vignetted), the left
 * column carries the uncropped box art in a glossy glass-bevel frame with a floor
 * reflection and readable platform/port-type/installed/version tags, and the right
 * column is the large title, `\u2190 Back` (hardware/gesture Back too), the authentic
 * NXE action list of full-width glossy bars with glowing green focus, the scrollable
 * overview and the port's source/signing info.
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
        titlePop.animateTo(1f, tween(300, easing = EaseOutCubic))
        progress.animateTo(1f, tween(300, easing = EaseOutCubic))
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

    Box(Modifier.fillMaxSize()) {
        // Full-bleed artwork backdrop: edge-to-edge behind the cutout, tap to dismiss.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value)
                .pointerInput(Unit) { detectTapGestures(onTap = { currentClose() }) },
        ) {
            DetailsBackdrop(entry = entry, k = k)
        }
        // Foreground: cutout padding so tags/title/bars never sit under the camera hole.
        Row(
            modifier = Modifier
                .fillMaxSize()
                .nxeCutoutPadding()
                .alpha(progress.value)
                .padding(start = (54f * k).dp, top = (30f * k).dp, end = (54f * k).dp, bottom = (30f * k).dp),
        ) {
            DetailsCoverColumn(entry = entry, k = k, manager = manager)
            Spacer(Modifier.width((40f * k).dp))
            DetailsBody(
                modifier = Modifier.weight(1f),
                entry = entry,
                manager = manager,
                favorite = favorite,
                k = k,
                toast = toast,
                onFavorite = onFavorite,
                onClose = currentClose,
                titleProgress = titlePop.value,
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

/**
 * The action-bar palette, unit-tested for contrast: the primary Install/Play
 * gradient carries `#FFFFFF` bold text with a black drop shadow (Play-store
 * green, never pale yellow-green), and the open-section ("release history")
 * row is solid `#263038` under white text.
 */
internal object DetailsColors {
    val primaryTop = Color(0xFF4F8A08)
    val primaryBottom = Color(0xFF6FA815)
    val primaryLabel = Color.White
    val historyRow = Color(0xFF263038)

    /** Secondary rows (Game Files Setup / Versions / Favorites): dark frosted
     *  bar with a white title and #C8D4DE subtitles — never pale-on-pale. */
    val secondaryBar = Color(0xFF222B35)
    val secondarySub = Color(0xFFC8D4DE)
}

/**
 * The full-bleed backdrop: the game's own artwork cropped to the screen, darkened and
 * blurred (real gaussian on API 31+, tinted fill below), then a radial vignette plus a
 * vertical scrim so white NXE type stays readable over any cover.
 */
@Composable
private fun DetailsBackdrop(entry: GameEntry, k: Float) {
    val backdropUrls = remember(entry.port) { CoverArt.backdropUrls(entry.port) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        NxeCoverImage(
            urls = backdropUrls,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .blur((36f * k).dp),
        ) {
            // No art at all: the authentic NXE horizon shows through instead of black.
            Image(
                painter = painterResource(R.drawable.nxe_wall_1),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // The spec scrim: dark-emerald/charcoal — light enough that the real
        // artwork stays richly visible, stronger on the right where the copy sits.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1512).copy(alpha = 0.60f)),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color.Transparent,
                        1f to Color(0xFF0A120E).copy(alpha = 0.28f),
                    ),
                ),
        )
        // Radial vignette: transparent at the centre, near-black at the corners.
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        brush = Brush.radialGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.24f),
                            1f to Color.Black.copy(alpha = 0.80f),
                            center = center,
                            radius = size.maxDimension * 0.75f,
                        ),
                    )
                },
        )
        // Vertical scrim: darker top and bottom for the title/back/tags.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.48f),
                            Color.Black.copy(alpha = 0.18f),
                            Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
                ),
        )
    }
}

/**
 * Left column: the uncropped cover in a glossy glass-bevel frame (blurred fill behind
 * `ContentScale.Fit`, so poster proportions are never decapitated), the restrained
 * floor reflection, and the readable platform / port-type / installed / version tags.
 */
@Composable
private fun DetailsCoverColumn(entry: GameEntry, k: Float, manager: InstallManager) {
    val palette = NxeColors.palette
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    val status = remember(manager, revision, port) { manager.status(port) }
    val phase = (manager.phases.collectAsStateWithLifecycle().value)[port.id] ?: InstallPhase.Idle
    val installedTag = remember(manager, revision, port) {
        manager.installedFork(port)?.let { manager.installedTag(port, it) }
    }
    val versionTag = installedTag ?: port.recommendedFork?.release?.tag ?: port.versions.firstOrNull()?.release?.tag
    val faceW = 300f * k
    val faceH = 405f * k
    val shape = RoundedCornerShape((10f * k).dp)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((10f * k).dp),
    ) {
        // Cover card: blurred fill + strictly uncropped Fit + gloss + bevel.
        Box(
            Modifier
                .width(faceW.dp)
                .height(faceH.dp)
                .clip(shape),
        ) {
            Box(Modifier.fillMaxSize().background(Color(0xFF12160F))) {
                NxeCoverImage(
                    urls = entry.coverUrls,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur((24f * k).dp),
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                )
                NxeCoverImage(
                    urls = entry.coverUrls,
                    contentDescription = entry.port.game,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Graphic-only fallback: Details already renders the title below,
                    // so the card must never double-print it.
                    io.github.recompa.nxe.ui.nxe.NxeFallbackCover(
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height((faceH * 0.30f).dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.White.copy(alpha = 0.18f), Color.Transparent),
                        ),
                    ),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .border((2f * k).dp, Color.White.copy(alpha = 0.32f), shape),
            )
        }
        // Restrained floor reflection — masked to nothing within a quarter of its height.
        Box(
            Modifier
                .offset(y = (4f * k).dp)
                .width(faceW.dp)
                .height((56f * k).dp)
                .clipToBounds()
                .graphicsLayer { scaleY = -1f }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.20f),
                            1f to Color.White.copy(alpha = 0f),
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                }
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            NxeCoverImage(
                urls = entry.coverUrls,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.9f),
                        ),
                    ),
            )
        }
        // Readable tags: platform, port type, installed state, version.
        Row(horizontalArrangement = Arrangement.spacedBy((8f * k).dp)) {
            NxeChip(label = entry.platformName, k = k)
            NxeChip(label = entry.typeName, k = k)
        }
        Row(horizontalArrangement = Arrangement.spacedBy((8f * k).dp)) {
            NxeChip(label = statusLabel(status, phase), k = k)
            versionTag?.let { NxeChip(label = "v$it", k = k) }
        }
    }
}

/**
 * The right column: `\u2190 Back`, the large title, the NXE action list (full-width
 * glossy bars — primary action wears the glowing green focus gradient and carries the
 * inline download progress + Cancel), the expandable Game Files / Versions sections,
 * the scrollable Overview and the port source/signing info.
 */
@Composable
private fun DetailsBody(
    modifier: Modifier,
    entry: GameEntry,
    manager: InstallManager,
    favorite: Boolean,
    k: Float,
    toast: NxeToastState,
    onFavorite: () -> Unit,
    onClose: () -> Unit,
    titleProgress: Float,
) {
    val port = entry.port
    val revision by manager.revision.collectAsStateWithLifecycle()
    var pickedRepo by remember(port.id) { mutableStateOf<String?>(null) }
    val fallbackFork = remember(port, revision) { pickFork(manager, port) }
    val selectedFork = port.versions.firstOrNull { it.repo == pickedRepo } ?: fallbackFork
    var showVersions by remember(port.id) { mutableStateOf(false) }
    var showFiles by remember(port.id) { mutableStateOf(false) }
    val palette = NxeColors.palette

    Column(
        modifier = modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState()),
        // Balanced rhythm between Overview / Port Info / Releases sections.
        verticalArrangement = Arrangement.spacedBy((14f * k).dp),
    ) {
        // Back affordance + gamepad legend (hardware/gesture Back is wired too).
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(palette.glass)
                    .border(1.dp, palette.hairline, RoundedCornerShape(50))
                    .clickable {
                        NxeSound.play("back")
                        onClose()
                    }
                    .padding(horizontal = (16f * k).dp, vertical = (8f * k).dp),
            ) {
                Text(
                    text = "\u2190 Back",
                    color = Color.White,
                    fontFamily = NxeFont,
                    fontSize = (20f * k).sp,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.weight(1f))
            GamepadHintRow(
                hints = listOf(PadHint("B", "Close")),
                modifier = Modifier.padding(end = (6f * k).dp),
            )
        }

        // Large title.
        Text(
            text = entry.port.game,
            color = Color.White,
            fontFamily = NxeFont,
            fontSize = (44f * k).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = androidx.compose.ui.geometry.Offset(1.5f * k, 2.5f * k),
                    blurRadius = 6f * k,
                ),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayerUnfold(titleProgress),
        )

        DetailsActionList(
            entry = entry,
            fork = selectedFork,
            manager = manager,
            k = k,
            toast = toast,
            favorite = favorite,
            onFavorite = onFavorite,
            showFiles = showFiles,
            onToggleFiles = { showFiles = !showFiles },
            showVersions = showVersions,
            onToggleVersions = { showVersions = !showVersions },
            onSelectVersion = { picked -> pickedRepo = picked.repo },
        )

        port.description?.let { description ->
            SectionTitle("Overview", k = k)
            Text(
                text = description.trim(),
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
                color = Color(0xFFE8EEF2),
                lineHeight = (22f * k).sp,
            )
        }

        // Port source / signing info.
        SectionTitle("Port source", k = k)
        Text(
            text = forkLabel(selectedFork),
            fontFamily = FontFamily.SansSerif,
            fontSize = (15f * k).sp,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = selectedFork.repo,
            fontFamily = FontFamily.SansSerif,
            fontSize = (15f * k).sp,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        selectedFork.signerSha256?.let { sha ->
            Text(
                text = "Signing key ${sha.take(10)}\u2026${sha.takeLast(8)}",
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height((24f * k).dp))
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
 * The NXE action list: full-width glossy bars with glowing green focus. The primary
 * action (Play / Download & Install / Update / Pause / Resume / Retry …) wears the
 * reference's focus gradient `#BDD3A1 \u2192 #5D9809 \u2192 #6D9A17` with the emerald
 * glow halo and carries the download's inline progress + a Cancel bar; below it sit
 * Game Files Setup (SAF wizard), Versions & Rollback and Add/Remove Favorites as
 * plain glass bars, then the expandable sections themselves.
 */
@Composable
private fun DetailsActionList(
    entry: GameEntry,
    fork: Fork,
    manager: InstallManager,
    k: Float,
    toast: NxeToastState,
    favorite: Boolean,
    onFavorite: () -> Unit,
    showFiles: Boolean,
    onToggleFiles: () -> Unit,
    showVersions: Boolean,
    onToggleVersions: () -> Unit,
    onSelectVersion: (Fork) -> Unit,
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

    // Toast when a download finishes (Installing \u2192 Idle with the package present).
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

    Column(verticalArrangement = Arrangement.spacedBy((9f * k).dp)) {
        // ------------------------------------------- primary bar + cancel
        if (primary != null) {
            val downloadProgress = when (phase) {
                is InstallPhase.Downloading -> phase.progress
                is InstallPhase.Paused -> phase.progress
                else -> null
            }
            val indeterminate = phase is InstallPhase.Verifying || phase is InstallPhase.Installing
            DetailsBar(
                label = primary.label,
                k = k,
                onClick = onClick,
                primary = true,
                progress = downloadProgress,
                indeterminate = indeterminate,
            )
        }
        if (phase is InstallPhase.Downloading || phase is InstallPhase.Paused) {
            DetailsBar(
                label = "Cancel",
                k = k,
                onClick = { manager.cancelDownload(port.id) },
            )
        }

        // A failed attempt that Android only clears with an uninstall first.
        if (phase is InstallPhase.Failed && phase.error.needsUninstall()) {
            Text(
                text = errorLabel(phase.error) { it.message ?: "Error" },
                fontFamily = FontFamily.SansSerif,
                fontSize = (16f * k).sp,
                color = palette.warning,
            )
            DetailsBar(
                label = "Uninstall and reinstall",
                k = k,
                onClick = { manager.uninstallToReinstall(port)?.let(startSafely) },
            )
        } else if (phase is InstallPhase.Failed) {
            Text(
                text = errorLabel(phase.error) { it.message ?: "Error" },
                fontFamily = FontFamily.SansSerif,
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
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = palette.warning,
                )
            }
            if (held) {
                Text(
                    text = stringResource(R.string.status_held, installedTag.orEmpty()),
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = NxeColors.muted,
                )
            }
        }

        // ------------------------------------------- the rest of the blade list
        DetailsBar(
            label = if (showFiles) "Close Game Files Setup" else "Game Files Setup",
            k = k,
            onClick = onToggleFiles,
            active = showFiles,
            trailing = if (showFiles) "\u25be" else "\u25b8",
        )
        DetailsBar(
            label = if (showVersions) "Hide Versions & Rollback" else "Versions & Rollback",
            k = k,
            onClick = onToggleVersions,
            active = showVersions,
            trailing = if (showVersions) "\u25be" else "\u25b8",
        )
        DetailsBar(
            label = if (favorite) "Remove from Favorites" else "Add to Favorites",
            k = k,
            onClick = onFavorite,
            active = favorite,
        )

        if (showVersions) {
            DetailsVersions(
                port = port,
                selected = fork,
                onSelect = onSelectVersion,
                manager = manager,
                k = k,
            )
        }
        if (showFiles) {
            DetailsFilesSection(port = port, fork = fork, k = k)
        }
    }
}

/**
 * One full-width NXE action bar: glossy dark glass by default, the emerald focus
 * gradient + glow halo on [primary], a tinted state while its section is open
 * ([active]), inline download progress ([progress]) or an indeterminate strip
 * ([indeterminate]) along the bottom edge, and a dimmed inert look when there is
 * no [onClick].
 */
@Composable
private fun DetailsBar(
    label: String,
    k: Float,
    onClick: (() -> Unit)?,
    primary: Boolean = false,
    active: Boolean = false,
    trailing: String? = null,
    progress: Float? = null,
    indeterminate: Boolean = false,
) {
    val palette = NxeColors.palette
    val shape = RoundedCornerShape((6f * k).dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height((48f * k).dp)
            .clip(shape)
            .background(
                when {
                    // Play-matching install green: white bold text + a black drop
                    // shadow rides this gradient (never pale yellow-green on green).
                    primary -> Brush.verticalGradient(
                        listOf(DetailsColors.primaryTop, DetailsColors.primaryBottom),
                    )
                    // Open-section row ("Versions & Rollback" history): solid dark
                    // slate under white text — never pale-on-pale.
                    active -> Brush.verticalGradient(
                        listOf(DetailsColors.historyRow, DetailsColors.historyRow),
                    )
                    else -> Brush.verticalGradient(
                        listOf(DetailsColors.secondaryBar, DetailsColors.secondaryBar),
                    )
                },
            )
            .border(
                width = (1.2f * k).dp,
                color = when {
                    primary -> Color.White.copy(alpha = 0.40f)
                    active -> Color.White.copy(alpha = 0.50f)
                    else -> Color.White.copy(alpha = 0.22f)
                },
                shape = shape,
            )
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        NxeSound.play("select")
                        onClick()
                    }
                } else {
                    Modifier
                },
            )
            .alpha(if (onClick != null) 1f else 0.55f)
            .padding(horizontal = (20f * k).dp)
            // Glowing green focus halo — outermost so the blur is never clipped away.
            .then(
                if (primary && onClick != null) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = shape,
                        ambientColor = palette.emerald,
                        spotColor = palette.emerald,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = if (primary) DetailsColors.primaryLabel else Color.White,
                fontFamily = NxeFont,
                fontWeight = if (primary) FontWeight.Bold else FontWeight.Normal,
                fontSize = (23f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(
                        color = Color.Black.copy(alpha = if (primary) 0.6f else 0.7f),
                        offset = androidx.compose.ui.geometry.Offset(0.8f * k, 1.4f * k),
                        blurRadius = 3f * k,
                    ),
                ),
                modifier = Modifier.weight(1f),
            )
            if (trailing != null) {
                Text(
                    text = trailing,
                    color = Color.White.copy(alpha = 0.85f),
                    fontFamily = NxeFont,
                    fontSize = (20f * k).sp,
                    maxLines = 1,
                )
            }
        }
        // Inline progress along the bar's bottom edge.
        if (progress != null || indeterminate) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((4f * k).dp)
                    .background(Color.Black.copy(alpha = 0.45f)),
            ) {
                if (progress != null) {
                    Box(
                        Modifier
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(palette.emerald),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                        color = palette.emerald,
                        trackColor = Color.Transparent,
                    )
                }
            }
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
                            fontFamily = FontFamily.SansSerif,
                            fontSize = (16f * k).sp,
                            color = DetailsColors.secondarySub,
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
        fontFamily = FontFamily.SansSerif,
        fontSize = (15f * k).sp,
        color = DetailsColors.secondarySub,
    )
    if (phase is InstallPhase.Failed && phase.error == InstallError.Downgrade) {
        Text(
            text = stringResource(R.string.error_downgrade),
            fontFamily = FontFamily.SansSerif,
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
            fontFamily = FontFamily.SansSerif,
            fontSize = (16f * k).sp,
            color = DetailsColors.secondarySub,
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
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (16f * k).sp,
                        color = DetailsColors.secondarySub,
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
                    fontFamily = FontFamily.SansSerif,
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
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                    color = DetailsColors.secondarySub,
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
