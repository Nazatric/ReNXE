package io.github.kalasyan.recompa.ui.nxe

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage

/**
 * Milestone 1 screen: the live, games-only Recompa catalog as a clean list — covers from
 * Coil, favorites, manual refresh. The full NXE shell (curved horizon, channel rail, 3D
 * card deck) replaces this list in Milestone 2 on top of the same [DashboardViewModel].
 */
@Composable
fun NxeDashboardScreen(viewModel: DashboardViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NxeColors.black),
    ) {
        DashboardHeader(
            title = when (val s = state) {
                is DashboardState.Ready -> "All Games  ·  ${s.games.size}"
                else -> "All Games"
            },
            fromCache = (state as? DashboardState.Ready)?.fromCache == true,
            onRefresh = viewModel::refresh,
        )
        when (val s = state) {
            DashboardState.Loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = NxeColors.emerald)
            }

            is DashboardState.Failed -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (s.newerCatalog) {
                            "The catalog was published by a newer version of ReNXE."
                        } else {
                            "The catalog could not be reached."
                        },
                        color = NxeColors.muted,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = viewModel::refresh) {
                        Text("Retry", color = NxeColors.emerald)
                    }
                }
            }

            is DashboardState.Ready -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(s.games, key = { it.port.id }) { entry ->
                    GameRow(
                        entry = entry,
                        favorite = entry.port.id in favorites,
                        onToggleFavorite = { viewModel.toggleFavorite(entry.port.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardHeader(title: String, fromCache: Boolean, onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "ReNXE",
            color = NxeColors.emerald,
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = title + if (fromCache) "  ·  offline" else "",
            color = NxeColors.muted,
            style = MaterialTheme.typography.labelSmall,
        )
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onRefresh) {
            Icon(Icons.Default.Refresh, contentDescription = "Refresh catalog", tint = NxeColors.emerald)
        }
    }
}

@Composable
private fun GameRow(entry: GameEntry, favorite: Boolean, onToggleFavorite: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = NxeColors.glass,
        border = androidx.compose.foundation.BorderStroke(1.dp, NxeColors.hairline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Cover(entry.coverUrl)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = entry.port.game,
                    color = NxeColors.text,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${entry.platformName}  ·  ${entry.typeName}",
                    color = NxeColors.muted,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (favorite) "Remove favorite" else "Add favorite",
                    tint = if (favorite) NxeColors.emerald else NxeColors.muted,
                )
            }
        }
    }
}

@Composable
private fun Cover(url: String?) {
    Box(
        modifier = Modifier
            .width(54.dp)
            .height(72.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF18201C)),
        contentAlignment = Alignment.Center,
    ) {
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("?", color = NxeColors.muted, style = MaterialTheme.typography.titleMedium)
        }
    }
}
