package io.github.kalasyan.recompa.ui.nxe.channels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.NxeColors

/**
 * The platform and genre filter pills of the All Games channel: one horizontally scrollable
 * row, single-select per segment, defaults back to "All". Pure touch targets, no clutter.
 */
@Composable
fun CatalogFilters(
    data: DashboardData,
    platform: String?,
    genre: String?,
    onPlatform: (String?) -> Unit,
    onGenre: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val platforms = rememberPlatforms(data)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterPill(label = "All", selected = platform == null && genre == null, onClick = {
            onPlatform(null)
            onGenre(null)
        })
        platforms.forEach { (id, name, count) ->
            FilterPill(
                label = "$name · $count",
                selected = platform == id,
                onClick = { onPlatform(if (platform == id) null else id) },
            )
        }
        data.genreCounts.forEach { (id, count) ->
            FilterPill(
                label = "${id.replaceFirstChar { it.uppercase() }} · $count",
                selected = genre == id,
                onClick = { onGenre(if (genre == id) null else id) },
            )
        }
    }
}

private data class PlatformPill(val id: String, val name: String, val count: Int)

@Composable
private fun rememberPlatforms(data: DashboardData): List<PlatformPill> =
    remember(data.all) {
        data.all.groupingBy { it.port.originalPlatform }.eachCount()
            .entries
            .sortedBy { it.key }
            .map { (id, count) ->
                PlatformPill(id, data.platformNames[id] ?: id.replaceFirstChar { c -> c.uppercase() }, count)
            }
    }

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = if (selected) NxeColors.emerald else NxeColors.muted,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(NxeColors.glass.copy(alpha = if (selected) 0.95f else 0.6f))
            .border(
                width = 1.dp,
                color = if (selected) NxeColors.emerald else NxeColors.hairline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    )
}
