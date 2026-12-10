package io.github.kalasyan.recompa.ui.nxe.system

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import io.github.kalasyan.recompa.BuildConfig
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.data.StorageChoice
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.NxeFont
import io.github.kalasyan.recompa.ui.nxe.NxeLayout
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import kotlinx.coroutines.launch

/** One row of the System Settings modal. */
data class SystemRow(
    val id: String,
    val label: String,
    val value: String,
    val description: String,
    val onActivate: () -> Unit,
)

/**
 * The System Settings modal — a1:1 composition of the reference screenshot: the big
 * title top-left, the navy `nxe_panel_bg` panel, rows with the glossy green selection
 * on the active one, the description pane on the right, and the A/B legends bottom-left.
 */
@Composable
fun SystemSettingsModal(
    initialRow: String,
    k: Float,
    soundOn: Boolean,
    oled: Boolean,
    launcherOn: Boolean,
    downloadStorage: StorageChoice,
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onToggleLauncher: () -> Unit,
    onSetStorage: (StorageChoice) -> Unit,
    onRefresh: () -> Unit,
    onClose: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        NxeSound.play("select")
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

    var selected by remember {
        mutableIntStateOf(
            SYSTEM_ROWS_ORDER.indexOf(initialRow).coerceAtLeast(0),
        )
    }
    val palette = NxeColors.palette
    val rows = remember(soundOn, oled, launcherOn, downloadStorage) {
        buildRows(
            soundOn = soundOn,
            oled = oled,
            launcherOn = launcherOn,
            downloadStorage = downloadStorage,
            onToggleSound = onToggleSound,
            onToggleOled = onToggleOled,
            onToggleLauncher = onToggleLauncher,
            onSetStorage = onSetStorage,
            onRefresh = onRefresh,
            onPickStorage = { id -> selected = SYSTEM_ROWS_ORDER.indexOf(id).coerceAtLeast(0) },
        )
    }

    Box(Modifier.fillMaxSize().zIndex(85f)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value * 0.62f)
                .background(Color.Black)
                .pointerInput(Unit) { detectTapGestures(onTap = { currentClose() }) },
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .alpha(progress.value)
                .padding(start = (90f * k).dp, top = (54f * k).dp, end = (90f * k).dp),
        ) {
            Text(
                text = "System Settings",
                color = palette.text,
                fontFamily = NxeFont,
                fontSize = (48f * k).sp,
                modifier = Modifier.padding(bottom = (22f * k).dp),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height((520f * k).dp)
                    .clip(RoundedCornerShape((6f * k).dp)),
            ) {
                // Row list with the green glossy selection.
                Column(
                    Modifier
                        .width((470f * k).dp)
                        .fillMaxHeight()
                        .background(palette.panel.copy(alpha = 0.96f))
                        .padding(vertical = (10f * k).dp),
                    verticalArrangement = Arrangement.spacedBy((2f * k).dp),
                ) {
                    rows.forEachIndexed { index, row ->
                        SystemRowView(
                            row = row,
                            k = k,
                            selected = index == selected,
                            onClick = {
                                selected = index
                                NxeSound.play("select")
                                row.onActivate()
                            },
                        )
                    }
                }
                // Description pane.
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(palette.panel.copy(alpha = 0.96f))
                        .padding((26f * k).dp),
                ) {
                    Text(
                        text = rows.getOrNull(selected)?.description ?: "",
                        color = palette.text,
                        fontFamily = NxeFont,
                        fontSize = (26f * k).sp,
                        lineHeight = (34f * k).sp,
                    )
                }
            }
            Spacer(Modifier.height((18f * k).dp))
            GamepadHintRow(
                hints = listOf(PadHint("A", "Select"), PadHint("B", "Back")),
                modifier = Modifier.offset(x = (10f * k).dp),
            )
        }
    }
}

private val SYSTEM_ROWS_ORDER = listOf(
    "audio", "storage", "launcher", "display", "refresh", "about",
)

@Composable
private fun SystemRowView(row: SystemRow, k: Float, selected: Boolean, onClick: () -> Unit) {
    val palette = NxeColors.palette
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height((58f * k).dp)
            .padding(horizontal = (10f * k).dp)
            .clip(RoundedCornerShape((30f * k).dp))
            .background(
                if (selected) {
                    Brush.verticalGradient(listOf(palette.selectGreen, palette.selectGreenDeep))
                } else {
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                },
            )
            .clickable(onClick = onClick)
            .padding(horizontal = (20f * k).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(R.drawable.nxe_icon_settings),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width((30f * k).dp)
                .height((30f * k).dp)
                .alpha(if (selected) 1f else 0.75f),
        )
        Spacer(Modifier.width((14f * k).dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = row.label,
                color = if (selected) Color.White else palette.text,
                fontFamily = NxeFont,
                fontSize = (24f * k).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (row.value.isNotBlank()) {
            Text(
                text = row.value,
                color = if (selected) Color.White.copy(alpha = 0.9f) else NxeColors.muted,
                fontFamily = NxeFont,
                fontSize = (18f * k).sp,
                maxLines = 1,
            )
        }
    }
}

private fun buildRows(
    soundOn: Boolean,
    oled: Boolean,
    launcherOn: Boolean,
    downloadStorage: StorageChoice,
    onToggleSound: () -> Unit,
    onToggleOled: () -> Unit,
    onToggleLauncher: () -> Unit,
    onSetStorage: (StorageChoice) -> Unit,
    onRefresh: () -> Unit,
    onPickStorage: (String) -> Unit,
): List<SystemRow> {
    val storage = downloadStorage
    return listOf(
        SystemRow(
            id = "audio",
            label = "Audio",
            value = if (soundOn) "On" else "Off",
            description = "Dashboard sound effects: channel flips, tile glides, selection " +
                "chimes and the Guide's open/close tones, straight from the original NXE " +
                "sound set.",
            onActivate = onToggleSound,
        ),
        SystemRow(
            id = "storage",
            label = "Download Storage",
            value = storageLabel(storage),
            description = "Where port downloads are written before installation. Pick the " +
                "internal memory or the SD card; individual games can override this on " +
                "their details page.",
            onActivate = {
                val next = StorageChoice.entries[
                    (storage.ordinal + 1) % StorageChoice.entries.size,
                ]
                onSetStorage(next)
                onPickStorage("storage")
            },
        ),
        SystemRow(
            id = "launcher",
            label = "Home Launcher",
            value = if (launcherOn) "On" else "Off",
            description = "Offer ReNXE as the device's home app so the dashboard boots " +
                "straight into the NXE experience.",
            onActivate = onToggleLauncher,
        ),
        SystemRow(
            id = "display",
            label = "OLED Horizon",
            value = if (oled) "On" else "Off",
            description = "OLED Horizon: the authentic NXE green sky and reflective " +
                "floor boot by default. Switch on for pure black on OLED panels — the " +
                "accents stay crisp emerald either way. The tile shows On/Off live.",
            onActivate = onToggleOled,
        ),
        SystemRow(
            id = "refresh",
            label = "Refresh Catalog",
            value = "",
            description = "Re-check the live Recompa catalog now for new games, versions " +
                "and updates. The catalog is also re-checked automatically when it goes " +
                "stale.",
            onActivate = onRefresh,
        ),
        SystemRow(
            id = "about",
            label = "About / Credits",
            value = BuildConfig.VERSION_NAME,
            description = "ReNXE ${BuildConfig.VERSION_NAME} — a faithful NXE dashboard " +
                "for the Recompa catalog. UI assets and layout ported from " +
                "joecons97's Nostalgic-Xenia-Dashboard (used with the author's " +
                "permission), pegasus-theme-npe and DashX360; backend from " +
                "kalasyan/recompa. No telemetry, no ads.",
            onActivate = { },
        ),
    )
}

internal fun storageLabel(choice: StorageChoice): String = when (choice) {
    StorageChoice.INTERNAL -> "Internal"
    else -> choice.name.lowercase().replaceFirstChar { it.uppercase() }
}
