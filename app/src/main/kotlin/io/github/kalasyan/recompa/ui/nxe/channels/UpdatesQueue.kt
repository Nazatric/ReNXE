package io.github.kalasyan.recompa.ui.nxe.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.ui.graphics.painter.ColorPainter
import io.github.kalasyan.recompa.install.InstallPhase
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.UpdateEntry
import io.github.kalasyan.recompa.ui.nxe.GameEntry
import io.github.kalasyan.recompa.ui.nxe.NxeColors
import io.github.kalasyan.recompa.ui.nxe.carousel.GlassPill
import io.github.kalasyan.recompa.ui.nxe.carousel.installPhaseLabel

/**
 * The Updates & Queue channel: pending one-tap updates (and Update All) above the live
 * download queue with pause / resume / cancel — the same background engine official Recompa
 * uses, shown inside the NXE channel area.
 */
@Composable
fun UpdatesQueue(
    data: DashboardData,
    phases: Map<String, InstallPhase>,
    portLabel: (String) -> String,
    onUpdate: (GameEntry) -> Unit,
    onUpdateAll: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onCancel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = phases.filterValues { it !is InstallPhase.Idle }
        .entries
        .sortedBy { it.key }
    val updates = data.updates

    if (active.isEmpty() && updates.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "All games are up to date.",
                style = MaterialTheme.typography.bodyMedium,
                color = NxeColors.muted,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (active.isNotEmpty()) {
            item(key = "queue-header") {
                Text(
                    text = "DOWNLOADING · ${active.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NxeColors.emerald,
                )
            }
            items(active, key = { "download:${it.key}" }) { (portId, phase) ->
                DownloadRow(
                    title = portLabel(portId),
                    phase = phase,
                    onPause = { onPause(portId) },
                    onResume = { onResume(portId) },
                    onCancel = { onCancel(portId) },
                )
            }
        }
        if (updates.isNotEmpty()) {
            item(key = "updates-header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "UPDATES · ${updates.size}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NxeColors.emerald,
                    )
                    GlassPill(label = "Update All", onClick = onUpdateAll)
                }
            }
            items(updates, key = { "update:${it.entry.port.id}" }) { update ->
                UpdateRow(update = update, onUpdate = { onUpdate(update.entry) })
            }
        }
    }
}

@Composable
private fun DownloadRow(
    title: String,
    phase: InstallPhase,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
) {
    val progress = when (phase) {
        is InstallPhase.Downloading -> phase.progress
        is InstallPhase.Paused -> phase.progress
        else -> null
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NxeColors.glass.copy(alpha = 0.85f))
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = NxeColors.text,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                text = installPhaseLabel(phase),
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.emerald,
            )
        }
        Spacer(Modifier.height(8.dp))
        if (progress != null) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = NxeColors.emerald,
                trackColor = NxeColors.hairline,
            )
        } else if (phase is InstallPhase.Verifying || phase is InstallPhase.Installing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(4.dp),
                color = NxeColors.emerald,
                trackColor = NxeColors.hairline,
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (phase) {
                is InstallPhase.Downloading -> GlassPill(label = "Pause", onClick = onPause, accent = false)
                is InstallPhase.Paused -> GlassPill(label = "Resume", onClick = onResume, accent = false)
                is InstallPhase.Failed -> GlassPill(label = "Cancel", onClick = onCancel, accent = false)
                else -> GlassPill(label = "Cancel", onClick = onCancel, accent = false)
            }
        }
    }
}

@Composable
private fun UpdateRow(update: UpdateEntry, onUpdate: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(NxeColors.glass.copy(alpha = 0.85f))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(44.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(NxeColors.black),
        ) {
            AsyncImage(
                model = update.entry.coverUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholder = ColorPainter(NxeColors.glass),
                error = ColorPainter(NxeColors.glass),
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = update.entry.port.game,
                style = MaterialTheme.typography.titleMedium,
                color = NxeColors.text,
                maxLines = 1,
            )
            Text(
                text = listOfNotNull(update.installedTag, update.newTag)
                    .let { if (it.size == 2) "${it[0]} → ${it[1]}" else it.lastOrNull() ?: "Update available" },
                style = MaterialTheme.typography.labelSmall,
                color = NxeColors.muted,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(12.dp))
        GlassPill(label = "Update", onClick = onUpdate)
    }
}
