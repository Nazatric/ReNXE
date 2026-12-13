package io.github.recompa.nxe

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.kalasyan.recompa.data.DownloadStorage
import io.github.kalasyan.recompa.data.UserPrefs
import io.github.kalasyan.recompa.install.InstallManager
import io.github.recompa.nxe.ui.nxe.CoverEngine
import io.github.recompa.nxe.ui.nxe.CoverHosts
import io.github.recompa.nxe.ui.nxe.audio.NxeSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * The application object: the install pipeline, download storage and user preferences
 * that the foreground service and the receivers run through. The singleton Coil loader
 * is the spec's fast-fail cover engine — one shared OkHttp pool (64 total / 16 per
 * host, 2.5 s connect / 3.5 s read / 4.5 s call), 35% of RAM in the memory cache and
 * a dedicated 250 MB disk cache — and the eager 1.2 s HEAD probe runs at startup so
 * a blocked CDN is demoted before the store ever opens.
 */
class RecompaApplication : Application(), SingletonImageLoader.Factory {
    val installManager: InstallManager by lazy { InstallManager(this, storage, prefs::storageFor) }
    val storage: DownloadStorage by lazy { DownloadStorage(this) }
    val prefs: UserPrefs by lazy { UserPrefs(this) }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        NxeSound.init(this)
        // Restore persisted host health (30-minute TTL inside CoverHosts), then
        // eagerly probe both live art CDNs before the Game Store can be opened.
        appScope.launch {
            CoverHosts.restore(prefs.coverHosts)
            CoverHosts.probeEager()
            prefs.coverHosts = CoverHosts.snapshot()
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(false) // atomic swap over the fallback: zero flash
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, CoverEngine.MEMORY_CACHE_PERCENT)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, CoverEngine.DISK_CACHE_DIR))
                    .maxSizeBytes(CoverEngine.DISK_CACHE_BYTES)
                    .build()
            }
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { CoverEngine.client }))
            }
            .build()
}
