package io.github.kalasyan.recompa.ui.nxe.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInQuad
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.NxeCoverImage
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.deck.DeckControl
import io.github.kalasyan.recompa.ui.nxe.nxeCutoutPadding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class GuideTab(val label: String) {
    SEARCH("Search"),
    RECENT("My Games"),
    DOWNLOADS("Downloads"),
    SETTINGS("Quick Settings"),
}

/**
 * The Xbox 360 Guide blade, modeled on dashx360's OpenTray + thedev0ps'
 * NXE chrome: one large crisp modal (74% x 82% of the cutout-safe area, never
 * edge-to-edge), a glossy silver-slate header carrying evenly spaced tab pills
 * with the clock and ✕ at the far right, and bright `#FFFFFF`/`#E8EEF2` copy on
 * `#1A2128`/`#222B34` panels — never dark-grey-on-dark-grey. Every tab is
 * populated and scrollable; Search filters the whole catalog live with cover
 * thumbnails, My Games launches installed titles in one tap, Downloads drives
 * pause/resume/cancel, and Quick Settings reaches every system dialog.
 */
@Composable
fun GuideOverlay(
    open: Boolean,
    k: Float,
    data: DashboardData,
    phases: Map<String, InstallPhase>,
    portLabel: (String) -> String,
    soundOn: Boolean,
    oled: Boolean,
    wallpaper: Int,
    onWallpaper: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onRefresh: () -> Unit,
    onSystem: (String) -> Unit,
    onDeckControl: (String, DeckControl) -> Unit,
    onOpenGame: (GameEntry) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = NxeColors.palette
    var focus by remember { mutableIntStateOf(GuideTab.entries.size / 2) }

    val groupAlpha = remember { Animatable(0f) }
    val groupScale = remember { Animatable(0.8f) }
    LaunchedEffect(open) {
        if (open) {
            NxeSound.play("hud_open")
            groupAlpha.snapTo(0f)
            groupScale.snapTo(0.8f)
            groupAlpha.animateTo(1f, tween(200, easing = EaseOutQuad))
            groupScale.animateTo(1f, tween(200, easing = EaseOutBack))
        } else {
            if (groupAlpha.value > 0f) NxeSound.play("hud_close")
            groupAlpha.animateTo(0f, tween(200, easing = EaseInQuad))
        }
    }
    val visible = open || groupAlpha.value > 0.01f

    Box(
        modifier = modifier
            .fillMaxSize()
            .zIndex(80f)
            .alpha(groupAlpha.value)
            .background(Color.Black.copy(alpha = 0.72f))
            .let { base ->
                if (open) {
                    base.pointerInput(Unit) { detectTapGestures(onTap = { onClose() }) }
                } else {
                    base
                }
            },
    ) {
        if (!visible) return@Box
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .nxeCutoutPadding(),
            contentAlignment = Alignment.Center,
        ) {
            // The modal fills 74% x 82% of the cutout-safe area, in NxeLayout ref
            // units, so every page offset inside it stays consistent at any size.
            val gk: Float = minOf(
                maxWidth.value * 0.74f / NxeLayout.GUIDE_W,
                maxHeight.value * 0.82f / NxeLayout.GUIDE_H,
            )
            Box(
                Modifier
                    .width((NxeLayout.GUIDE_W * gk).dp)
                    .height((NxeLayout.GUIDE_H * gk).dp)
                    .graphicsLayer {
                        scaleX = groupScale.value
                        scaleY = groupScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    },
            ) {
                GuidePageBackground(gk)
                Column(Modifier.fillMaxSize()) {
                    GuideHeader(
                        k = gk,
                        focus = focus,
                        onSelectTab = { index ->
                            if (index != focus) {
                                NxeSound.playBladeSwitch()
                                focus = index
                            }
                        },
                        onClose = onClose,
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .imePadding(),
                    ) {
                        when (GuideTab.entries[focus]) {
                            GuideTab.SEARCH -> SearchPage(gk, data, onOpenGame)
                            GuideTab.RECENT -> RecentPage(gk, data, onOpenGame)
                            GuideTab.DOWNLOADS -> DownloadsPage(
                                gk, data, phases, portLabel, onDeckControl, onOpenGame,
                            )
                            GuideTab.SETTINGS -> SettingsPage(
                                k = gk,
                                soundOn = soundOn,
                                oled = oled,
                                wallpaper = wallpaper,
                                onWallpaper = onWallpaper,
                                onToggleSound = onToggleSound,
                                onToggleOled = onToggleOled,
                                onRefresh = onRefresh,
                                onSystem = onSystem,
                            )
                        }
                    }
                }
                // Glowing green focus rail around the active page.
                Box(
                    Modifier
                        .fillMaxSize()
                        .border(
                            width = (3f * gk).dp,
                            brush = Brush.verticalGradient(
                                listOf(palette.emerald.copy(alpha = 0.95f), palette.emerald.copy(alpha = 0.35f)),
                            ),
                            shape = RoundedCornerShape((6f * gk).dp),
                        ),
                )
            }
        }
    }
}

private fun absD(d: Int): Int = if (d < 0) -d else d

/**
 * The blade face: glossy translucent dark-silver Compose chrome — vertical steel
 * gradient, a top sheen band and a hairline bevel.
 */
@Composable
private fun GuidePageBackground(k: Float) {
    val shape = RoundedCornerShape((6f * k).dp)
    Box(
        Modifier
            .fillMaxSize()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF3E454B), Color(0xFF272C31), Color(0xFF1A1E22)),
                ),
            )
            .border((1.2f * k).dp, Color.White.copy(alpha = 0.16f), shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height((NxeLayout.GUIDE_H * k * 0.30f).dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.13f), Color.Transparent),
                    ),
                ),
        )
    }
}

/**
 * The modal's single header chrome: an evenly spaced row of tab pills (the active
 * one filled emerald with a glow), the live clock and the ✕ close at the far right
 * — nothing overlaps, nothing collides with the clock.
 */
@Composable
private fun GuideHeader(
    k: Float,
    focus: Int,
    onSelectTab: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val palette = NxeColors.palette
    // Glossy silver-slate header band with a bottom hairline.
    Box(
        Modifier
            .fillMaxWidth()
            .height((44f * k).dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF464E55), Color(0xFF2B3238), Color(0xFF23292E)),
                ),
            )
    ) {
        // Bottom hairline (drawn, not Modifier.border — same look, no overload risk).
        Box(
            Modifier
                .fillMaxWidth()
                .height((1f * k).dp)
                .align(Alignment.BottomCenter)
                .background(Color.White.copy(alpha = 0.22f)),
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = (12f * k).dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GuideTab.entries.forEachIndexed { index, tab ->
                val selected = index == focus
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = (4f * k).dp)
                        .clip(RoundedCornerShape((5f * k).dp))
                        .background(
                            if (selected) {
                                Brush.verticalGradient(
                                    listOf(palette.selectGreen, palette.selectGreenDeep),
                                )
                            } else {
                                Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                            },
                        )
                        .then(
                            if (selected) {
                                Modifier.shadow(
                                    elevation = (8f * k).dp,
                                    shape = RoundedCornerShape((5f * k).dp),
                                    ambientColor = Color(0xFF7FBA00),
                                    spotColor = Color(0xFF7FBA00),
                                )
                            } else {
                                Modifier.border(
                                    (1f * k).dp,
                                    Color.White.copy(alpha = 0.22f),
                                    RoundedCornerShape((5f * k).dp),
                                )
                            },
                        )
                        .clickable { onSelectTab(index) }
                        .padding(vertical = (5f * k).dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = if (selected) Color.White else Color(0xFFE8EEF2),
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (14f * k).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            shadow = androidx.compose.ui.graphics.Shadow(
                                color = Color.Black.copy(alpha = 0.5f),
                                blurRadius = 2.5f * k,
                            ),
                        ),
                    )
                }
            }
            val clock = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
            var now by remember { mutableStateOf(Date()) }
            LaunchedEffect(Unit) {
                while (true) {
                    now = Date()
                    delay(1000)
                }
            }
            Text(
                text = clock.format(now),
                color = Color(0xFFE8EEF2),
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
                maxLines = 1,
                modifier = Modifier.padding(start = (10f * k).dp),
            )
            Box(
                Modifier
                    .padding(start = (10f * k).dp)
                    .size((26f * k).dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable {
                        NxeSound.play("back")
                        onClose()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "\u2715",
                    color = Color.White,
                    fontSize = (14f * k).sp,
                    fontFamily = FontFamily.SansSerif,
                )
            }
        }
    }
}

// --------------------------------------------------------------------- pages

@Composable
private fun PageRow(
    k: Float,
    label: String,
    sub: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val palette = NxeColors.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height((40f * k).dp)
            .clip(RoundedCornerShape((6f * k).dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(palette.selectGreen, palette.selectGreenDeep))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF222B34), Color(0xFF1D242B)))
                },
            )
            .clickable {
                NxeSound.play("select")
                onClick()
            }
            .padding(horizontal = (12f * k).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else Color(0xFFE8EEF2),
            fontFamily = FontFamily.SansSerif,
            fontSize = (17f * k).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (sub != null) {
            Text(
                text = sub,
                color = if (selected) Color.White else Color(0xFFB8C7D4),
                fontFamily = FontFamily.SansSerif,
                fontSize = (14f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = (8f * k).dp),
            )
        }
    }
}

/** A catalog row with its cover thumbnail — Search and My Games. */
@Composable
private fun CoverRow(
    k: Float,
    entry: GameEntry,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val palette = NxeColors.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height((58f * k).dp)
            .clip(RoundedCornerShape((6f * k).dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF222B34), Color(0xFF1D242B))))
            .clickable {
                NxeSound.play("select")
                onClick()
            }
            .padding(horizontal = (8f * k).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NxeCoverImage(
            urls = entry.coverUrls,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(width = (34f * k).dp, height = (46f * k).dp)
                .clip(RoundedCornerShape((3f * k).dp))
                .background(palette.black),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0xFF2E4A0A)),
            )
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = (10f * k).dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = entry.port.game,
                color = Color.White,
                fontFamily = FontFamily.SansSerif,
                fontSize = (16f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = entry.platformName,
                color = Color(0xFF8CE000),
                fontFamily = FontFamily.SansSerif,
                fontSize = (12f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailing?.invoke()
    }
}

@Composable
private fun PageColumn(k: Float, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .offset(x = (23f * k).dp, y = (10f * k).dp)
            .width(((NxeLayout.GUIDE_W - 46f) * k).dp)
            .height(((NxeLayout.GUIDE_H - 56f) * k).dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy((5f * k).dp),
    ) {
        content()
    }
}

@Composable
private fun SearchPage(k: Float, data: DashboardData, onOpenGame: (GameEntry) -> Unit) {
    val palette = NxeColors.palette
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    // Live filter over the WHOLE catalog (~894 games), not a canned five.
    val results = remember(query, data.all) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = query.trim().lowercase()
            data.all.filter {
                it.port.game.lowercase().contains(q) ||
                    it.platformName.lowercase().contains(q)
            }.take(200)
        }
    }
    PageColumn(k) {
        Box(
            Modifier
                .fillMaxWidth()
                .height((42f * k).dp)
                .clip(RoundedCornerShape((7f * k).dp))
                .background(Color(0xFF1A2128))
                .border((1f * k).dp, Color(0xFF2E3843), RoundedCornerShape((7f * k).dp))
                .clickable {
                    NxeSound.play("vk_focus")
                    focusRequester.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = (12f * k).dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(
                    color = Color.White,
                    fontFamily = FontFamily.SansSerif,
                    fontSize = (16f * k).sp,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.selectGreen),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search the catalog\u2026",
                                color = Color(0xFF9FB2C2),
                                fontFamily = FontFamily.SansSerif,
                                fontSize = (16f * k).sp,
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (results.isEmpty()) {
            Text(
                text = if (query.isBlank()) {
                    "Type to find a game."
                } else {
                    "No matches."
                },
                color = Color(0xFFB8C7D4),
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
                modifier = Modifier.padding(top = (6f * k).dp),
            )
        }
        results.forEach { entry ->
            CoverRow(k, entry) { onOpenGame(entry) }
        }
    }
}

@Composable
private fun RecentPage(k: Float, data: DashboardData, onOpenGame: (GameEntry) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    PageColumn(k) {
        if (data.myGames.isEmpty()) {
            Text(
                text = "Installed games appear here.",
                color = Color(0xFFB8C7D4),
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
            )
        }
        data.myGames.forEach { entry ->
            CoverRow(
                k = k,
                entry = entry,
                trailing = {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color(0xFF81B03D), Color(0xFF5D8A1F)),
                                ),
                            )
                            .clickable {
                                NxeSound.play("select")
                                // One-tap Play: straight to the installed build.
                                val app = context.applicationContext as RecompaApplication
                                val fork = app.installManager.installedFork(entry.port) ?: return@clickable
                                app.installManager.launchIntent(entry.port, fork)?.let { intent ->
                                    scope.launch {
                                        runCatching { context.startActivity(intent) }
                                    }
                                }
                            }
                            .padding(horizontal = (12f * k).dp, vertical = (5f * k).dp),
                    ) {
                        Text(
                            text = "Play",
                            color = Color.White,
                            fontFamily = FontFamily.SansSerif,
                            fontSize = (13f * k).sp,
                        )
                    }
                },
            ) { onOpenGame(entry) }
        }
    }
}

@Composable
private fun DownloadsPage(
    k: Float,
    data: DashboardData,
    phases: Map<String, InstallPhase>,
    portLabel: (String) -> String,
    onDeckControl: (String, DeckControl) -> Unit,
    onOpenGame: (GameEntry) -> Unit,
) {
    val active = remember(phases) {
        phases.filterValues { it !is InstallPhase.Idle }.entries.sortedBy { it.key }
    }
    PageColumn(k) {
        if (active.isEmpty() && data.updates.isEmpty()) {
            Text(
                text = "Everything is up to date.",
                color = Color(0xFFB8C7D4),
                fontFamily = FontFamily.SansSerif,
                fontSize = (15f * k).sp,
            )
        }
        active.forEach { (portId, phase) ->
            DownloadRow(k, portLabel(portId), phase) { control ->
                onDeckControl(portId, control)
            }
        }
        data.updates.take(3).forEach { update ->
            PageRow(k, update.entry.port.game, update.newTag, selected = false) {
                onOpenGame(update.entry)
            }
        }
    }
}

/** One live download: name, progress bar, % and Pause/Resume/Cancel pills. */
@Composable
private fun DownloadRow(
    k: Float,
    label: String,
    phase: InstallPhase,
    onControl: (DeckControl) -> Unit,
) {
    val progress = (phase as? InstallPhase.Downloading)?.progress
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape((6f * k).dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF222B34), Color(0xFF1D242B))))
            .padding(horizontal = (10f * k).dp, vertical = (7f * k).dp),
        verticalArrangement = Arrangement.spacedBy((5f * k).dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = Color(0xFFE8EEF2),
                fontFamily = FontFamily.SansSerif,
                fontSize = (16f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = when {
                    progress != null -> "${(progress * 100).toInt()}%"
                    phase is InstallPhase.Paused -> "Paused"
                    else -> "\u2026"
                },
                color = Color(0xFF8CE000),
                fontFamily = FontFamily.SansSerif,
                fontSize = (13f * k).sp,
            )
        }
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height((4f * k).dp),
                color = Color(0xFF7FBA00),
                trackColor = Color(0xFF39434D),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy((8f * k).dp)) {
            when (phase) {
                is InstallPhase.Paused -> GuideMiniPill(k, "Resume") { onControl(DeckControl.RESUME) }
                else -> GuideMiniPill(k, "Pause") { onControl(DeckControl.PAUSE) }
            }
            GuideMiniPill(k, "Cancel") { onControl(DeckControl.CANCEL) }
        }
    }
}

@Composable
private fun GuideMiniPill(k: Float, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .border((1f * k).dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(50))
            .clickable {
                NxeSound.play("select")
                onClick()
            }
            .padding(horizontal = (12f * k).dp, vertical = (4f * k).dp),
    ) {
        Text(
            text = label,
            color = Color.White,
            fontFamily = FontFamily.SansSerif,
            fontSize = (13f * k).sp,
        )
    }
}

@Composable
private fun SettingsPage(
    k: Float,
    soundOn: Boolean,
    oled: Boolean,
    wallpaper: Int,
    onWallpaper: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onRefresh: () -> Unit,
    onSystem: (String) -> Unit,
) {
    PageColumn(k) {
        PageRow(k, "Sound", if (soundOn) "On" else "Off", selected = soundOn, onClick = onToggleSound)
        PageRow(
            k,
            "OLED Horizon",
            if (oled) "On" else "Off",
            selected = false,
            onClick = onToggleOled,
        )
        PageRow(k, "Wallpaper", "$wallpaper of 10", selected = false, onClick = onWallpaper)
        PageRow(k, "Refresh catalog", null, selected = false, onClick = onRefresh)
        PageRow(k, "Download storage", null, selected = false) { onSystem("storage") }
        PageRow(k, "About / Credits", null, selected = false) { onSystem("about") }
    }
}
