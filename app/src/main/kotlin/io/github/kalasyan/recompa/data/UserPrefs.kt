package io.github.kalasyan.recompa.data

import android.content.Context
import io.github.kalasyan.recompa.core.catalog.PortSort
import io.github.kalasyan.recompa.core.net.Servers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user's choices: favourite ports, the library's order and where downloads go.
 */
class UserPrefs(private val context: Context) {
    private val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(prefs.getStringSet(FAVORITES, emptySet()).orEmpty().toSet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _sort = MutableStateFlow(PortSort.fromId(prefs.getString(SORT, null)))
    val sort: StateFlow<PortSort> = _sort.asStateFlow()

    private val _downloadStorage = MutableStateFlow(StorageChoice.fromId(prefs.getString(STORAGE, null)) ?: StorageChoice.INTERNAL)

    /** Where downloads go unless a port has its own choice. */
    val downloadStorage: StateFlow<StorageChoice> = _downloadStorage.asStateFlow()

    private val _oledHorizon = MutableStateFlow(prefs.getBoolean(OLED_HORIZON, false))

    /** Off-by-default pitch-black stage; the authentic green NXE look boots by default. */
    val oledHorizon: StateFlow<Boolean> = _oledHorizon.asStateFlow()

    fun setOledHorizon(enabled: Boolean) {
        prefs.edit().putBoolean(OLED_HORIZON, enabled).apply()
        _oledHorizon.value = enabled
    }

    private val _soundEnabled = MutableStateFlow(prefs.getBoolean(SOUND_ENABLED, true))

    /** NXE dashboard/UI cues on or off (real .ogg sounds, never notifications). */
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(SOUND_ENABLED, enabled).apply()
        _soundEnabled.value = enabled
    }

    private val _wallpaperIndex = MutableStateFlow(prefs.getInt(WALLPAPER_INDEX, 0).coerceIn(0, 8))

    /** Which of the nine luminance-verified NXE skies is on stage. */
    val wallpaperIndex: StateFlow<Int> = _wallpaperIndex.asStateFlow()

    fun setWallpaperIndex(index: Int) {
        val value = index.coerceIn(0, 8)
        prefs.edit().putInt(WALLPAPER_INDEX, value).apply()
        _wallpaperIndex.value = value
    }

    private val _playedAt = MutableStateFlow(readPlayedAt())

    /** port id -> epoch ms of the last launch, for My Games' play ordering. */
    val playedAt: StateFlow<Map<String, Long>> = _playedAt.asStateFlow()

    fun markPlayed(portId: String) {
        val updated = _playedAt.value + (portId to System.currentTimeMillis())
        prefs.edit()
            .putStringSet(PLAYED_AT, updated.map { (id, at) -> "$id=$at" }.toSet())
            .apply()
        _playedAt.value = updated
    }

    private fun readPlayedAt(): Map<String, Long> =
        prefs.getStringSet(PLAYED_AT, emptySet()).orEmpty().mapNotNull { entry ->
            val id = entry.substringBeforeLast('=', "")
            val at = entry.substringAfterLast('=').toLongOrNull()
            if (id.isNotEmpty() && at != null) id to at else null
        }.toMap()

    private val _portStorage = MutableStateFlow(readPortStorage())

    /** Ports the user set to download somewhere else than [downloadStorage], from their page. */
    val portStorage: StateFlow<Map<String, StorageChoice>> = _portStorage.asStateFlow()

    fun toggleFavorite(portId: String) {
        val updated = _favorites.value.let { if (portId in it) it - portId else it + portId }
        prefs.edit().putStringSet(FAVORITES, updated).apply()
        _favorites.value = updated
    }

    /** Keeps the favorites of ports merged into another one ([aliases] -> id) as favorites of that one. */
    fun followMerges(aliases: Map<String, String>) {
        val current = _favorites.value
        val updated = current.map { aliases[it] ?: it }.toSet()
        if (updated == current) return
        prefs.edit().putStringSet(FAVORITES, updated).apply()
        _favorites.value = updated
    }

    fun setSort(sort: PortSort) {
        prefs.edit().putString(SORT, sort.id).apply()
        _sort.value = sort
    }

    /** When the catalog was last checked (successful or not), in epoch milliseconds. */
    fun lastCatalogCheck(): Long = prefs.getLong(LAST_CATALOG_CHECK, 0)

    fun recordCatalogCheck(now: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(LAST_CATALOG_CHECK, now).apply()
    }

    /** The ETag of the last catalog downloaded, to ask for it conditionally. */
    var catalogEtag: String?
        get() = prefs.getString(CATALOG_ETAG, null)
        set(value) = prefs.edit().putString(CATALOG_ETAG, value).apply()

    fun setDownloadStorage(choice: StorageChoice) {
        prefs.edit().putString(STORAGE, choice.id).apply()
        _downloadStorage.value = choice
    }

    /** Sets where [portId] downloads; the same as the general choice clears the port's own one. */
    fun setPortStorage(portId: String, choice: StorageChoice) {
        val updated = if (choice == _downloadStorage.value) _portStorage.value - portId else _portStorage.value + (portId to choice)
        prefs.edit().putStringSet(PORT_STORAGE, updated.map { (id, c) -> "$id=${c.id}" }.toSet()).apply()
        _portStorage.value = updated
    }

    /** Where [portId] downloads: its own choice, else the general one. */
    fun storageFor(portId: String): StorageChoice = _portStorage.value[portId] ?: _downloadStorage.value

    private fun readPortStorage(): Map<String, StorageChoice> =
        prefs.getStringSet(PORT_STORAGE, emptySet()).orEmpty().mapNotNull { entry ->
            val id = entry.substringBeforeLast('=', "")
            StorageChoice.fromId(entry.substringAfterLast('=')).takeIf { id.isNotEmpty() }?.let { id to it }
        }.toMap()

    /** The servers of [kind] to ask, from the last good catalog and then the factory ones. */
    fun servers(kind: String): List<String> =
        Servers.merged(
            prefs.getString("servers_$kind", null)?.lines()?.filter { it.isNotBlank() },
            Servers.factory(kind),
        )

    /** Keeps the server lists a catalog published (its feedback_url first), for when its host is down. */
    fun saveServers(servers: Map<String, List<String>>, feedbackUrl: String? = null) {
        val lists = servers.toMutableMap()
        if (!feedbackUrl.isNullOrBlank()) {
            lists[Servers.FEEDBACK] = listOf(feedbackUrl) + lists[Servers.FEEDBACK].orEmpty()
        }
        val edit = prefs.edit()
        for (kind in Servers.KINDS) {
            val urls = lists[kind].orEmpty()
            if (urls.isNotEmpty()) edit.putString("servers_$kind", urls.joinToString("\n"))
        }
        edit.apply()
    }

    /** Demoted cover hosts (host -> demotion epoch ms), restored across launches. */
    var coverHosts: Map<String, Long>
        get() = prefs.getStringSet(COVER_HOSTS, emptySet()).orEmpty().mapNotNull { entry ->
            val host = entry.substringBeforeLast('=', "")
            val at = entry.substringAfterLast('=').toLongOrNull()
            if (host.isNotEmpty() && at != null) host to at else null
        }.toMap()
        set(value) {
            prefs.edit()
                .putStringSet(COVER_HOSTS, value.map { (host, at) -> "$host=$at" }.toSet())
                .apply()
        }

    /** Signature changes already notified, as `port@repo@tag`, so each is told once. */
    fun signatureNotificationKeys(): Set<String> = prefs.getStringSet(SIG_NOTIFIED, emptySet()).orEmpty()

    fun setSignatureNotificationKeys(keys: Set<String>) {
        prefs.edit().putStringSet(SIG_NOTIFIED, keys).apply()
    }

    /** Whether Recompa already asked for the notification permission, so it asks only once. */
    var askedNotificationPermission: Boolean
        get() = prefs.getBoolean(ASKED_NOTIFY, false)
        set(value) = prefs.edit().putBoolean(ASKED_NOTIFY, value).apply()

    private companion object {
        const val FAVORITES = "favorites"
        const val SORT = "library_sort"
        const val STORAGE = "download_storage"
        const val PORT_STORAGE = "port_download_storage"
        const val ASKED_NOTIFY = "asked_notification_permission"
        const val SIG_NOTIFIED = "signature_notified"
        const val LAST_CATALOG_CHECK = "last_catalog_check"
        const val CATALOG_ETAG = "catalog_etag"
        const val OLED_HORIZON = "oled_horizon"
        const val SOUND_ENABLED = "sound_enabled"
        const val WALLPAPER_INDEX = "wallpaper_index"
        const val PLAYED_AT = "played_at"
        const val COVER_HOSTS = "cover_hosts"
    }
}
