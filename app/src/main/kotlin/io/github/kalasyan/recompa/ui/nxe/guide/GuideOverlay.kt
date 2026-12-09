package io.github.kalasyan.recompa.ui.nxe.guide

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.painter.ColorPainter
import io.github.kalasyan.recompa.BuildConfig
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.carousel.GlassPill
import io.github.kalasyan.recompa.ui.nxe.gamepad.GamepadHintRow
import io.github.kalasyan.recompa.ui.nxe.gamepad.PadHint
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * The Guide: an NXE-style sheet that rises from the bottom edge with the clock, catalog
 * search, quick toggles, recently played games and the credits. Opened with the Guide
 * pill, a swipe up from the bottom edge, or the gamepad's Start button; closed with the
 * scrim, a swipe down, Back, or B.
 */
@Composable
fun GuideOverlay(
    open: Boolean,
    data: DashboardData,
    oled: Boolean,
    sound: Boolean,
    landscape: Boolean,
    onClose: () -> Unit,
    onToggleOled: () -> Unit,
    onToggleSound: () -> Unit,
    onRefresh: () -> Unit,
    onOpenEntry: (GameEntry) -> Unit,
) {
    BackHandler(enabled = open, onBack = onClose)

    AnimatedVisibility(
        visible = open,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
    ) {
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onClose),
            )
            GuideSheet(
                data = data,
                oled = oled,
                sound = sound,
                landscape = landscape,
                onClose = onClose,
                onToggleOled = onToggleOled,
                onToggleSound = onToggleSound,
                onRefresh = onRefresh,
                onOpenEntry = { entry ->
                    onClose()
                    onOpenEntry(entry)
                },
            )
        }
    }
}

@Composable
private fun GuideSheet(
    data: DashboardData,
    oled: Boolean,
    sound: Boolean,
    landscape: Boolean,
    onClose: () -> Unit,
    onToggleOled: () -> Unit,
    onToggleSound: () -> Unit,
    onRefresh: () -> Unit,
    onOpenEntry: (GameEntry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var aboutOpen by remember { mutableStateOf(false) }
    var clockTick by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockTick = System.currentTimeMillis()
            delay(15_000)
        }
    }
    val clock = remember(clockTick) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(clockTick))
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) {
        (context.applicationContext as RecompaApplication).prefs
    }
    val playedAt by prefs.playedAt.collectAsStateWithLifecycle()

    val results = remember(query, data.all) {
        if (query.isBlank()) emptyList()
        else data.all.filter { entry ->
            entry.port.game.contains(query, ignoreCase = true) ||
                (entry.port.sortName ?: "").contains(query, ignoreCase = true) ||
                entry.platformName.contains(query, ignoreCase = true)
        }.take(24)
    }
    val recents = remember(playedAt, data.all) {
        if (query.isNotBlank()) emptyList()
        else playedAt.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, _) -> data.all.firstOrNull { it.port.id == id } }
            .take(3)
    }

    Box(Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .height(if (landscape) 340.dp else 440.dp)
            .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(NxeColors.black.copy(alpha = 0.96f))
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "GUIDE",
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.emerald,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = clock,
                style = MaterialTheme.typography.titleMedium,
                color = NxeColors.text,
            )
            Spacer(Modifier.weight(1f))
            GamepadHintRow(listOf(PadHint("B", "Close")))
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close guide", tint = NxeColors.muted)
            }
        }

        // Search field
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(50))
                .background(NxeColors.glass)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Search, contentDescription = null, tint = NxeColors.muted)
            Spacer(Modifier.width(10.dp))
            androidx.compose.foundation.text.BasicTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = NxeColors.text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(NxeColors.emerald),
                decorationBox = { inner ->
                    if (query.isEmpty()) {
                        Text(
                            text = "Search games",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NxeColors.muted,
                        )
                    }
                    inner()
                },
            )
        }

        if (query.isNotBlank()) {
            SectionLabel("RESULTS · ${results.size}")
            if (results.isEmpty()) {
                Text(
                    text = "No games match \"$query\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = NxeColors.muted,
                )
            }
        } else if (recents.isNotEmpty()) {
            SectionLabel("JUMP BACK IN")
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val rows = if (query.isNotBlank()) results else recents
            items(rows, key = { it.port.id }) { entry ->
                GuideRow(entry = entry, onClick = { onOpenEntry(entry) })
            }
        }

        if (query.isBlank()) {
            SectionLabel("SETTINGS")
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPill(label = "OLED · ${if (oled) "On" else "Off"}", onClick = onToggleOled, accent = oled)
                GlassPill(label = "Sound · ${if (sound) "On" else "Off"}", onClick = onToggleSound, accent = sound)
                GlassPill(label = "Refresh", onClick = onRefresh, accent = false)
                GlassPill(label = "About", onClick = { aboutOpen = true }, accent = false)
            }
        }
        GamepadHintRow(listOf(PadHint("Start", "Guide")))
    }
    }

    if (aboutOpen) {
        AboutDialog(onDismiss = { aboutOpen = false })
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = NxeColors.emerald,
    )
}

@Composable
private fun GuideRow(entry: GameEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NxeColors.glass.copy(alpha = 0.85f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(38.dp)
                .height(52.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(NxeColors.glass),
        ) {
            AsyncImage(
                model = entry.coverUrl,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                placeholder = ColorPainter(NxeColors.glass),
                error = ColorPainter(NxeColors.glass),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                text = entry.port.game,
                style = MaterialTheme.typography.titleSmall,
                color = NxeColors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(entry.typeName, entry.platformName).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NxeColors.glass,
        title = { Text("About ReNXE", color = NxeColors.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NxeColors.emerald,
                )
                Text(
                    text = "ReNXE is free software under the GPL-3.0 license.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NxeColors.text,
                )
                Text(
                    text = "Game backend derived from kalasyan/recompa (GPL-3.0). " +
                        "Visual direction inspired by joecons97/Nostalgic-Xenia-Dashboard: " +
                        "every visual is recreated procedurally and every sound is original — " +
                        "no Microsoft dashboard assets are included.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NxeColors.muted,
                )
            }
        },
        confirmButton = {
            GlassPill(label = "Close", onClick = onDismiss, accent = false)
        },
    )
}
