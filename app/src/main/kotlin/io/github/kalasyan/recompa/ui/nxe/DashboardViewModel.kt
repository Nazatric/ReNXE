package io.github.kalasyan.recompa.ui.nxe

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.kalasyan.recompa.RecompaApplication
import io.github.kalasyan.recompa.core.catalog.CatalogIndex
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.UnsupportedCatalogException
import io.github.kalasyan.recompa.core.net.CatalogRefresh
import io.github.kalasyan.recompa.core.net.Servers
import io.github.kalasyan.recompa.data.CatalogRefreshResult
import io.github.kalasyan.recompa.data.CatalogRepository
import io.github.kalasyan.recompa.data.CatalogSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import kotlin.random.Random

/** What the dashboard shows: one native game per row, from the live Recompa catalog. */
data class GameEntry(
    val port: Port,
    val platformName: String,
    val typeName: String,
    val coverUrl: String?,
)

sealed interface DashboardState {
    data object Loading : DashboardState

    data class Ready(
        val games: List<GameEntry>,
        val fromCache: Boolean,
        val platformNames: Map<String, String>,
    ) : DashboardState

    data class Failed(val newerCatalog: Boolean) : DashboardState
}

/**
 * Loads the live Recompa catalog through [CatalogRepository] — which strips every non-game
 * entry (tools, drivers, emulators) on ingestion — and publishes it as the games list. The
 * list is cached on disk, so it opens offline, and re-checked when stale with its ETag.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RecompaApplication
    private val prefs = app.prefs
    private val repository = CatalogRepository(
        catalogUrls = prefs.servers(Servers.CATALOG),
        cacheFile = File(application.filesDir, "catalog/index.json"),
    )

    private val _state = MutableStateFlow<DashboardState>(DashboardState.Loading)
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    private val _favorites = prefs.favorites
    val favorites: StateFlow<Set<String>> = _favorites

    private var loadJob: Job? = null

    init {
        refresh()
    }

    fun toggleFavorite(portId: String) = prefs.toggleFavorite(portId)

    /** Full reload from network or cache; a failure keeps whatever is on screen. */
    fun refresh() {
        if (loadJob?.isActive == true) return
        if (_state.value !is DashboardState.Ready) _state.value = DashboardState.Loading
        prefs.recordCatalogCheck()
        loadJob = viewModelScope.launch {
            try {
                val catalog = repository.load()
                if (catalog.source == CatalogSource.NETWORK) {
                    prefs.catalogEtag = catalog.etag
                    prefs.saveServers(catalog.index.servers, catalog.index.feedbackUrl)
                }
                _state.value = ready(catalog.index, fromCache = catalog.source == CatalogSource.CACHE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedCatalogException) {
                _state.value = DashboardState.Failed(newerCatalog = true)
            } catch (e: Exception) {
                if (_state.value !is DashboardState.Ready) {
                    _state.value = DashboardState.Failed(newerCatalog = false)
                }
            }
        }
    }

    /** Checks for a newer catalog when the last check is old enough; silent on failure. */
    fun refreshIfStale() {
        if (loadJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!CatalogRefresh.isDue(prefs.lastCatalogCheck(), now, Random.nextDouble())) return
        prefs.recordCatalogCheck(now)
        loadJob = viewModelScope.launch {
            when (val result = repository.refresh(prefs.catalogEtag)) {
                CatalogRefreshResult.NotModified, CatalogRefreshResult.Failed -> Unit
                is CatalogRefreshResult.Updated -> {
                    val catalog = result.catalog
                    prefs.catalogEtag = catalog.etag
                    prefs.saveServers(catalog.index.servers, catalog.index.feedbackUrl)
                    _state.value = ready(catalog.index, fromCache = false)
                }
            }
        }
    }

    private fun ready(index: CatalogIndex, fromCache: Boolean): DashboardState.Ready {
        val platformNames = index.platforms.associate { it.id to it.name }
        val games = index.ports
            .sortedBy { (it.sortName ?: it.game).lowercase() }
            .map { port ->
                GameEntry(
                    port = port,
                    platformName = platformNames[port.originalPlatform] ?: port.originalPlatform,
                    typeName = typeNameOf(port.type),
                    coverUrl = port.art?.covers?.firstOrNull() ?: port.media?.icon,
                )
            }
        return DashboardState.Ready(games, fromCache, platformNames)
    }

    private fun typeNameOf(type: String): String = when (type) {
        "recomp" -> "Recompilation"
        "decomp" -> "Decompilation"
        else -> "Source port"
    }
}
