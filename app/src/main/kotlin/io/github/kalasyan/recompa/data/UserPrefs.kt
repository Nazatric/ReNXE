package io.github.kalasyan.recompa.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import io.github.kalasyan.recompa.core.catalog.PortSort
import io.github.kalasyan.recompa.core.net.Servers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The user's choices: favourite ports, the library's order, frontend mode, update
 * notifications and where downloads go. This fork has no style switcher, no second screen
 * and no telemetry, so those preferences are gone with the features.
 */
class UserPrefs(private val context: Context) {
    private val prefs = context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(prefs.getStringSet(FAVORITES, emptySet()).orEmpty().toSet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _frontendMode = MutableStateFlow(prefs.getBoolean(FRONTEND, false))
    val frontendMode: StateFlow<Boolean> = _frontendMode.asStateFlow()

    private val _sort = MutableStateFlow(PortSort.fromId(prefs.getString(SORT, null)))
    val sort: StateFlow<PortSort> = _sort.asStateFlow()

    private val _updateNotifications = MutableStateFlow(prefs.getBoolean(NOTIFY, true))
    val updateNotifications: StateFlow<Boolean> = _updateNotifications.asStateFlow()

    private val _oledHorizon = MutableStateFlow(prefs.getBoolean(OLED_HORIZON, false))
    /** The OLED pure-black horizon mode: `#000000` stage with crisp emerald/glass accents. */
    val oledHorizon: StateFlow<Boolean> = _oledHorizon.asStateFlow()

    fun setOledHorizon(enabled: Boolean) {
        prefs.edit().putBoolean(OLED_HORIZON, enabled).apply()
        _oledHorizon.value = enabled
    }

    private val _soundEnabled = MutableStateFlow(prefs.getBoolean(SOUND_ENABLED, true))
    /** UI sound effects on/off (the Guide's Sound toggle). */
    val soundEnabled: StateFlow<Boolean> = _soundEnabled.asStateFlow()

    fun setSoundEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(SOUND_ENABLED, enabled).apply()
        _soundEnabled.value = enabled
    }

    private val _playedAt = MutableStateFlow(readPlayedAt())
    /** When each port was last launched (`portId` -> epoch millis), for My Games ordering. */
    val playedAt: StateFlow<Map<String, Long>> = _playedAt.asStateFlow()

    fun markPlayed(portId: String) {
        val updated = _playedAt.value + (portId to System.currentTimeMillis())
        prefs.edit().putStringSet(PLAYED_AT, updated.map { (id, at) -> "$id=$at" }.toSet()).apply()
        _playedAt.value = updated
    }

    private fun readPlayedAt(): Map<String, Long> =
        prefs.getStringSet(PLAYED_AT, emptySet()).orEmpty().mapNotNull { entry ->
            val id = entry.substringBeforeLast('=', "")
            val at = entry.substringAfterLast('=').toLongOrNull()
            if (id.isNotEmpty() && at != null) id to at else null
        }.toMap()

    private val _downloadStorage = MutableStateFlow(StorageChoice.fromId(prefs.getString(STORAGE, null)) ?: StorageChoice.INTERNAL)

    /** Where downloads go unless a port has its own choice. */
    val downloadStorage: StateFlow<StorageChoice> = _downloadStorage.asStateFlow()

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

    /**
     * Frontend mode runs ReNXE full screen and lets Android offer it as the home app,
     * through an activity alias that stays disabled otherwise.
     */
    fun setFrontendMode(enabled: Boolean) {
        prefs.edit().putBoolean(FRONTEND, enabled).apply()
        _frontendMode.value = enabled
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, "${context.packageName}.HomeActivity"),
            if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.DONT_KILL_APP,
        )
    }

    fun setSort(sort: PortSort) {
        prefs.edit().putString(SORT, sort.id).apply()
        _sort.value = sort
    }

    fun setUpdateNotifications(enabled: Boolean) {
        prefs.edit().putBoolean(NOTIFY, enabled).apply()
        _updateNotifications.value = enabled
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

    /** Signature changes already notified, as `port@repo@tag`, so each is told once. */
    fun signatureNotificationKeys(): Set<String> = prefs.getStringSet(SIG_NOTIFIED, emptySet()).orEmpty()

    fun setSignatureNotificationKeys(keys: Set<String>) {
        prefs.edit().putStringSet(SIG_NOTIFIED, keys).apply()
    }

    /** Whether ReNXE already asked for the notification permission, so it asks only once. */
    var askedNotificationPermission: Boolean
        get() = prefs.getBoolean(ASKED_NOTIFY, false)
        set(value) = prefs.edit().putBoolean(ASKED_NOTIFY, value).apply()

    private companion object {
        const val FAVORITES = "favorites"
        const val FRONTEND = "frontend_mode"
        const val NOTIFY = "update_notifications"
        const val SORT = "library_sort"
        const val STORAGE = "download_storage"
        const val PORT_STORAGE = "port_download_storage"
        const val ASKED_NOTIFY = "asked_notification_permission"
        const val SIG_NOTIFIED = "signature_notified"
        const val OLED_HORIZON = "oled_horizon"
        const val PLAYED_AT = "played_at"
        const val SOUND_ENABLED = "sound_enabled"
        const val LAST_CATALOG_CHECK = "last_catalog_check"
        const val CATALOG_ETAG = "catalog_etag"
    }
}
