package io.github.kalasyan.recompa.ui.nxe.guide

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInQuad
import androidx.compose.animation.core.EaseOutBack
import androidx.compose.animation.core.EaseOutQuad
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/** The four Guide tabs, in the order the reference blade lays them out. */
enum class GuideTab(val label: String) {
    SEARCH("Search"),
    RECENT("My Games"),
    DOWNLOADS("Downloads"),
    SETTINGS("Quick Settings"),
}

/**
 * The Xbox 360 Guide blade, dashx360-inspired but drawn entirely in Compose: crisp
 * glossy dark-silver chrome (no stretched 9-patch PNGs), side-by-side 542×315 blade
 * pages peeking ±40px from the focused one with y-scale `0.96^distance`, the group
 * popping in from scale 0.8 (EaseOutBack) while the inner row unfolds from scaleX 0.5
 * a beat later, `hud_open` / `hud_close` cues, a chip strip of crisp tabs in the
 * focused panel's header, the clock ticking top-right, and the A/B action legends.
 *
 * The four tabs: Search, My Games, Downloads, Quick Settings. Opening lands on the
 * middle tab — `Floor(BladeCount / 2)`, like the reference.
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
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onRefresh: () -> Unit,
    onOpenGame: (GameEntry) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = NxeColors.palette
    var focus by remember { mutableIntStateOf(GuideTab.entries.size / 2) }

    val groupAlpha = remember { Animatable(0f) }
    val groupScale = remember { Animatable(0.8f) }
    val innerScaleX = remember { Animatable(0.5f) }
    LaunchedEffect(open) {
        if (open) {
            NxeSound.play("hud_open")
            groupAlpha.snapTo(0f)
            groupScale.snapTo(0.8f)
            innerScaleX.snapTo(0.5f)
            groupAlpha.animateTo(1f, tween(200, easing = EaseOutQuad))
            groupScale.animateTo(1f, tween(200, easing = EaseOutBack))
            innerScaleX.animateTo(1f, tween(200, delayMillis = 200, easing = EaseOutQuad))
        } else {
            if (groupAlpha.value > 0f) NxeSound.play("hud_close")
            innerScaleX.animateTo(0.5f, tween(200, easing = EaseInQuad))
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
        // The group sits centre-left, like the reference blade.
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(x = (-80f * k).dp)
                .graphicsLayer {
                    scaleX = groupScale.value
                    scaleY = groupScale.value
                },
        ) {
            // Focused page + its neighbours, side by side with a40px peek.
            GuideTab.entries.forEach { tab ->
                val d = tab.ordinal - focus
                if (absD(d) > 2) return@forEach
                val targetX = NxeLayout.guideOffset(absD(d)) * if (d < 0) -1 else 1
                val pageX by animateFloatAsState(targetX, tween(300, easing = EaseOutQuad), label = "guideX")
                val targetScale = NxeLayout.guideScale(absD(d))
                val pageScale by animateFloatAsState(targetScale, tween(300, easing = EaseOutQuad), label = "guideS")
                Box(
                    Modifier
                        .offset(x = (pageX * k).dp)
                        .width((NxeLayout.GUIDE_W * k).dp)
                        .height((NxeLayout.GUIDE_H * k).dp)
                        .zIndex(20f - absD(d))
                        .graphicsLayer {
                            scaleX = innerScaleX.value
                            scaleY = pageScale
                            transformOrigin = TransformOrigin(0.5f, 0.5f)
                        }
                        .let { base ->
                            if (d != 0) {
                                base.clickable {
                                    NxeSound.playBladeSwitch()
                                    focus = tab.ordinal
                                }
                            } else {
                                base
                            }
                        },
                ) {
                    GuidePageBackground(k)
                    when (tab) {
                        GuideTab.SEARCH -> SearchPage(k, data, onOpenGame)
                        GuideTab.RECENT -> RecentPage(k, data, onOpenGame)
                        GuideTab.DOWNLOADS -> DownloadsPage(k, data, phases, portLabel, onOpenGame)
                        GuideTab.SETTINGS -> SettingsPage(
                            k = k,
                            soundOn = soundOn,
                            oled = oled,
                            onToggleSound = onToggleSound,
                            onToggleOled = onToggleOled,
                            onRefresh = onRefresh,
                        )
                    }
                }
            }

            // The focused panel: title, clock, A/B legends — the reference's FocusedPanel.
            // No pointer input here: taps fall through to the page content underneath.
            Box(
                Modifier
                    .width((NxeLayout.GUIDE_W * k).dp)
                    .height((NxeLayout.GUIDE_H * k).dp)
                    .zIndex(30f),
            ) {
                GuideFocusChrome(
                    k = k,
                    focus = focus,
                    onSelectTab = { index -> focus = index },
                    onClose = onClose,
                )
            }
        }
    }
}

private fun absD(d: Int): Int = if (d < 0) -d else d

/**
 * The blade face: glossy translucent dark-silver Compose chrome — vertical steel
 * gradient, a top sheen band and a hairline bevel. Replaces the old stretched
 * `nxe_blade_grey` PNG, which smeared into a blurry grey box at blade size.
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
 * The focused blade's header: a crisp chip strip of the four tabs (the active one
 * filled emerald), the live clock top-right, the glowing focus rail and the A/B
 * legends. Tapping a chip switches blades with the BladeSwitch cue.
 */
@Composable
private fun GuideFocusChrome(k: Float, focus: Int, onSelectTab: (Int) -> Unit, onClose: () -> Unit) {
    val palette = NxeColors.palette
    Box(Modifier.fillMaxSize()) {
    // Glowing green focus rail around the active page (the "active selection").
    Box(
        Modifier
            .fillMaxSize()
            .border(
                width = (3f * k).dp,
                brush = Brush.verticalGradient(
                    listOf(palette.emerald.copy(alpha = 0.95f), palette.emerald.copy(alpha = 0.35f)),
                ),
                shape = RoundedCornerShape((6f * k).dp),
            ),
    )
    Row(
        modifier = Modifier
            .offset(x = (14f * k).dp, y = (8f * k).dp)
            .width(((NxeLayout.GUIDE_W - 150f) * k).dp),
        horizontalArrangement = Arrangement.spacedBy((5f * k).dp),
    ) {
        GuideTab.entries.forEachIndexed { index, tab ->
            val selected = index == focus
            Box(
                Modifier
                    .clip(RoundedCornerShape((4f * k).dp))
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
                            Modifier
                        } else {
                            Modifier.border(
                                (1f * k).dp,
                                Color.White.copy(alpha = 0.22f),
                                RoundedCornerShape((4f * k).dp),
                            )
                        },
                    )
                    .clickable {
                        if (index != focus) {
                            NxeSound.playBladeSwitch()
                            onSelectTab(index)
                        } else {
                            NxeSound.play("focus")
                        }
                    }
                    .padding(horizontal = (9f * k).dp, vertical = (4f * k).dp),
            ) {
                Text(
                    text = tab.label,
                    color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                    fontFamily = NxeFont,
                    fontSize = (15f * k).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color.Black.copy(alpha = 0.5f),
                            offset = Offset(0.8f * k, 1.2f * k),
                            blurRadius = 2.5f * k,
                        ),
                    ),
                )
            }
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
        color = Color.White.copy(alpha = 0.85f),
        fontFamily = NxeFont,
        fontSize = (20f * k).sp,
        maxLines = 1,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(x = (-14f * k).dp, y = (10f * k).dp),
    )
    // A/B legends only while a physical gamepad has been used.
    GamepadHintRow(
        hints = listOf(PadHint("A", "Select"), PadHint("B", "Close")),
        modifier = Modifier
            .align(Alignment.BottomStart)
            .offset(x = (18f * k).dp, y = (-38f * k).dp),
    )
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .offset(x = (-18f * k).dp, y = (-34f * k).dp)
            .clip(RoundedCornerShape(50))
            .clickable {
                NxeSound.play("back")
                onClose()
            }
            .background(palette.panel.copy(alpha = 0.8f))
            .padding(horizontal = (14f * k).dp, vertical = (6f * k).dp),
    ) {
        Text(text = "Back", color = Color.White, fontFamily = NxeFont, fontSize = (18f * k).sp)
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
            .height((36f * k).dp)
            .clip(RoundedCornerShape((6f * k).dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(palette.selectGreen, palette.selectGreenDeep))
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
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
            color = if (selected) Color.White else palette.bladeDark,
            fontFamily = NxeFont,
            fontSize = (21f * k).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (sub != null) {
            Text(
                text = sub,
                color = if (selected) {
                    Color.White.copy(alpha = 0.9f)
                } else {
                    palette.bladeDark.copy(alpha = 0.7f)
                },
                fontFamily = NxeFont,
                fontSize = (17f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PageColumn(k: Float, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .offset(x = (23f * k).dp, y = (44f * k).dp)
            .width(((NxeLayout.GUIDE_W - 46f) * k).dp)
            .height(((NxeLayout.GUIDE_H - 88f) * k).dp),
        verticalArrangement = Arrangement.spacedBy((4f * k).dp),
    ) {
        content()
    }
}

@Composable
private fun SearchPage(k: Float, data: DashboardData, onOpenGame: (GameEntry) -> Unit) {
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val results = remember(query, data.all) {
        if (query.isBlank()) {
            emptyList()
        } else {
            val q = query.trim().lowercase()
            data.all.filter {
                it.port.game.lowercase().contains(q) ||
                    it.platformName.lowercase().contains(q)
            }.take(5)
        }
    }
    PageColumn(k) {
        Box(
            Modifier
                .fillMaxWidth()
                .height((36f * k).dp)
                .clip(RoundedCornerShape((6f * k).dp))
                .background(Color.White.copy(alpha = 0.55f))
                .clickable {
                    NxeSound.play("vk_focus")
                    focusRequester.requestFocus()
                    keyboard?.show()
                }
                .padding(horizontal = (12f * k).dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (query.isEmpty()) {
                Text(
                    text = "Search the catalog…",
                    color = NxeColors.palette.bladeDark.copy(alpha = 0.6f),
                    fontFamily = NxeFont,
                    fontSize = (20f * k).sp,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                textStyle = TextStyle(
                    color = NxeColors.palette.bladeDark,
                    fontFamily = NxeFont,
                    fontSize = (20f * k).sp,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(NxeColors.palette.selectGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
            )
        }
        if (results.isEmpty()) {
            Text(
                text = if (query.isBlank()) "Type to find a game." else "No matches.",
                color = NxeColors.palette.bladeDark.copy(alpha = 0.7f),
                fontFamily = NxeFont,
                fontSize = (19f * k).sp,
                modifier = Modifier.padding(top = (6f * k).dp),
            )
        }
        results.forEach { entry ->
            PageRow(k, entry.port.game, entry.platformName, selected = false) {
                NxeSound.play("vk_select")
                onOpenGame(entry)
            }
        }
    }
}

@Composable
private fun RecentPage(k: Float, data: DashboardData, onOpenGame: (GameEntry) -> Unit) {
    PageColumn(k) {
        if (data.myGames.isEmpty()) {
            Text(
                text = "Installed games appear here.",
                color = NxeColors.palette.bladeDark.copy(alpha = 0.7f),
                fontFamily = NxeFont,
                fontSize = (19f * k).sp,
            )
        }
        data.myGames.take(6).forEach { entry ->
            PageRow(k, entry.port.game, entry.platformName, selected = false) {
                onOpenGame(entry)
            }
        }
    }
}

@Composable
private fun DownloadsPage(
    k: Float,
    data: DashboardData,
    phases: Map<String, InstallPhase>,
    portLabel: (String) -> String,
    onOpenGame: (GameEntry) -> Unit,
) {
    val active = remember(phases) {
        phases.filterValues { it !is InstallPhase.Idle }.entries.sortedBy { it.key }
    }
    PageColumn(k) {
        if (active.isEmpty() && data.updates.isEmpty()) {
            Text(
                text = "Everything is up to date.",
                color = NxeColors.palette.bladeDark.copy(alpha = 0.7f),
                fontFamily = NxeFont,
                fontSize = (19f * k).sp,
            )
        }
        active.forEach { (portId, phase) ->
            val suffix = when (phase) {
                is InstallPhase.Downloading ->
                    phase.progress?.let { "  ${(it * 100).toInt()}%" } ?: ""
                is InstallPhase.Paused -> "  paused"
                else -> ""
            }
            val entry = data.all.firstOrNull { it.port.id == portId }
            PageRow(k, portLabel(portId), suffix.ifBlank { "…" }, selected = false) {
                entry?.let(onOpenGame)
            }
        }
        data.updates.take(3).forEach { update ->
            PageRow(k, update.entry.port.game, update.newTag, selected = false) {
                onOpenGame(update.entry)
            }
        }
    }
}

@Composable
private fun SettingsPage(
    k: Float,
    soundOn: Boolean,
    oled: Boolean,
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onRefresh: () -> Unit,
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
        PageRow(k, "Refresh catalog", null, selected = false, onClick = onRefresh)
    }
}
