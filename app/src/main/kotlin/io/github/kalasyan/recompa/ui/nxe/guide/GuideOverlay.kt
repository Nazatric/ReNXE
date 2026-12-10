package io.github.kalasyan.recompa.ui.nxe.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInQuad
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.draw.paint
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import io.github.kalasyan.recompa.ui.nxe.NxeCoverImage
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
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
 * The REAL Xbox 360 Guide blade — built from extracted console chrome, never from
 * flat boxes:
 *
 *  - the shell is dashx360's authentic `StatePngs/games-blades.png` frame (glossy
 *    silver blade edges, transparent centre) with benderthemes'
 *    `guide-blade-overlay-edge-{left,right}` stacked side blades peeking behind it,
 *    which slide on every page flip;
 *  - the metallic header carries the glowing Xbox orb (dashx360 `nxe_orb`), the
 *    FULL current page title (never truncated), the live clock and a clean Close;
 *  - the page switcher is `◀ Search · My Games · Downloads · Quick Settings ▶`
 *    with the active tab wearing the real `button-tab-focus` white pill;
 *  - menu rows are the real `guide-panel1` silver-grey bars and the real
 *    `guide-panel1-focus` dark bar with the glossy green selection border;
 *  - `imePadding` keeps Search clear of the keyboard, pages slide/fade between
 *    tabs, and closing runs the full fade + snap so no ghost blade is ever left
 *    over the dashboard.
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
    var focus by remember { mutableIntStateOf(GuideTab.entries.size / 2) }
    var pageDir by remember { mutableIntStateOf(1) }

    val groupAlpha = remember { Animatable(0f) }
    val groupScale = remember { Animatable(0.8f) }
    val pageT = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    fun goto(index: Int) {
        if (index == focus || index !in GuideTab.entries.indices) return
        pageDir = if (index > focus) 1 else -1
        focus = index
        NxeSound.playBladeSwitch()
        scope.launch {
            pageT.snapTo(0f)
            pageT.animateTo(1f, tween(240, easing = EaseOutQuad))
        }
    }

    LaunchedEffect(open) {
        if (open) {
            NxeSound.play("hud_open")
            groupAlpha.snapTo(0f)
            groupScale.snapTo(0.8f)
            pageT.snapTo(1f)
            groupAlpha.animateTo(1f, tween(200, easing = EaseOutQuad))
            groupScale.animateTo(1f, tween(200, easing = EaseOutBack))
        } else {
            if (groupAlpha.value > 0f) NxeSound.play("hud_close")
            groupAlpha.animateTo(0f, tween(200, easing = EaseInQuad))
            // Snap to fully hidden: a lingering alpha was the "ghost Guide stuck
            // over My Games" defect.
            groupAlpha.snapTo(0f)
            groupScale.snapTo(0.8f)
            pageT.snapTo(1f)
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
            // The blade group keeps the real frame's16:9 proportions so the
            // extracted chrome is never distorted.
            val groupW = minOf(maxWidth.value * 0.78f, maxHeight.value * 0.90f * 16f / 9f)
            val groupH = groupW * 9f / 16f
            // dp-per-ref-unit so the page internals keep their authored sizes.
            val gk: Float = groupH / NxeLayout.GUIDE_H
            Box(
                Modifier
                    .width(groupW.dp)
                    .height(groupH.dp)
                    .graphicsLayer {
                        scaleX = groupScale.value
                        scaleY = groupScale.value
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    },
            ) {
                // ---- stacked side blades peeking behind the shell, sliding on flip
                val peek = (1f - pageT.value) * pageDir
                Image(
                    painter = painterResource(R.drawable.nxe_guide_edge_l),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .offset(x = (-groupW * 0.045f - peek * 8f).dp)
                        .width((groupW * 0.17f).dp)
                        .height(groupH.dp)
                        .alpha(0.92f),
                )
                Image(
                    painter = painterResource(R.drawable.nxe_guide_edge_r),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (groupW * 0.045f + peek * 8f).dp)
                        .width((groupW * 0.17f).dp)
                        .height(groupH.dp)
                        .alpha(0.92f),
                )

                // ---- the real dashx360 blades frame: silver L/R edges, open centre
                Image(
                    painter = painterResource(R.drawable.nxe_blades_frame),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )

                // ---- opaque black panel base (the console's own guide-black is a
                // solid black fill) so the dashboard never bleeds through the blade.
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .width((groupW * 0.74f).dp)
                        .height(groupH.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0C0F12), Color(0xFF050607)),
                            ),
                        ),
                )

                // ---- content column inside the frame's transparent centre
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .width((groupW * 0.72f).dp)
                        .height((groupH * 0.92f).dp),
                ) {
                    GuideHeader(
                        k = gk,
                        focus = focus,
                        onSelectTab = ::goto,
                        onClose = onClose,
                    )
                    // Real divider strip under the header.
                    Image(
                        painter = painterResource(R.drawable.nxe_divider),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((3f * gk).dp),
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .imePadding()
                            .pointerInput(focus) {
                                detectHorizontalDragGestures { _, dx ->
                                    when {
                                        dx < -60f -> goto(focus + 1)
                                        dx > 60f -> goto(focus - 1)
                                    }
                                }
                            },
                    ) {
                        // Page slides + fades in the swipe direction.
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val t = pageT.value
                                    translationX = (1f - t) * pageDir * 48f * density
                                    alpha = 0.35f + 0.65f * t
                                },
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
                }
            }
        }
    }
}

// ------------------------------------------------------------------- header

/**
 * Metallic glossy header: glowing Xbox orb + FULL current page title on the left,
 * live clock + clean Close on the right, then the real-tab-pill page switcher
 * `◀ Search · My Games · Downloads · Quick Settings ▶` underneath.
 */
@Composable
private fun GuideHeader(
    k: Float,
    focus: Int,
    onSelectTab: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val tab = GuideTab.entries[focus]
    Box(
        Modifier
            .fillMaxWidth()
            .height((82f * k).dp)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF4A535B), Color(0xFF2C333A), Color(0xFF1E242A)),
                ),
            ),
    ) {
        // Glossy top sheen on the metal band.
        Box(
            Modifier
                .fillMaxWidth()
                .height((26f * k).dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                    ),
                ),
        )
        // Bottom hairline of the band.
        Box(
            Modifier
                .fillMaxWidth()
                .height((1f * k).dp)
                .align(Alignment.BottomCenter)
                .background(Color.White.copy(alpha = 0.25f)),
        )

        Column(Modifier.fillMaxSize()) {
            // Row 1: orb + current page title + clock + Close.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((46f * k).dp)
                    .padding(horizontal = (12f * k).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(R.drawable.nxe_orb),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size((34f * k).dp),
                )
                Text(
                    text = tab.label,
                    color = Color.White,
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = (18f * k).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = (10f * k).dp),
                )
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
                    fontSize = (14f * k).sp,
                    maxLines = 1,
                    modifier = Modifier.padding(start = (8f * k).dp),
                )
                Box(
                    Modifier
                        .padding(start = (10f * k).dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .border((1f * k).dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(50))
                        .clickable {
                            NxeSound.play("back")
                            onClose()
                        }
                        .padding(horizontal = (12f * k).dp, vertical = (4f * k).dp),
                ) {
                    Text(
                        text = "Close",
                        color = Color.White,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = (13f * k).sp,
                        maxLines = 1,
                    )
                }
            }
            // Row 2: the page switcher — ◀ four FULL tab labels ▶, active one wearing
            // the real button-tab-focus white pill (dark text on it).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((34f * k).dp)
                    .padding(horizontal = (10f * k).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GuideArrow(k, "◀") { onSelectTab(focus - 1) }
                GuideTab.entries.forEachIndexed { index, entry ->
                    val active = index == focus
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = (3f * k).dp)
                            .height((26f * k).dp)
                            .clip(RoundedCornerShape((13f * k).dp))
                            .let { base ->
                                if (active) {
                                    base.background(
                                        // Real MC360 focused-tab pill (white with a
                                        // soft grey rim) behind dark label text.
                                        Color.White,
                                    )
                                } else {
                                    base
                                }
                            }
                            .clickable { onSelectTab(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (active) {
                            Image(
                                painter = painterResource(R.drawable.nxe_tab_focus),
                                contentDescription = null,
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        Text(
                            text = entry.label,
                            color = if (active) Color(0xFF101418) else Color(0xFFC7D3DD),
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            fontSize = (12.5f * k).sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                GuideArrow(k, "▶") { onSelectTab(focus + 1) }
            }
        }
    }
}

@Composable
private fun GuideArrow(k: Float, glyph: String, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(horizontal = (2f * k).dp)
            .size((24f * k).dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                NxeSound.play("select")
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = glyph,
            color = Color(0xFFE8EEF2),
            fontFamily = FontFamily.SansSerif,
            fontSize = (14f * k).sp,
        )
    }
}

// --------------------------------------------------------------------- pages

/**
 * A menu row in the REAL guide chrome: `guide-panel1` silver-grey bar normally,
 * `guide-panel1-focus` dark bar with the glossy green selection border when
 * selected — the authentic MC360 focus treatment, never a flat Compose box.
 */
@Composable
private fun PageRow(
    k: Float,
    label: String,
    sub: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height((40f * k).dp)
            .clip(RoundedCornerShape((4f * k).dp))
            // The REAL MC360 row art, stretched to the row: `guide-panel1` grey bar
            // normally; `guide-panel1-focus` dark bar + double green selection
            // border when selected.
            .paint(
                painterResource(
                    if (selected) R.drawable.nxe_row_focus else R.drawable.nxe_row,
                ),
                contentScale = ContentScale.FillBounds,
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
            color = if (selected) Color.White else Color(0xFF101418),
            fontFamily = FontFamily.SansSerif,
            fontSize = (17f * k).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (sub != null) {
            Text(
                text = sub,
                color = if (selected) Color.White else Color(0xFF2B3238),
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
            contentScale = ContentScale.Crop,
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
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = (8f * k).dp, vertical = (6f * k).dp),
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
