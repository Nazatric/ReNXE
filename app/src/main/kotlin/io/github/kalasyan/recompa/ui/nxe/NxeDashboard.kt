package io.github.kalasyan.recompa.ui.nxe

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.kalasyan.recompa.BuildConfig
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.data.StorageChoice
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import kotlin.math.abs
import io.github.kalasyan.recompa.ui.nxe.channels.ChannelStack
import io.github.kalasyan.recompa.ui.nxe.channels.channelSwipe
import io.github.kalasyan.recompa.ui.nxe.deck.DeckControl
import io.github.kalasyan.recompa.ui.nxe.deck.DeckItem
import io.github.kalasyan.recompa.ui.nxe.deck.TileDeck
import io.github.kalasyan.recompa.ui.nxe.deck.TileDeckController
import io.github.kalasyan.recompa.ui.nxe.details.GameDetailsModal
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadBus
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import io.github.kalasyan.recompa.ui.nxe.guide.GuideOverlay
import io.github.kalasyan.recompa.ui.nxe.system.NxeAboutDialog
import io.github.kalasyan.recompa.ui.nxe.system.NxeStorageDialog
import io.github.kalasyan.recompa.ui.nxe.system.SystemAction
import io.github.kalasyan.recompa.ui.nxe.system.guardSystemAction
import io.github.kalasyan.recompa.ui.nxe.system.storageLabel
import io.github.kalasyan.recompa.ui.nxe.toast.NxeToastHost
import io.github.kalasyan.recompa.ui.nxe.toast.rememberToastState

private val CHANNEL_TITLES = listOf(
    "My Games",
    "Game Store",
    "Favorites",
    "Downloads & Updates",
    "System",
)

/** A filter inside the Game Store channel (platform/genre folders, NXE-style). */
internal data class StoreFilter(val id: String, val platform: String?, val genre: String?)

/**
 * The NXE dashboard root: the green sky + reflective floor, the pegasus channel stack,
 * the tile deck, the pager and action legends, the orb button, and the Guide /
 * Game Details / focused System dialogs — all laid out in reference units scaled to
 * the full surface. Backgrounds bleed edge-to-edge behind the punch-hole camera
 * (zero insets); only foreground overlays carry [nxeCutoutPadding] so text never
 * sits under the hole.
 */
@Composable
fun NxeDashboardScreen() {
    val vm: DashboardViewModel = viewModel()
    val data by vm.data.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val oled by vm.oledHorizon.collectAsStateWithLifecycle()
    val soundOn by vm.soundEnabled.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RecompaApplication }
    val manager = app.installManager
    val prefs = app.prefs
    val phases by manager.phases.collectAsStateWithLifecycle()
    val downloadStorage by prefs.downloadStorage.collectAsStateWithLifecycle()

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
    var booted by remember { mutableStateOf(false) }
    var channel by remember { mutableIntStateOf(0) }
    var storeFilter by remember { mutableStateOf<StoreFilter?>(null) }
    var selectedGame by remember { mutableStateOf<GameEntry?>(null) }
    var systemDialog by remember { mutableStateOf<String?>(null) }
    var guideOpen by remember { mutableStateOf(false) }
    //0 = the NPE green stage, 1-9 = OrthoDad38/NXE's nine wallpapers.
    var wallpaper by rememberSaveable { mutableIntStateOf(0) }
    var deckFocus by remember { mutableIntStateOf(0) }
    // Each channel keeps its own last-focused tile; restored clamped on entry.
    var channelFocus by remember { mutableStateOf(mapOf<String, Int>()) }
    val toast = rememberToastState()
    val deckController = remember { TileDeckController() }

    // The "Refreshing catalog" toast dies the moment the refresh settles
    // (refreshFinished fires on every outcome) instead of lingering.
    var refreshToastPending by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.refreshFinished.collect {
            if (refreshToastPending) {
                refreshToastPending = false
                toast.dismiss()
            }
        }
    }

    fun goBack() {
        when {
            selectedGame != null -> selectedGame = null
            systemDialog != null -> systemDialog = null
            guideOpen -> guideOpen = false
            storeFilter != null -> {
                storeFilter = null
                NxeSound.play("unfold")
            }
        }
    }

    fun switchChannel(delta: Int) {
        val count = CHANNEL_TITLES.size
        val next = ((channel + delta) % count + count) % count
        // Channel state is independent: leaving the Game Store drops its group filter
        // so nothing (list, empty text, pager count) leaks into other channels.
        if (next != channel && channel == 1) storeFilter = null
        channel = next
        NxeSound.play(if (delta > 0) "channel_up" else "channel_down")
    }

    fun openDeckItem(item: DeckItem) {
        when (item) {
            is DeckItem.Game -> selectedGame = item.entry
            is DeckItem.Update -> selectedGame = item.update.entry
            is DeckItem.Download -> selectedGame = item.entry
            is DeckItem.Folder -> when {
                item.id == "store:all" -> {
                    storeFilter = StoreFilter("store:all", null, null)
                    NxeSound.play("unfold")
                }
                item.id == "update_all" -> {
                    manager.updateAll(data.all.map { it.port })
                    toast.show("Updating all", "${data.updates.size} games")
                }
                item.id.startsWith("platform:") -> {
                    val platform = item.id.removePrefix("platform:")
                    storeFilter = StoreFilter(item.id, platform, null)
                    NxeSound.play("unfold")
                }
                item.id.startsWith("genre:") -> {
                    val genre = item.id.removePrefix("genre:")
                    storeFilter = StoreFilter(item.id, null, genre)
                    NxeSound.play("unfold")
                }
            }
            is DeckItem.Setting -> {
                // Every System action runs behind an exception boundary: a failing
                // prefs write / PackageManager query / toast surfaces as a toast,
                // never as a process death.
                guardSystemAction(item.label, { name ->
                    toast.show("$name failed", "Nothing was changed")
                }) {
                    when (SystemAction.resolve(item.id)) {
                        SystemAction.Audio -> {
                            if (!soundOn) NxeSound.enabled = true
                            NxeSound.play("select")
                            vm.setSoundEnabled(!soundOn)
                        }
                        SystemAction.Display -> {
                            NxeSound.play("select")
                            vm.setOledHorizon(!oled)
                        }
                        SystemAction.Wallpaper -> {
                            NxeSound.play("select")
                            wallpaper = (wallpaper + 1) % 10
                            toast.show("Wallpaper", "Style $wallpaper of 10")
                        }
                        SystemAction.Refresh -> {
                            NxeSound.play("select")
                            toast.show("Refreshing catalog", "Checking Recompa for updates")
                            refreshToastPending = true
                            vm.refresh()
                        }
                        // Only the two actions that need input open a focused dialog.
                        SystemAction.Storage -> systemDialog = "storage"
                        SystemAction.About -> systemDialog = "about"
                        else -> Unit
                    }
                }
            }
            is DeckItem.Empty -> Unit
        }
    }

    fun onDeckControl(item: DeckItem.Download, control: DeckControl) {
        when (control) {
            DeckControl.PAUSE -> manager.pause(item.portId)
            DeckControl.RESUME -> manager.resume(item.portId)
            DeckControl.CANCEL -> manager.cancelDownload(item.portId)
        }
    }

    val deckItems = remember(
        data, channel, storeFilter, phases, soundOn, oled, downloadStorage, wallpaper,
    ) {
        deckItemsFor(
            channel, data, storeFilter, phases,
            soundOn = soundOn, oled = oled, downloadStorage = downloadStorage,
            wallpaper = wallpaper,
        )
    }

    // Warm the four covers ahead of the focus and the two behind into Coil's
    // memory cache, so swiping never shows the green fallback mid-slide.
    val prefetchContext = LocalContext.current
    LaunchedEffect(deckItems, deckFocus) {
        if (deckItems.isEmpty()) return@LaunchedEffect
        val at = deckFocus.coerceIn(0, deckItems.lastIndex)
        val upcoming = ((at + 1)..(at + 4)) + (maxOf(0, at - 2) until at)
        upcoming.forEach { i ->
            val item = deckItems.getOrNull(i) ?: return@forEach
            val chain = when (item) {
                is DeckItem.Game -> item.entry.coverUrls
                is DeckItem.Update -> item.update.entry.coverUrls
                is DeckItem.Download -> item.entry.coverUrls
                else -> return@forEach
            }
            if (chain.isNotEmpty()) prefetchCovers(prefetchContext, chain)
        }
    }
    val deckId = "ch$channel:${storeFilter?.id}"

    // Latest-state closures for the gamepad handler.
    val currentGoBack by rememberUpdatedState<() -> Unit> { goBack() }
    val currentSwitch by rememberUpdatedState<(Int) -> Unit> { delta -> switchChannel(delta) }
    val currentOpenDeck by rememberUpdatedState<(DeckItem) -> Unit> { item -> openDeckItem(item) }
    val currentDeckItems by rememberUpdatedState(deckItems)
    val currentDeckFocus by rememberUpdatedState(deckFocus)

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
                    currentSwitch(1); true
                }
                GamepadBus.isDpadDown(keyCode) && !repeat -> {
                    currentSwitch(-1); true
                }
                keyCode == GamepadBus.BUTTON_START && !repeat -> {
                    guideOpen = !guideOpen; true
                }
                keyCode == GamepadBus.BUTTON_B && !repeat -> {
                    currentGoBack(); true
                }
                keyCode == GamepadBus.BUTTON_A && !repeat -> {
                    val list = currentDeckItems
                    val item = list.getOrNull(
                        currentDeckFocus.coerceIn(0, list.lastIndex.coerceAtLeast(0)),
                    )
                    if (item != null) currentOpenDeck(item)
                    true
                }
                else -> false
            }
        }
    }

    LaunchedEffect(Unit) {
        bootAlpha.animateTo(1f, tween(450, easing = EaseOutQuad))
        booted = true
    }

    // --------------------------------------------------------------- layout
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
            // Live-UI boot fade: no baked screenshot, just the dashboard coming up.
            .then(
                if (booted) {
                    Modifier
                } else {
                    Modifier.graphicsLayer { alpha = bootAlpha.value }
                },
            )
            .background(Color.Black)
            .onSizeChanged {
                surfaceW = it.width
                surfaceH = it.height
            },
    ) {
        // ---------------------------------------------------------- background
        if (oled) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        } else {
            Image(
                painter = painterResource(wallpaperRes(wallpaper)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // --------------------------------------------- gestures + main content
        Box(
            Modifier
                .fillMaxSize()
                .channelSwipe(
                    enabled = selectedGame == null && systemDialog == null && !guideOpen,
                    onUp = { switchChannel(1) },
                    onDown = { switchChannel(-1) },
                ),
        ) {
            // -------------------------------------------------- channel stack
            ChannelStack(
                titles = CHANNEL_TITLES,
                active = channel,
                k = k,
                modifier = Modifier.nxeCutoutPadding(),
                onSwitch = { index ->
                    val count = CHANNEL_TITLES.size
                    var delta = (index - channel + count) % count
                    if (delta > count / 2) delta -= count
                    if (delta != 0) switchChannel(delta)
                },
            )

            // ------------------------------------------- store breadcrumb pill
            // Exits a group: replaces the old index-0 "All Groups/back" disc tile,
            // so inside a group index 0 is the first real game.
            if (channel == 1 && storeFilter != null) {
                val groupPlatform = storeFilter?.platform
                val groupGenre = storeFilter?.genre
                val crumb = when {
                    groupPlatform != null -> {
                        val name = data.platformNames[groupPlatform] ?: groupPlatform
                        "← All Platforms · $name"
                    }
                    groupGenre != null -> {
                        "← All Genres · " + groupGenre.replaceFirstChar { it.uppercase() }
                    }
                    else -> "← All Games · All Platforms"
                }
                Box(
                    Modifier
                        // Top-RIGHT: the channel stack owns the top-left, the orb
                        // owns the bottom-right — the pill never collides with the
                        // faded channel titles again.
                        .align(Alignment.TopEnd)
                        .nxeCutoutPadding()
                        .offset(x = (-NxeLayout.CH_LEFT * k).dp, y = (18f * k).dp)
                        .zIndex(65f)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.55f))
                        .border(
                            width = (1.5f * k).dp,
                            color = Color.White.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(50),
                        )
                        .clickable {
                            storeFilter = null
                            NxeSound.play("unfold")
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

            // ------------------------------------------------------- tile deck
            val channelKey = "ch$channel"
            TileDeck(
                items = deckItems,
                k = k,
                deckId = deckId,
                onOpen = { openDeckItem(it) },
                onFocusChange = { index ->
                    deckFocus = index
                    channelFocus = channelFocus + (channelKey to index)
                },
                onControl = { item, control -> onDeckControl(item, control) },
                controller = deckController,
                gesturesEnabled = selectedGame == null && systemDialog == null && !guideOpen,
                initialFocus = channelFocus[channelKey] ?: 0,
            )

            // Empty-channel hint — while the first scan runs, an NXE spinner instead
            // of a premature "No installed games yet" flash.
            if (deckItems.isEmpty()) {
                if (state is DashboardState.Loading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .offset(x = (NxeLayout.DECK_LEFT * k).dp, y = ((NxeLayout.TILE_CENTER - 30f) * k).dp)
                            .size((52f * k).dp),
                        color = Color(0xFF7FBA00),
                        strokeWidth = (4f * k).dp,
                        trackColor = Color.White.copy(alpha = 0.18f),
                    )
                } else {
                    Text(
                        text = emptyHint(channel, storeFilter),
                        color = Color.White.copy(alpha = 0.85f),
                        fontFamily = NxeFont,
                        fontSize = (26f * k).sp,
                        modifier = Modifier
                            .offset(x = (NxeLayout.DECK_LEFT * k).dp, y = ((NxeLayout.TILE_CENTER - 20f) * k).dp),
                    )
                }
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

            // ---------------------------------------------------- actions bar
            GamepadHintRow(
                hints = listOf(PadHint("A", "Select"), PadHint("B", "Back"), PadHint("X", "Pin")),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .nxeCutoutPadding()
                    .offset(x = (NxeLayout.ACTIONS_INSET * k).dp, y = (-34f * k).dp),
            )

            // ------------------------------------------------------ orb button
            // Composed after the deck/channel stack: for equal z it dispatches taps
            // first, so the orb always opens the Guide (its `select` cue) and the
            // deck's arbiter skips the already-consumed up.
            OrbButton(
                modifier = Modifier.align(Alignment.BottomEnd).nxeCutoutPadding(),
                k = k,
                onClick = { guideOpen = true },
            )

            // Right-edge swipe opens the Guide — a thin strip above the deck, so the
            // deck keeps every other touch.
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .width((26f * k).dp)
                    .fillMaxHeight()
                    .pointerInput(selectedGame, systemDialog, guideOpen) {
                        if (selectedGame != null || systemDialog != null || guideOpen) return@pointerInput
                        // Only a deliberate leftward sweep that STARTS on the far edge
                        // opens the Guide; every other horizontal drag stays with the deck
                        // (never consumed here), so tiles never jump or die mid-swipe.
                        val edgePx = 48f * density.density
                        var startX = 0f
                        var startY = 0f
                        var claimed = false
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull() ?: continue
                                when {
                                    change.changedToDown() && !change.isConsumed -> {
                                        startX = change.position.x
                                        startY = change.position.y
                                        claimed = startX >= size.width - edgePx
                                    }
                                    claimed && change.pressed -> {
                                        val dx = change.position.x - startX
                                        val dy = change.position.y - startY
                                        if (dx < -48f * density.density && abs(dy) < abs(dx)) {
                                            guideOpen = true
                                            change.consume()
                                            claimed = false
                                        } else if (dx > 8f * density.density || abs(dy) > 1.6f * abs(dx)) {
                                            claimed = false // not an edge sweep; hand it back
                                        }
                                    }
                                }
                            }
                        }
                    },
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
        // Focused NXE dialogs: only when user input is actually needed.
        systemDialog?.let { which ->
            when (which) {
                "storage" -> NxeStorageDialog(
                    k = k,
                    current = downloadStorage,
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
        GuideOverlay(
            open = guideOpen,
            k = k,
            data = data,
            phases = phases,
            portLabel = { id -> manager.label(id) },
            soundOn = soundOn,
            oled = oled,
            wallpaper = wallpaper,
            onWallpaper = {
                guardSystemAction("Wallpaper", { name ->
                    toast.show("$name failed", "Nothing was changed")
                }) { wallpaper = (wallpaper + 1) % 10 }
            },
            onSystem = { which ->
                // The Guide's scrim would sit over the dialog — close it first.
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
            onToggleSound = {
                guardSystemAction("Audio", { name -> toast.show("$name failed", "Nothing was changed") }) {
                    vm.setSoundEnabled(!soundOn)
                }
            },
            onToggleOled = {
                guardSystemAction("OLED Horizon", { name -> toast.show("$name failed", "Nothing was changed") }) {
                    vm.setOledHorizon(!oled)
                }
            },
            onRefresh = {
                guardSystemAction("Refresh Catalog", { name -> toast.show("$name failed", "Nothing was changed") }) {
                    vm.refresh()
                }
            },
            onOpenGame = { entry ->
                guideOpen = false
                selectedGame = entry
            },
            onClose = { guideOpen = false },
        )

        // Toast sits above every overlay.
        NxeToastHost(state = toast, scale = k, modifier = Modifier.zIndex(96f))

        // Catalog failure: a real retry path (no stubs).
        if (state is DashboardState.Failed) {
            CatalogFailed(
                newer = (state as DashboardState.Failed).newerCatalog,
                k = k,
                onRetry = { vm.refresh() },
            )
        }
    }

    // System back closes the topmost layer.
    BackHandler(
        enabled = selectedGame != null || systemDialog != null || guideOpen || storeFilter != null,
    ) { goBack() }
}

internal fun deckItemsFor(
    channel: Int,
    data: DashboardData,
    storeFilter: StoreFilter?,
    phases: Map<String, InstallPhase>,
    soundOn: Boolean = true,
    oled: Boolean = false,
    downloadStorage: StorageChoice = StorageChoice.INTERNAL,
    wallpaper: Int = 0,
): List<DeckItem> = when (channel) {
    0 -> data.myGames.map { DeckItem.Game(it) }
    1 -> {
        if (storeFilter == null) {
            val folders = mutableListOf<DeckItem.Folder>()
            folders += DeckItem.Folder(
                id = "store:all",
                label = "All Games",
                sub = "${data.all.size} games",
                // The real MC360 gamepad glyph (benderthemes icon-games) — never
                // a wordmark spelled out inside the icon.
                iconRes = R.drawable.nxe_allgames,
                accent = true,
            )
            data.all.groupingBy { it.port.originalPlatform }.eachCount()
                .entries.sortedBy { it.key }
                .forEach { (platformId, count) ->
                    folders += DeckItem.Folder(
                        id = "platform:$platformId",
                        label = data.platformNames[platformId] ?: platformId,
                        sub = "$count games",
                        iconRes = platformIconFor(platformId),
                    )
                }
            data.genreCounts.forEach { (genre, count) ->
                folders += DeckItem.Folder(
                    id = "genre:$genre",
                    label = genre.replaceFirstChar { it.uppercase() },
                    sub = "$count games",
                    // Distinct glyph per genre — never one price tag repeated.
                    iconRes = genreIconFor(genre),
                )
            }
            folders
        } else {
            // No synthetic "back" tile: index 0 is the first real game of the group.
            // (The `← All Platforms · Group` breadcrumb pill above the channels exits.)
            // "All Games" maps the FULL catalog directly — no filter, no cap of any
            // kind; the deck itself is windowed by TileDeck, so 894 games stay894.
            val group = if (storeFilter.id == "store:all") {
                data.all
            } else {
                data.all.filter { entry ->
                    (storeFilter.platform == null ||
                        entry.port.originalPlatform == storeFilter.platform) &&
                        (storeFilter.genre == null ||
                            entry.port.genres.contains(storeFilter.genre))
                }
            }
            group.map { DeckItem.Game(it) }
        }
    }
    2 -> data.favorites.map { DeckItem.Game(it) }
    3 -> {
        val active = phases.filterValues { it !is InstallPhase.Idle }
            .entries.sortedBy { it.key }
        val downloads = active.mapNotNull { (portId, phase) ->
            val entry = data.all.firstOrNull { it.port.id == portId } ?: return@mapNotNull null
            DeckItem.Download(entry = entry, portId = portId, phase = phase)
        }
        val updates = data.updates.map { DeckItem.Update(it) }
        buildList {
            if (data.updates.isNotEmpty()) {
                add(
                    DeckItem.Folder(
                        id = "update_all",
                        label = "Update All",
                        sub = "${data.updates.size} ready",
                        iconRes = R.drawable.nxe_update,
                        accent = true,
                    ),
                )
            }
            addAll(downloads)
            addAll(updates)
        }
    }
    // Every System tile carries live state (or an action cue) right on the face.
    else -> listOf(
        DeckItem.Setting("audio", "Audio", if (soundOn) "On" else "Off", R.drawable.nxe_sys_audio),
        DeckItem.Setting(
            "storage", "Download Storage", storageLabel(downloadStorage), R.drawable.nxe_sys_storage,
        ),
        DeckItem.Setting(
            "display", "OLED Horizon", if (oled) "On" else "Off", R.drawable.nxe_sys_display,
        ),
        DeckItem.Setting(
            "wallpaper", "Wallpaper", "$wallpaper of 10", R.drawable.nxe_themes,
        ),
        DeckItem.Setting(
            "refresh", "Refresh Catalog", "Check now", R.drawable.nxe_sys_refresh,
        ),
        DeckItem.Setting(
            "about", "About / Credits", BuildConfig.VERSION_NAME, R.drawable.nxe_sys_about,
        ),
    )
}

/**
 * Crisp vector glyph per platform family for the Game Store's group tiles — no more
 * blurry white-gamepad squares. Unknown ids fall back to the generic gamepad, and the
 * platform's real name always ships as the tile's label.
 */
internal fun platformIconFor(platformId: String): Int {
    // Real console logos from anthonycaccese/art-book-next-es-de (SVG -> vector
    // drawables). Exact ids first, then family prefixes, then the real `ports` mark.
    val id = platformId.lowercase()
    EXACT_LOGOS[id]?.let { return it }
    return when {
        id.startsWith("ps") -> R.drawable.logo_psx          // any newer PlayStation
        id.startsWith("xbox") -> R.drawable.logo_xbox
        else -> R.drawable.logo_ports                       // the real `ports` mark
    }
}

/** Distinct white glyph per genre id; the price-tag `logo_genre` is only the
 *  fallback for ids the catalog invents later. */
internal fun genreIconFor(genre: String): Int =
    GENRE_ICONS[genre] ?: R.drawable.logo_genre

private val GENRE_ICONS: Map<String, Int> = mapOf(
    "action" to R.drawable.logo_genre_action,
    "adventure" to R.drawable.logo_genre_adventure,
    "platform" to R.drawable.logo_genre_platform,
    "shooter" to R.drawable.logo_genre_shooter,
    "rpg" to R.drawable.logo_genre_rpg,
    "fighting" to R.drawable.logo_genre_fighting,
    "racing" to R.drawable.logo_genre_racing,
    "sports" to R.drawable.logo_genre_sports,
    "strategy" to R.drawable.logo_genre_strategy,
    "simulation" to R.drawable.logo_genre_simulation,
    "puzzle" to R.drawable.logo_genre_puzzle,
    "horror" to R.drawable.logo_genre_horror,
    "arcade" to R.drawable.logo_genre_arcade,
    "music" to R.drawable.logo_genre_music,
)

/** Exact platform id -> art-book logo drawable. */
private val EXACT_LOGOS: Map<String, Int> = mapOf(
    "nes" to R.drawable.logo_nes, "snes" to R.drawable.logo_snes,
    "sfc" to R.drawable.logo_sfc, "famicom" to R.drawable.logo_famicom,
    "n64" to R.drawable.logo_n64, "gc" to R.drawable.logo_gc,
    "gamecube" to R.drawable.logo_gc, "wii" to R.drawable.logo_wii,
    "wiiu" to R.drawable.logo_wiiu, "switch" to R.drawable.logo_switch,
    "switch2" to R.drawable.logo_switch, "gb" to R.drawable.logo_gb,
    "gbc" to R.drawable.logo_gbc, "gba" to R.drawable.logo_gba,
    "nds" to R.drawable.logo_nds, "ds" to R.drawable.logo_nds,
    "3ds" to R.drawable.logo_n3ds, "n3ds" to R.drawable.logo_n3ds,
    "virtual" to R.drawable.logo_virtualboy, "virtualboy" to R.drawable.logo_virtualboy,
    "ps1" to R.drawable.logo_psx, "psx" to R.drawable.logo_psx,
    "ps2" to R.drawable.logo_ps2, "ps3" to R.drawable.logo_ps3,
    "ps4" to R.drawable.logo_ps4, "ps5" to R.drawable.logo_psx,
    "psp" to R.drawable.logo_psp, "psvita" to R.drawable.logo_psvita,
    "xbox" to R.drawable.logo_xbox, "xbox360" to R.drawable.logo_xbox360,
    "dc" to R.drawable.logo_dreamcast, "dreamcast" to R.drawable.logo_dreamcast,
    "saturn" to R.drawable.logo_saturn, "genesis" to R.drawable.logo_megadrive,
    "megadrive" to R.drawable.logo_megadrive, "scd" to R.drawable.logo_segacd,
    "segacd" to R.drawable.logo_segacd, "32x" to R.drawable.logo_sega32x,
    "mastersystem" to R.drawable.logo_mastersystem, "gamegear" to R.drawable.logo_gamegear,
    "pc" to R.drawable.logo_pc, "win" to R.drawable.logo_windows,
    "windows" to R.drawable.logo_windows, "dos" to R.drawable.logo_dos,
    "mac" to R.drawable.logo_macintosh, "macos" to R.drawable.logo_macintosh,
    "linux" to R.drawable.logo_desktop, "steam" to R.drawable.logo_steam,
    "epic" to R.drawable.logo_epic,
    "arcade" to R.drawable.logo_arcade, "mame" to R.drawable.logo_mame,
    "fbneo" to R.drawable.logo_fbneo, "fba" to R.drawable.logo_fba,
    "neogeo" to R.drawable.logo_neogeo, "cp" to R.drawable.logo_cps1,
    "cps" to R.drawable.logo_cps1, "cps1" to R.drawable.logo_cps1,
    "3do" to R.drawable.logo_3do, "jag" to R.drawable.logo_atarijaguar,
    "jaguar" to R.drawable.logo_atarijaguar, "atari" to R.drawable.logo_atari2600,
    "cdi" to R.drawable.logo_cdimono1, "odyssey" to R.drawable.logo_odyssey2,
    "odyssey2" to R.drawable.logo_odyssey2, "channelf" to R.drawable.logo_channelf,
    "amiga" to R.drawable.logo_amiga, "tg16" to R.drawable.logo_tg16,
    "pcengine" to R.drawable.logo_pcengine, "wonderswan" to R.drawable.logo_wonderswan,
    "ngpc" to R.drawable.logo_ngpc, "pico8" to R.drawable.logo_pico8,
    // Neo Geo Pocket Color under every id the live catalog has ever used —
    // never the generic `logo_ports` fallback.
    "ngp" to R.drawable.logo_ngpc, "neogeopocket" to R.drawable.logo_ngpc,
    "neogeopocketcolor" to R.drawable.logo_ngpc, "neo_geo_pocket" to R.drawable.logo_ngpc,
    "zxspectrum" to R.drawable.logo_zxspectrum, "msx" to R.drawable.logo_msx,
    "c64" to R.drawable.logo_c64, "apple2" to R.drawable.logo_apple2,
    "scummvm" to R.drawable.logo_scummvm,
    "other" to R.drawable.logo_ports, "unknown" to R.drawable.logo_ports,
)

/** The NXE background for a wallpaper slot: 0 is the NPE stage, 1-9 OrthoDad's set. */
internal fun wallpaperRes(index: Int): Int = when (index) {
    1 -> R.drawable.nxe_wall_1
    2 -> R.drawable.nxe_wall_2
    3 -> R.drawable.nxe_wall_3
    4 -> R.drawable.nxe_wall_4
    5 -> R.drawable.nxe_wall_5
    6 -> R.drawable.nxe_wall_6
    7 -> R.drawable.nxe_wall_7
    8 -> R.drawable.nxe_wall_8
    9 -> R.drawable.nxe_wall_9
    else -> R.drawable.nxe_bg
}

/**
 * Per-channel empty states: a group filter only ever affects the Game Store, so a
 * stale filter can no longer stamp "No games in this group." onto other channels.
 */
internal fun emptyHint(channel: Int, filter: StoreFilter?): String = when {
    channel == 1 && filter != null -> "No games in this group."
    channel == 0 -> "No installed games yet — grab some from the Game Store."
    channel == 1 -> "The Game Store is empty."
    channel == 2 -> "Pin games to Favorites from their details page."
    channel == 3 -> "All games are up to date."
    else -> "Nothing here yet."
}

/** The Xbox orb bottom-right — one tap opens the Guide. */
@Composable
private fun OrbButton(modifier: Modifier, k: Float, onClick: () -> Unit) {
    Box(
        modifier
            .offset(x = (-40f * k).dp, y = (-56f * k).dp)
            .size((72f * k).dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                NxeSound.play("select")
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.nxe_orb),
            contentDescription = "Guide",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** Catalog failure overlay with a real retry. */
@Composable
private fun CatalogFailed(newer: Boolean, k: Float, onRetry: () -> Unit) {
    val palette = NxeColors.palette
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(95f)
            .background(Color.Black.copy(alpha = 0.82f)),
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
