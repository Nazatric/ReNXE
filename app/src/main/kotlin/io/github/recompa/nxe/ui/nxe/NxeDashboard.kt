package io.github.recompa.nxe.ui.nxe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlin.math.abs
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import android.hardware.display.DisplayManager
import kotlin.math.roundToInt
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.recompa.nxe.R
import io.github.recompa.nxe.RecompaApplication
import io.github.recompa.nxe.ui.nxe.audio.NxeSound
import io.github.recompa.nxe.ui.nxe.deck.DeckControl
import io.github.recompa.nxe.ui.nxe.deck.TileDeckController
import io.github.recompa.nxe.ui.nxe.guide.GuideOverlay
import io.github.recompa.nxe.ui.nxe.guide.GuideTab
import io.github.recompa.nxe.ui.nxe.gamepad.GamepadBus
import io.github.recompa.nxe.ui.nxe.gamepad.GamepadHintRow
import io.github.recompa.nxe.ui.nxe.gamepad.PadHint
import io.github.recompa.nxe.ui.nxe.details.GameDetailsModal
import io.github.recompa.nxe.ui.nxe.system.NxeAboutDialog
import io.github.recompa.nxe.ui.nxe.system.NxeStorageDialog
import io.github.recompa.nxe.ui.nxe.system.SystemAction
import io.github.recompa.nxe.ui.nxe.system.guardSystemAction
import io.github.recompa.nxe.ui.nxe.toast.NxeToastHost
import io.github.recompa.nxe.ui.nxe.toast.rememberToastState
import io.github.kalasyan.recompa.data.StorageChoice
import io.github.recompa.nxe.ui.nxe.channels.ChannelStack
import io.github.recompa.nxe.ui.nxe.channels.channelSwipe
import io.github.recompa.nxe.ui.nxe.deck.DeckItem
import io.github.recompa.nxe.ui.nxe.deck.TileDeck
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val CHANNEL_TITLES = listOf(
    "My Games",
    "Game Store",
    "Favorites",
    "Downloads & Updates",
    "System",
)

/**
 * The NXE dashboard root: a luminance-verified wallpaper with the persistent curved
 * floor (full-bleed, zero cutout padding), the pegasus channel text stack, the
 * real-bounds tile deck, the pager and the store breadcrumb — everything laid out in
 * reference units scaled to the surface. Foreground pieces carry [nxeCutoutPadding]
 * so text never sits under the camera hole; backgrounds bleed edge-to-edge.
 *
 * Boot: no splash screenshot — the live dashboard fades in over the loading spinner
 * while the first installed-apps scan runs.
 */
@Composable
fun NxeDashboardScreen() {
    val vm: DashboardViewModel = viewModel()
    val data by vm.data.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val oled by vm.oledHorizon.collectAsStateWithLifecycle()
    val soundOn by vm.soundEnabled.collectAsStateWithLifecycle()
    val wallpaperIndex by vm.wallpaperIndex.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecompaApplication }
    val manager = app.installManager
    val prefs = app.prefs
    val phases by manager.phases.collectAsStateWithLifecycle()

    // Keep NxeSound's master switch in sync with the preference.
    LaunchedEffect(soundOn) { NxeSound.enabled = soundOn }

    // Coming back from the launcher / another app: refresh installs + stale catalog.
    LifecycleResumeEffect(manager) {
        manager.refresh()
        vm.refreshIfStale()
        onPauseOrDispose { }
    }

    // ---------------------------------------------------------------- state
    // Boot: no fake splash screenshot — the live dashboard fades in over it.
    val bootAlpha = remember { Animatable(0f) }
    var channel by remember { mutableIntStateOf(0) }
    var storeFilter by remember { mutableStateOf<StoreFilter?>(null) }
    var selectedGame by remember { mutableStateOf<GameEntry?>(null) }
    var systemDialog by remember { mutableStateOf<String?>(null) }
    var guideOpen by remember { mutableStateOf(false) }
    var guideTab by remember { mutableIntStateOf(1) } // default tab: Games
    val deckController = remember { TileDeckController() }
    val toast = rememberToastState()

    // Refresh completion drops any toast immediately (spec).
    LaunchedEffect(Unit) {
        vm.refreshFinished.collect { toast.dismiss() }
    }

    // High-refresh hint: on120 Hz-class panels the carousel glides at the panel
    // rate — surface it once on capable devices (achievement-style toast).
    val refreshHz = remember(context) {
        runCatching {
            val dm = context.getSystemService(DisplayManager::class.java)
            dm.displays.firstOrNull()?.refreshRate ?: 0f
        }.getOrDefault(0f)
    }
    LaunchedEffect(refreshHz) {
        if (refreshHz >= 100f) {
            toast.show("High refresh", "${refreshHz.roundToInt()} Hz panel")
        }
    }
    // Independent focus per channel: zero leakage between lists.
    var channelFocus by remember { mutableStateOf(mapOf<String, Int>()) }

    LaunchedEffect(state) {
        if (state is DashboardState.Ready && bootAlpha.value < 1f) {
            bootAlpha.animateTo(1f, tween(450, easing = EaseOutQuad))
        }
    }

    NxeTheme(oled = oled) {
        val density = LocalDensity.current
        var surfaceW by remember { mutableIntStateOf(0) }
        var surfaceH by remember { mutableIntStateOf(0) }
        val k = if (surfaceW > 0 && surfaceH > 0) {
            with(density) { NxeLayout.scale(surfaceW / this.density, surfaceH / this.density) }
        } else {
            1f
        }

        Box(
            Modifier
                .fillMaxSize()
                .onSizeChanged {
                    surfaceW = it.width
                    surfaceH = it.height
                },
        ) {
            // ------------------------------------------------- full-bleed stage
            // ZERO inset padding: the wallpaper (curved floor composited in) runs
            // behind the punch-hole camera edge to edge.
            Image(
                painter = painterResource(wallpaperRes(wallpaperIndex)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            // Foreground fades in over the spinner; gestures only once ready.
            val ready = state is DashboardState.Ready
            if (!ready) {
                Box(Modifier.fillMaxSize().zIndex(90f), contentAlignment = Alignment.Center) {
                    if (state is DashboardState.Failed) {
                        CatalogFailed(
                            newer = (state as DashboardState.Failed).newerCatalog,
                            k = k,
                            onRetry = vm::refresh,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size((52f * k).dp),
                            color = Color(0xFF7FBA00),
                            strokeWidth = (4f * k).dp,
                            trackColor = Color.White.copy(alpha = 0.18f),
                        )
                    }
                }
                return@NxeTheme
            }

            Box(
                Modifier
                    .fillMaxSize()
                    .alpha(bootAlpha.value)
                    .channelSwipe(enabled = true, onUp = {
                        val next = (channel + 1) % CHANNEL_TITLES.size
                        if (next != channel) {
                            NxeSound.play("channel_up")
                            channel = next
                            storeFilter = null
                        }
                    }, onDown = {
                        val prev = (channel - 1 + CHANNEL_TITLES.size) % CHANNEL_TITLES.size
                        if (prev != channel) {
                            NxeSound.play("channel_down")
                            channel = prev
                            storeFilter = null
                        }
                    }),
            ) {
                // ---------------------------------------------------- breadcrumb
                // Drilled Game Store group: `← All Platforms · [Group]` above the
                // channel stack (never colliding with the channel labels).
                val sf = storeFilter
                val crumb = if (channel == 1 && sf != null) {
                    when {
                        sf.id == "store:all" -> "← All Platforms · All Games"
                        sf.id == "genre:list" -> "← All Platforms · Genres"
                        sf.platform != null ->
                            "← All Platforms · ${data.platformNames[sf.platform] ?: sf.platform}"
                        sf.genre != null ->
                            "← Genres · ${sf.genre.replaceFirstChar { it.uppercase() }}"
                        else -> "← All Platforms"
                    }
                } else {
                    null
                }
                if (crumb != null) {
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .nxeCutoutPadding()
                            .offset(x = (NxeLayout.CH_LEFT * k).dp, y = (14f * k).dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.55f),
                                        Color.Black.copy(alpha = 0.25f),
                                    ),
                                ),
                                RoundedCornerShape(50),
                            )
                            .clickable {
                                storeFilter = null
                                NxeSound.play("panel_unfold")
                            }
                            .padding(horizontal = (18f * k).dp, vertical = (9f * k).dp),
                    ) {
                        Text(
                            text = crumb,
                            color = Color.White,
                            fontFamily = NxeFont,
                            fontSize = (20f * k).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // ------------------------------------- Platforms | Genres toggle
                // Unobtrusive NXE header switch (spec): Platforms = All Games +
                // console logos; Genres = one label row per genre. Never fifteen
                // price-tag tiles in the carousel.
                if (channel == 1 && (sf == null || sf.id == "genre:list")) {
                    val genresActive = sf?.id == "genre:list"
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .nxeCutoutPadding()
                            .offset(x = (-48f * k).dp, y = (16f * k).dp)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Black.copy(alpha = 0.55f),
                                    ),
                                ),
                                RoundedCornerShape(50),
                            )
                            .padding(horizontal = (10f * k).dp, vertical = (7f * k).dp),
                    ) {
                        Row {
                            StoreSeg(label = "Platforms", active = !genresActive, k = k) {
                                NxeSound.play("blade_switch")
                                storeFilter = null
                            }
                            Box(Modifier.width((14f * k).dp))
                            StoreSeg(label = "Genres", active = genresActive, k = k) {
                                NxeSound.play("blade_switch")
                                storeFilter = StoreFilter("genre:list", platform = null, genre = null)
                            }
                        }
                    }
                }

                // ------------------------------------------------- channel stack
                ChannelStack(
                    titles = CHANNEL_TITLES,
                    active = channel,
                    k = k,
                    onSwitch = { index ->
                        if (index != channel) {
                            NxeSound.play(if (index > channel) "channel_up" else "channel_down")
                            channel = index
                            storeFilter = null
                        }
                    },
                )

                // ------------------------------------------------------ tile deck
                val prefetchContext = LocalContext.current
                fun openDeckItem(item: DeckItem) {
                    when (item) {
                        is DeckItem.Game -> {
                            NxeSound.play("select")
                            selectedGame = item.entry
                        }
                        is DeckItem.Update -> {
                            NxeSound.play("select")
                            selectedGame = item.update.entry
                        }
                        is DeckItem.Download -> {
                            NxeSound.play("select")
                            selectedGame = item.entry
                        }
                        is DeckItem.Folder -> when {
                            item.id == "store:all" || item.id.startsWith("platform:") -> {
                                storeFilter = if (item.id == "store:all") {
                                    StoreFilter("store:all", platform = null, genre = null)
                                } else {
                                    StoreFilter(
                                        item.id,
                                        platform = item.id.removePrefix("platform:"),
                                        genre = null,
                                    )
                                }
                                NxeSound.play("panel_unfold")
                            }
                            item.id == "update_all" -> guardSystemAction(
                                "Update All",
                                { name -> toast.show("$name failed", "Nothing was changed") },
                            ) {
                                manager.updateAll(data.updates.map { it.entry.port })
                                toast.show("Updating all", "${data.updates.size} games")
                            }
                            else -> NxeSound.play("select")
                        }
                        is DeckItem.Setting -> {
                            NxeSound.play("select")
                            when (SystemAction.resolve(item.id)) {
                                SystemAction.Audio -> guardSystemAction(
                                    "Audio",
                                    { name -> toast.show("$name failed", "Nothing was changed") },
                                ) { vm.setSoundEnabled(!soundOn) }
                                SystemAction.Display -> guardSystemAction(
                                    "OLED Horizon",
                                    { name -> toast.show("$name failed", "Nothing was changed") },
                                ) { vm.setOledHorizon(!oled) }
                                SystemAction.Wallpaper -> guardSystemAction(
                                    "Wallpaper",
                                    { name -> toast.show("$name failed", "Nothing was changed") },
                                ) {
                                    val next = (wallpaperIndex + 1) % WALLPAPER_COUNT
                                    vm.setWallpaperIndex(next)
                                    toast.show("Wallpaper", "${next + 1} of $WALLPAPER_COUNT")
                                }
                                SystemAction.Refresh -> guardSystemAction(
                                    "Refresh Catalog",
                                    { name -> toast.show("$name failed", "Nothing was changed") },
                                ) {
                                    toast.show("Refreshing catalog", "Checking Recompa for updates")
                                    vm.refresh()
                                }
                                SystemAction.Storage, SystemAction.About ->
                                    systemDialog = item.id
                                null -> Unit
                            }
                        }
                        is DeckItem.Empty -> Unit
                    }
                }

                val deckItems = deckItemsFor(
                    channel = channel,
                    data = data,
                    storeFilter = storeFilter,
                    phases = phases,
                    soundOn = soundOn,
                    oled = oled,
                    downloadStorage = prefs.downloadStorage.collectAsStateWithLifecycle().value,
                    wallpaper = wallpaperIndex,
                )
                val channelKey = "ch$channel"
                var deckFocus by remember(channelKey) { mutableIntStateOf(channelFocus[channelKey] ?: 0) }
                TileDeck(
                    items = deckItems,
                    k = k,
                    deckId = channelKey,
                    onOpen = { item -> openDeckItem(item) },
                    onControl = { item, control ->
                        when (control) {
                            DeckControl.PAUSE -> manager.pause(item.portId)
                            DeckControl.RESUME -> manager.resume(item.portId)
                            DeckControl.CANCEL -> manager.cancelDownload(item.portId)
                        }
                    },
                    onFocusChange = { index ->
                        deckFocus = index
                        channelFocus = channelFocus + (channelKey to index)
                    },
                    controller = deckController,
                    gesturesEnabled = selectedGame == null && systemDialog == null && !guideOpen,
                    initialFocus = channelFocus[channelKey] ?: 0,
                )

                // Proactive cover prefetch: the EIGHT covers ahead of the focus and
                // the FOUR behind decode into Coil's cache before the swipe lands.
                LaunchedEffect(deckItems, deckFocus) {
                    if (deckItems.isEmpty()) return@LaunchedEffect
                    val at = deckFocus.coerceIn(0, deckItems.lastIndex)
                    for (i in (at - 4)..(at + 8)) {
                        val item = deckItems.getOrNull(i) ?: continue
                        val chain = when (item) {
                            is DeckItem.Game -> item.entry.coverUrls
                            is DeckItem.Update -> item.update.entry.coverUrls
                            is DeckItem.Download -> item.entry.coverUrls
                            else -> continue
                        }
                        if (chain.isNotEmpty()) prefetchCovers(prefetchContext, chain)
                    }
                }

                // Empty-channel hint — an NXE spinner state already passed above,
                // so here the channel-specific copy shows.
                if (deckItems.isEmpty()) {
                    Text(
                        text = emptyHint(channel, storeFilter),
                        color = Color.White.copy(alpha = 0.85f),
                        fontFamily = NxeFont,
                        fontSize = (26f * k).sp,
                        modifier = Modifier
                            .offset(x = (NxeLayout.DECK_LEFT * k).dp, y = ((NxeLayout.TILE_CENTER - 20f) * k).dp),
                    )
                }

                // ---------------------------------------------------------- pager
                Text(
                    text = if (deckItems.isEmpty()) {
                        "0 of 0"
                    } else {
                        // Clamped: a stale focus from another channel can never show
                        // "8 of 3" while the new deck settles.
                        val shown = deckFocus.coerceIn(0, deckItems.lastIndex)
                        "${shown + 1} of ${deckItems.size}"
                    },
                    color = Color.White,
                    fontFamily = NxeFont,
                    fontSize = (24f * k).sp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .nxeCutoutPadding()
                        .offset(x = (NxeLayout.PAGER_LEFT * k).dp, y = (-NxeLayout.PAGER_BOTTOM * k).dp),
                )
            }

            // ---------------------------------------------------------- overlays
            selectedGame?.let { entry ->
                val favorite = data.favorites.any { it.port.id == entry.port.id }
                GameDetailsModal(
                    entry = entry,
                    favorite = favorite,
                    k = k,
                    toast = toast,
                    onFavorite = { vm.toggleFavorite(entry.port.id) },
                    onClose = { selectedGame = null },
                )
            }
            // Focused System dialogs: only when user input is actually needed.
            systemDialog?.let { which ->
                when (which) {
                    "storage" -> NxeStorageDialog(
                        k = k,
                        current = prefs.downloadStorage.collectAsStateWithLifecycle().value,
                        onSelect = { choice ->
                            guardSystemAction("Download Storage", { name ->
                                toast.show("$name failed", "Nothing was changed")
                            }) { prefs.setDownloadStorage(choice) }
                            systemDialog = null
                        },
                        onClose = { systemDialog = null },
                    )
                    else -> NxeAboutDialog(k = k, onClose = { systemDialog = null })
                }
            }

            // ------------------------------------------------------------- guide
            // Right-edge leftward sweep opens the Guide (the deck keeps every
            // other horizontal drag).
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width((26f * k).dp)
                    .fillMaxHeight()
                    .pointerInput(guideOpen, selectedGame, systemDialog) {
                        if (guideOpen || selectedGame != null || systemDialog != null) {
                            return@pointerInput
                        }
                        val edgePx = 48f * density.density
                        var startX = 0f
                        var claimed = false
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: continue
                                when {
                                    change.changedToDown() && !change.isConsumed -> {
                                        startX = change.position.x
                                        claimed = startX >= size.width - edgePx
                                    }
                                    claimed && change.pressed -> {
                                        val dx = change.position.x - startX
                                        val dy = change.position.y -
                                            change.previousPosition.y
                                        if (dx < -48f * density.density && abs(dy) < abs(dx)) {
                                            guideOpen = true
                                            change.consume()
                                            claimed = false
                                        } else if (
                                            dx > 8f * density.density || abs(dy) > 1.6f * abs(dx)
                                        ) {
                                            claimed = false
                                        }
                                    }
                                }
                            }
                        }
                    },
            )

            // The glowing Xbox Orb (bottom-right, 52dp+): one tap opens the Guide.
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .nxeCutoutPadding()
                    .offset(x = (-40f * k).dp, y = (-56f * k).dp)
                    .size((72f * k).dp)
                    .zIndex(70f)
                    .clip(RoundedCornerShape(50))
                    .clickable {
                        NxeSound.play("select")
                        guideOpen = true
                    },
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(io.github.recompa.nxe.R.drawable.nxe_orb),
                    contentDescription = "Guide",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            GuideOverlay(
                open = guideOpen,
                k = k,
                data = data,
                phases = phases,
                portLabel = { id -> manager.label(id) },
                soundOn = soundOn,
                oled = oled,
                wallpaper = wallpaperIndex,
                onWallpaper = {
                    guardSystemAction("Wallpaper", { name ->
                        toast.show("$name failed", "Nothing was changed")
                    }) {
                        val next = (wallpaperIndex + 1) % WALLPAPER_COUNT
                        vm.setWallpaperIndex(next)
                        toast.show("Wallpaper", "${next + 1} of $WALLPAPER_COUNT")
                    }
                },
                onSystem = { which ->
                    guideOpen = false
                    systemDialog = which
                },
                onDeckControl = { portId, control ->
                    when (control) {
                        DeckControl.PAUSE -> manager.pause(portId)
                        DeckControl.RESUME -> manager.resume(portId)
                        DeckControl.CANCEL -> manager.cancelDownload(portId)
                    }
                },
                onUpdateAll = {
                    guardSystemAction("Update All", { name ->
                        toast.show("$name failed", "Nothing was changed")
                    }) {
                        manager.updateAll(data.updates.map { it.entry.port })
                        toast.show("Updating all", "${data.updates.size} games")
                    }
                },
                tab = guideTab,
                onTabChange = { guideTab = it },
                onToggleSound = {
                    guardSystemAction("Audio", { name ->
                        toast.show("$name failed", "Nothing was changed")
                    }) { vm.setSoundEnabled(!soundOn) }
                },
                onToggleOled = {
                    guardSystemAction("OLED Horizon", { name ->
                        toast.show("$name failed", "Nothing was changed")
                    }) { vm.setOledHorizon(!oled) }
                },
                onRefresh = {
                    guardSystemAction("Refresh Catalog", { name ->
                        toast.show("$name failed", "Nothing was changed")
                    }) {
                        toast.show("Refreshing catalog", "Checking Recompa for updates")
                        vm.refresh()
                    }
                },
                onOpenGame = { entry ->
                    guideOpen = false
                    selectedGame = entry
                },
                onClose = { guideOpen = false },
            )

            // Gamepad glyph prompts (hidden in touch mode until a pad is used).
            val gamepadActive by GamepadBus.active
            if (gamepadActive) {
                GamepadHintRow(
                    hints = listOf(
                        PadHint("A", "Select"),
                        PadHint("B", "Back"),
                        PadHint("X", "Pin"),
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .nxeCutoutPadding()
                        .offset(x = (NxeLayout.ACTIONS_INSET * k).dp, y = (-46f * k).dp)
                        .zIndex(75f),
                )
            }

            // Achievement-style toast: above every overlay.
            NxeToastHost(state = toast, scale = k, modifier = Modifier.zIndex(96f))
        }
    }

    // System back / B closes the topmost layer (Guide first, then details,
    // dialogs, and finally the store drill-down).
    fun goBack() = when {
        guideOpen -> guideOpen = false
        selectedGame != null -> selectedGame = null
        systemDialog != null -> systemDialog = null
        storeFilter != null -> storeFilter = null
        channel != 0 -> {
            NxeSound.play("channel_down")
            channel = 0
        }
        else -> Unit
    }
    BackHandler(
        enabled = guideOpen || selectedGame != null || systemDialog != null || storeFilter != null,
    ) { goBack() }

    // Gamepad: D-pad/L1/R1/A/B/Start route through one handler; glyph prompts
    // appear only after a physical pad button (GamepadBus.active), so touch mode
    // never shows A/B/X/Y letters.
    LaunchedEffect(Unit) {
        GamepadBus.handler = { keyCode, repeat ->
            when {
                GamepadBus.isDpadLeft(keyCode) && !repeat -> {
                    deckController.nudgeBy(-1); true
                }
                GamepadBus.isDpadRight(keyCode) && !repeat -> {
                    deckController.nudgeBy(1); true
                }
                GamepadBus.isDpadUp(keyCode) && !repeat -> {
                    val next = (channel + 1) % CHANNEL_TITLES.size
                    NxeSound.play("channel_up"); channel = next; storeFilter = null; true
                }
                GamepadBus.isDpadDown(keyCode) && !repeat -> {
                    val prev = (channel - 1 + CHANNEL_TITLES.size) % CHANNEL_TITLES.size
                    NxeSound.play("channel_down"); channel = prev; storeFilter = null; true
                }
                keyCode == GamepadBus.BUTTON_START && !repeat -> {
                    guideOpen = !guideOpen; true
                }
                keyCode == GamepadBus.BUTTON_L1 && guideOpen && !repeat -> {
                    guideTab = (guideTab - 1).coerceAtLeast(0); true
                }
                keyCode == GamepadBus.BUTTON_R1 && guideOpen && !repeat -> {
                    guideTab = (guideTab + 1).coerceAtMost(GuideTab.entries.lastIndex); true
                }
                keyCode == GamepadBus.BUTTON_B && !repeat -> {
                    goBack(); true
                }
                else -> false
            }
        }
    }
}

/** One half of the Platforms | Genres header switch: a concise NXE text pill. */
@Composable
private fun StoreSeg(label: String, active: Boolean, k: Float, onClick: () -> Unit) {
    Text(
        text = label,
        color = if (active) Color.White else Color.White.copy(alpha = 0.55f),
        fontFamily = NxeFont,
        fontSize = (19f * k).sp,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        style = androidx.compose.ui.text.TextStyle(
            shadow = if (active) {
                androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = androidx.compose.ui.geometry.Offset(1f, 2f),
                    blurRadius = 4f,
                )
            } else {
                null
            },
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = (14f * k).dp, vertical = (4f * k).dp),
    )
}

/** Catalog failure overlay with a real retry. */
@Composable
private fun CatalogFailed(newer: Boolean, k: Float, onRetry: () -> Unit) {
    val palette = NxeColors.palette
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(95f),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((14f * k).dp),
        ) {
            Text(
                text = if (newer) {
                    "The catalog format is newer than this build."
                } else {
                    "Couldn't reach the Recompa catalog."
                },
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (26f * k).sp,
                maxLines = 3,
            )
            Text(
                text = "Installed games and downloads keep working offline.",
                color = palette.textDim,
                fontFamily = FontFamily.SansSerif,
                fontSize = (18f * k).sp,
            )
            NxeButton(label = "Retry", onClick = onRetry, k = k)
        }
    }
}
