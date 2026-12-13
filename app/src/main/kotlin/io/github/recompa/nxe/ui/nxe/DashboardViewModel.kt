package io.github.recompa.nxe.ui.nxe

import android.app.Application
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.recompa.nxe.RecompaApplication
import io.github.kalasyan.recompa.core.catalog.CatalogIndex
import io.github.kalasyan.recompa.core.catalog.Genres
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.UnsupportedCatalogException
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.core.net.CatalogRefresh
import io.github.kalasyan.recompa.core.net.Servers
import io.github.kalasyan.recompa.data.CatalogRefreshResult
import io.github.kalasyan.recompa.data.CatalogRepository
import io.github.kalasyan.recompa.data.CatalogSource
import io.github.kalasyan.recompa.install.PendingUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.random.Random

/** One game as the dashboard shows it: immutable so the deck never recomposes for nothing. */
@Immutable
data class GameEntry(
    val port: Port,
    val platformName: String,
    val typeName: String,
    val coverUrl: String?,
    /** Every art URL to try for this game, best first (SteamGridDB → IGDB → icon → hero → shot). */
    val coverUrls: List<String> = listOfNotNull(coverUrl),
    /** Install state of the best build on this device, recomputed whenever installs change. */
    val status: PortStatus,
)

/** Updates and queue rows for the Downloads & Updates channel. */
@Immutable
data class UpdateEntry(
    val entry: GameEntry,
    /** The version installed now, when the catalog knows it. */
    val installedTag: String?,
    /** The version waiting to install. */
    val newTag: String?,
)

/** Everything the channels render, rebuilt whenever catalog, installs or favorites change. */
@Immutable
data class DashboardData(
    val all: List<GameEntry> = emptyList(),
    val myGames: List<GameEntry> = emptyList(),
    val favorites: List<GameEntry> = emptyList(),
    val updates: List<UpdateEntry> = emptyList(),
    /** Platform id to display name, for the Game Store's platform folders. */
    val platformNames: Map<String, String> = emptyMap(),
    /** Genre id to how many games carry it, for the Game Store's genre folders. */
    val genreCounts: List<Pair<String, Int>> = emptyList(),
)

sealed interface DashboardState {
    data object Loading : DashboardState
    data class Ready(val fromCache: Boolean) : DashboardState
    data class Failed(val newerCatalog: Boolean) : DashboardState
}

/**
 * Loads the live Recompa catalog through [CatalogRepository] — which strips every non-game
 * entry (tools, drivers, emulators) on ingestion — and derives the five NXE channels from
 * it plus install state, favorites and play history. The catalog is cached on disk, so the
 * dashboard opens offline, and re-checked when stale with its ETag.
 */
class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as RecompaApplication
    private val prefs = app.prefs
    private val manager = app.installManager
    private val repository = CatalogRepository(
        catalogUrls = prefs.servers(Servers.CATALOG),
        cacheFile = File(application.filesDir, "catalog/index.json"),
    )

    private val _state = MutableStateFlow<DashboardState>(DashboardState.Loading)
    val state: StateFlow<DashboardState> = _state.asStateFlow()

    /** Fires once per finished manual refresh (any outcome) so the UI can drop
     *  its "Refreshing catalog" toast the moment the check settles. */
    private val _refreshFinished = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val refreshFinished: SharedFlow<Unit> = _refreshFinished.asSharedFlow()

    private val _data = MutableStateFlow(DashboardData())
    val data: StateFlow<DashboardData> = _data

    val favorites: StateFlow<Set<String>> = prefs.favorites
    val oledHorizon: StateFlow<Boolean> = prefs.oledHorizon
    val soundEnabled: StateFlow<Boolean> = prefs.soundEnabled
    val wallpaperIndex: StateFlow<Int> = prefs.wallpaperIndex
    val playedAt: StateFlow<Map<String, Long>> = prefs.playedAt

    private var index: CatalogIndex? = null
    private var loadJob: Job? = null
    private var recalcJob: Job? = null
    private var observed = false

    init {
        refresh()
    }

    fun toggleFavorite(portId: String) = prefs.toggleFavorite(portId)

    fun setOledHorizon(enabled: Boolean) = prefs.setOledHorizon(enabled)

    fun setSoundEnabled(enabled: Boolean) = prefs.setSoundEnabled(enabled)

    fun setWallpaperIndex(index: Int) = prefs.setWallpaperIndex(index)

    fun markPlayed(portId: String) = prefs.markPlayed(portId)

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
                index = catalog.index
                observeChanges()
                recalc()
                _state.value = DashboardState.Ready(fromCache = catalog.source == CatalogSource.CACHE)
                _refreshFinished.tryEmit(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedCatalogException) {
                _state.value = DashboardState.Failed(newerCatalog = true)
                _refreshFinished.tryEmit(Unit)
            } catch (e: Exception) {
                if (_state.value !is DashboardState.Ready) {
                    _state.value = DashboardState.Failed(newerCatalog = false)
                }
                _refreshFinished.tryEmit(Unit)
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
            try {
                when (val result = repository.refresh(prefs.catalogEtag)) {
                    CatalogRefreshResult.NotModified, CatalogRefreshResult.Failed -> Unit
                    is CatalogRefreshResult.Updated -> {
                        val catalog = result.catalog
                        prefs.catalogEtag = catalog.etag
                        prefs.saveServers(catalog.index.servers, catalog.index.feedbackUrl)
                        index = catalog.index
                        recalc()
                        _state.value = DashboardState.Ready(fromCache = false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                // A stale-check failure is silent: the dashboard keeps what it has.
                Log.w(TAG, "stale catalog check failed", t)
            }
        }
    }

    /** Rebuilds the channels when favorites, install state or play history change. */
    private fun observeChanges() {
        if (observed) return
        observed = true
        viewModelScope.launch { prefs.favorites.collect { recalc() } }
        viewModelScope.launch { manager.revision.collect { recalc() } }
        viewModelScope.launch { prefs.playedAt.collect { recalc() } }
    }

    private fun recalc() {
        val catalog = index ?: return
        recalcJob?.cancel()
        recalcJob = viewModelScope.launch {
            // buildData walks every port through PackageManager; one bad package must
            // never escape viewModelScope's handler (that kills the process — the
            // Settings -> Refresh Catalog crash). On failure the channels keep the
            // last good data.
            val built = try {
                withContext(Dispatchers.IO) { buildData(catalog) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "channel rebuild failed; keeping previous data", t)
                null
            }
            if (built != null) _data.value = built
        }
    }

    private fun buildData(catalog: CatalogIndex): DashboardData {
        val platformNames = catalog.platforms.associate { it.id to it.name }
        val played = prefs.playedAt.value
        val entries = catalog.ports.map { port ->
            GameEntry(
                port = port,
                platformName = platformNames[port.originalPlatform] ?: port.originalPlatform,
                typeName = typeNameOf(port.type),
                coverUrl = port.art?.covers?.firstOrNull() ?: port.media?.icon,
                coverUrls = CoverArt.urls(port),
                status = manager.status(port),
            )
        }
        val byName = compareBy<GameEntry> { (it.port.sortName ?: it.port.game).lowercase() }
        val all = entries.sortedWith(byName)
        val pending: List<PendingUpdate> = manager.pendingUpdates(catalog.ports)
        val updates = pending.mapNotNull { update ->
            val entry = entries.firstOrNull { it.port.id == update.port.id } ?: return@mapNotNull null
            UpdateEntry(
                entry = entry,
                installedTag = manager.installedTag(update.port, update.fork),
                newTag = update.fork.release?.tag,
            )
        }
        val genreCounts = catalog.ports.flatMap { it.genres.distinct() }
            .groupingBy { it }.eachCount()
            .entries
            .sortedBy { Genres.ALL.indexOf(it.key).takeIf { i -> i >= 0 } ?: Int.MAX_VALUE }
            .map { it.key to it.value }
        return DashboardData(
            all = all,
            myGames = entries.filter { it.status.installed }
                .sortedWith(compareByDescending<GameEntry> { played[it.port.id] ?: 0L }.then(byName)),
            favorites = entries.filter { it.port.id in prefs.favorites.value }.sortedWith(byName),
            updates = updates,
            platformNames = platformNames,
            genreCounts = genreCounts,
        )
    }

    private fun typeNameOf(type: String): String = when (type) {
        "recomp" -> "Recompilation"
        "decomp" -> "Decompilation"
        else -> "Source port"
    }

    private companion object {
        const val TAG = "ReNXE"
    }
}
