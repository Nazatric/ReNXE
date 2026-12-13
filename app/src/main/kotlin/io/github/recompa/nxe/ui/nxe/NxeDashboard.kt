package io.github.recompa.nxe.ui.nxe

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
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
                        sf.platform != null ->
                            "← All Platforms · ${data.platformNames[sf.platform] ?: sf.platform}"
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
                    onOpen = { item ->
                        when (item) {
                            is DeckItem.Folder -> {
                                // Drill into All Games / a platform group / updates.
                                storeFilter = if (item.id == "store:all") {
                                    StoreFilter("store:all", platform = null, genre = null)
                                } else if (item.id.startsWith("platform:")) {
                                    StoreFilter(item.id, platform = item.id.removePrefix("platform:"), genre = null)
                                } else {
                                    storeFilter // update_all: M4 wires the action
                                }
                                NxeSound.play("panel_unfold")
                            }
                            else -> NxeSound.play("select")
                        }
                    },
                    onFocusChange = { index ->
                        deckFocus = index
                        channelFocus = channelFocus + (channelKey to index)
                    },
                    initialFocus = channelFocus[channelKey] ?: 0,
                )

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
        }
    }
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
