package io.github.kalasyan.recompa.ui.nxe

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.blade.GameBlade
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadBus
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import io.github.kalasyan.recompa.ui.nxe.guide.GuideOverlay
import io.github.kalasyan.recompa.ui.nxe.carousel.GameCarousel
import io.github.kalasyan.recompa.ui.nxe.carousel.GlassPill
import io.github.kalasyan.recompa.ui.nxe.carousel.NxeCarouselController
import io.github.kalasyan.recompa.ui.nxe.carousel.HeroActionPills
import io.github.kalasyan.recompa.ui.nxe.channels.CatalogFilters
import io.github.kalasyan.recompa.ui.nxe.channels.ChannelRail
import io.github.kalasyan.recompa.ui.nxe.channels.ChannelStrip
import io.github.kalasyan.recompa.ui.nxe.channels.NxeChannel
import io.github.kalasyan.recompa.ui.nxe.channels.UpdatesQueue
import io.github.kalasyan.recompa.ui.nxe.horizon.HorizonCanvas

/**
 * The NXE dashboard shell: curved horizon, vertical channel rail (portrait: top strip),
 * the 3D game card deck and the glass action pills — landscape-first with a compact
 * portrait layout.100% touch first: controller glyph prompts and DPAD navigation
 * switch in automatically once a physical gamepad sends input (no glyphs before that).
 */
@Composable
fun NxeDashboardScreen(viewModel: DashboardViewModel = viewModel()) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecompaApplication }
    val manager = remember(app) { app.installManager }
    val prefs = remember(app) { app.prefs }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val data by viewModel.data.collectAsStateWithLifecycle()
    val oled by viewModel.oledHorizon.collectAsStateWithLifecycle()
    val phases by manager.phases.collectAsStateWithLifecycle()

    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val soundOn by prefs.soundEnabled.collectAsStateWithLifecycle()

    var channel by remember { mutableStateOf(NxeChannel.ALL_GAMES) }
    var platformFilter by remember { mutableStateOf<String?>(null) }
    var genreFilter by remember { mutableStateOf<String?>(null) }
    var focused by remember { mutableStateOf<GameEntry?>(null) }
    var bladeEntry by remember { mutableStateOf<GameEntry?>(null) }
    var guideOpen by remember { mutableStateOf(false) }
    val carouselController = remember { NxeCarouselController() }

    val selectChannel: (NxeChannel) -> Unit = { next ->
        if (channel != next) NxeSound.play("ui_channel")
        channel = next
        focused = null
        platformFilter = null
        genreFilter = null
    }

    fun openGuide() {
        if (!guideOpen) {
            NxeSound.play("ui_guide_open")
            guideOpen = true
        }
    }
    fun closeGuide() {
        if (guideOpen) {
            NxeSound.play("ui_guide_close")
            guideOpen = false
        }
    }

    LaunchedEffect(Unit) { viewModel.refreshIfStale() }

    // Physical gamepad navigation at the top level: A opens the blade for the focused
    // card, B closes, Start toggles the Guide, DPAD/L1/R1 drive cards and channels.
    DisposableEffect(Unit) {
        GamepadBus.handler = { keyCode, repeat ->
            val guide = guideOpen
            val blade = bladeEntry
            when {
                keyCode == GamepadBus.BUTTON_START || keyCode == GamepadBus.BUTTON_SELECT -> {
                    if (!repeat) {
                        if (guide) closeGuide() else openGuide()
                    }
                    true
                }
                keyCode == GamepadBus.BUTTON_B -> when {
                    blade != null -> {
                        bladeEntry = null
                        NxeSound.play("ui_back")
                        true
                    }
                    guide -> {
                        closeGuide()
                        true
                    }
                    else -> false
                }
                keyCode == GamepadBus.BUTTON_A -> when {
                    guide || blade != null -> false
                    else -> {
                        focused?.let { bladeEntry = it }
                        focused != null
                    }
                }
                keyCode == GamepadBus.BUTTON_L1 || GamepadBus.isDpadUp(keyCode) -> {
                    if (guide || blade != null) false else {
                        val index = NxeChannel.entries.indexOf(channel)
                        if (index > 0) {
                            selectChannel(NxeChannel.entries[index - 1])
                            true
                        } else false
                    }
                }
                keyCode == GamepadBus.BUTTON_R1 || GamepadBus.isDpadDown(keyCode) -> {
                    if (guide || blade != null) false else {
                        val index = NxeChannel.entries.indexOf(channel)
                        if (index < NxeChannel.entries.lastIndex) {
                            selectChannel(NxeChannel.entries[index + 1])
                            true
                        } else false
                    }
                }
                GamepadBus.isDpadLeft(keyCode) -> {
                    if (guide || blade != null) false else {
                        carouselController.nudgeBy(-1)
                        true
                    }
                }
                GamepadBus.isDpadRight(keyCode) -> {
                    if (guide || blade != null) false else {
                        carouselController.nudgeBy(1)
                        true
                    }
                }
                else -> false
            }
        }
        onDispose { GamepadBus.handler = null }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(NxeColors.black),
    ) {
        val landscape = maxWidth > maxHeight
        var tint by remember { mutableStateOf(Color(0xFF0E1C15)) }
        LaunchedEffect(focused?.coverUrl) {
            tint = viewModel.coverTint(focused?.coverUrl) ?: Color(0xFF0E1C15)
        }
        HorizonCanvas(tint = tint, oled = oled, modifier = Modifier.matchParentSize())

        when (val s = state) {
            DashboardState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = NxeColors.emerald)
            }

            is DashboardState.Failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (s.newerCatalog) {
                            "The catalog was published by a newer version of ReNXE."
                        } else {
                            "The catalog could not be reached."
                        },
                        color = NxeColors.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = viewModel::refresh) {
                        Text("Retry", color = NxeColors.emerald)
                    }
                }
            }

            is DashboardState.Ready -> {
                val onSelectChannel = selectChannel
                if (landscape) {
                    Row(Modifier.fillMaxSize()) {
                        ChannelRail(
                            selected = channel,
                            onSelect = onSelectChannel,
                            modifier = Modifier.width(232.dp),
                        )
                        Column(Modifier.weight(1f).fillMaxWidth()) {
                            DashboardHeader(
                                channel = channel,
                                count = channelCount(channel, data, platformFilter, genreFilter),
                                fromCache = s.fromCache,
                                oled = oled,
                                onToggleOled = { viewModel.setOledHorizon(!oled) },
                                onRefresh = viewModel::refresh,
                                onGuide = { openGuide() },
                            )
                            GamepadHintRow(
                                hints = dashboardPadHints(),
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            ChannelBody(
                                viewModel = viewModel,
                                manager = manager,
                                channel = channel,
                                data = data,
                                phases = phases,
                                platformFilter = platformFilter,
                                genreFilter = genreFilter,
                                onPlatform = { platformFilter = it },
                                onGenre = { genreFilter = it },
                                focused = focused,
                                onFocusChange = {
                                    focused = it
                                    NxeSound.play("ui_focus")
                                },
                                onOpenBlade = { bladeEntry = it },
                                carouselController = carouselController,
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        ChannelStrip(selected = channel, onSelect = onSelectChannel)
                        DashboardHeader(
                            channel = channel,
                            count = channelCount(channel, data, platformFilter, genreFilter),
                            fromCache = s.fromCache,
                            oled = oled,
                            onToggleOled = { viewModel.setOledHorizon(!oled) },
                            onRefresh = viewModel::refresh,
                            onGuide = { openGuide() },
                        )
                        GamepadHintRow(
                            hints = dashboardPadHints(),
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        ChannelBody(
                            viewModel = viewModel,
                            manager = manager,
                            channel = channel,
                            data = data,
                            phases = phases,
                            platformFilter = platformFilter,
                            genreFilter = genreFilter,
                            onPlatform = { platformFilter = it },
                            onGenre = { genreFilter = it },
                            focused = focused,
                            onFocusChange = {
                                focused = it
                                NxeSound.play("ui_focus")
                            },
                            onOpenBlade = { bladeEntry = it },
                            carouselController = carouselController,
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Sound toggle follows the Guide setting.
        LaunchedEffect(soundOn) { NxeSound.enabled = soundOn }

        // Right edge: swipe inward to open the Guide. The right edge stays free of the
        // system back gesture, and plain taps pass through to the cards underneath.
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(28.dp)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    var accumulatedX = 0f
                    var accumulatedY = 0f
                    var decided = false
                    detectDragGestures(onDrag = { change, drag ->
                        change.consume()
                        if (decided) return@detectDragGestures
                        accumulatedX += drag.x
                        accumulatedY += drag.y
                        when {
                            kotlin.math.abs(accumulatedY) > 60f -> decided = true
                            accumulatedX <= -70f -> {
                                decided = true
                                openGuide()
                            }
                        }
                    })
                },
        )

        GuideOverlay(
            open = guideOpen,
            data = data,
            oled = oled,
            sound = soundOn,
            landscape = landscape,
            onClose = { closeGuide() },
            onToggleOled = { viewModel.setOledHorizon(!oled) },
            onToggleSound = { prefs.setSoundEnabled(!soundOn) },
            onRefresh = viewModel::refresh,
            onOpenEntry = { bladeEntry = it },
        )

        // The Game Blade slides over everything when the focused hero card is tapped.
        bladeEntry?.let { entry ->
            GameBlade(
                entry = entry,
                favorite = entry.port.id in favorites,
                onFavorite = { viewModel.toggleFavorite(entry.port.id) },
                onClose = { bladeEntry = null },
                panelFraction = if (landscape) 0.64f else 0.95f,
            )
        }
    }
}

/** The controller hint row shown once a physical gamepad has been used. */
private fun dashboardPadHints(): List<PadHint> = listOf(
    PadHint("A", "Open"),
    PadHint("\u2190\u2192", "Cards"),
    PadHint("\u2191\u2193", "Channels"),
    PadHint("Start", "Guide"),
    PadHint("B", "Back"),
)

private fun channelCount(
    channel: NxeChannel,
    data: DashboardData,
    platform: String?,
    genre: String?,
): Int = when (channel) {
    NxeChannel.MY_GAMES -> data.myGames.size
    NxeChannel.ALL_GAMES -> data.all.count { entry ->
        (platform == null || platform in entry.port.platforms) &&
            (genre == null || genre in entry.port.genres)
    }
    NxeChannel.FAVORITES -> data.favorites.size
    NxeChannel.UPDATES -> data.updates.size
}

@Composable
private fun ChannelBody(
    viewModel: DashboardViewModel,
    manager: InstallManager,
    channel: NxeChannel,
    data: DashboardData,
    phases: Map<String, InstallPhase>,
    platformFilter: String?,
    genreFilter: String?,
    onPlatform: (String?) -> Unit,
    onGenre: (String?) -> Unit,
    focused: GameEntry?,
    onFocusChange: (GameEntry) -> Unit,
    onOpenBlade: (GameEntry) -> Unit,
    carouselController: NxeCarouselController,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecompaApplication }
    val prefs = remember(app) { app.prefs }
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()

    val install: (GameEntry) -> Unit = { entry ->
        val port = entry.port
        (port.versions.firstOrNull() ?: port.recommendedFork)?.let { fork ->
            manager.install(port, fork)
        }
    }
    val play: (GameEntry) -> Unit = { entry ->
        val port = entry.port
        val fork = manager.installedFork(port) ?: port.recommendedFork
        val intent = fork?.let { manager.launchIntent(port, it) }
        if (intent != null) {
            context.startActivity(intent)
            prefs.markPlayed(port.id)
        }
    }

    when (channel) {
        NxeChannel.UPDATES -> UpdatesQueue(
            data = data,
            phases = phases,
            portLabel = manager::label,
            onUpdate = install,
            onUpdateAll = { manager.updateAll(data.all.map { it.port }) },
            onPause = manager::pause,
            onResume = manager::resume,
            onCancel = manager::cancelDownload,
            modifier = modifier,
        )

        else -> {
            val entries = when (channel) {
                NxeChannel.MY_GAMES -> data.myGames
                NxeChannel.FAVORITES -> data.favorites
                else -> data.all.filter { entry ->
                    (platformFilter == null || platformFilter in entry.port.platforms) &&
                        (genreFilter == null || genreFilter in entry.port.genres)
                }
            }
            Column(modifier) {
                if (channel == NxeChannel.ALL_GAMES) {
                    CatalogFilters(
                        data = data,
                        platform = platformFilter,
                        genre = genreFilter,
                        onPlatform = onPlatform,
                        onGenre = onGenre,
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    if (entries.isEmpty()) {
                        Text(
                            text = emptyHint(channel, platformFilter, genreFilter),
                            style = MaterialTheme.typography.bodyMedium,
                            color = NxeColors.muted,
                        )
                    } else {
                        key(channel, platformFilter, genreFilter) {
                            GameCarousel(
                                entries = entries,
                                onHeroTap = onOpenBlade,
                                onFocusChange = onFocusChange,
                                controller = carouselController,
                            )
                        }
                    }
                }
                val phase = focused?.let { phases[it.port.id] }
                HeroActionPills(
                    entry = focused,
                    phase = phase,
                    favorite = focused != null && focused.port.id in favorites,
                    onInstall = { focused?.let(install) },
                    onPlay = { focused?.let(play) },
                    onAllow = { context.nxeStartSafely(manager.unknownSourcesSettingsIntent()) },
                    onPause = { focused?.let { manager.pause(it.port.id) } },
                    onResume = { focused?.let { manager.resume(it.port.id) } },
                    onUninstallToReinstall = {
                        focused?.let { entry ->
                            manager.uninstallToReinstall(entry.port)?.let(context::nxeStartSafely)
                        }
                    },
                    onFavorite = { focused?.let { viewModel.toggleFavorite(it.port.id) } },
                )
            }
        }
    }
}

private fun emptyHint(channel: NxeChannel, platform: String?, genre: String?): String = when {
    channel == NxeChannel.MY_GAMES -> "No games installed yet.\nPick one from All Games."
    channel == NxeChannel.FAVORITES -> "No favorites yet.\nTap Favorite on any game."
    platform != null || genre != null -> "No games match these filters."
    else -> "The catalog is empty."
}

@Composable
private fun DashboardHeader(
    channel: NxeChannel,
    count: Int,
    fromCache: Boolean,
    oled: Boolean,
    onToggleOled: () -> Unit,
    onRefresh: () -> Unit,
    onGuide: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "ReNXE",
            color = NxeColors.emerald,
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.width(14.dp))
        Column {
            Text(
                text = channel.label,
                color = NxeColors.text,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = "$count ${if (count == 1) "game" else "games"}" + if (fromCache) " · offline" else "",
                color = NxeColors.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        Spacer(Modifier.weight(1f))
        GlassPill(label = "Guide", onClick = onGuide, accent = false)
        Spacer(Modifier.width(8.dp))
        TopToggle(label = "OLED", on = oled, onClick = onToggleOled)
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh catalog", tint = NxeColors.emerald)
        }
    }
}

/** A small glass toggle used in the top bar (OLED horizon, and later Guide settings). */
@Composable
private fun TopToggle(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(NxeColors.glass.copy(alpha = 0.9f))
            .border(
                width = 1.dp,
                color = if (on) NxeColors.emerald else NxeColors.hairline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (on) NxeColors.emerald else NxeColors.muted,
        )
    }
}

private fun Context.nxeStartSafely(intent: Intent) {
    try {
        startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        // Nothing to open: the action simply does nothing on this device.
    }
}
