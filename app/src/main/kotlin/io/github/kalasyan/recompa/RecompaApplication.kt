package io.github.kalasyan.recompa

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.kalasyan.recompa.data.DownloadStorage
import io.github.kalasyan.recompa.data.UserPrefs
import io.github.kalasyan.recompa.install.InstallManager
import io.github.kalasyan.recompa.install.UpdateCheckWorker
import io.github.kalasyan.recompa.ui.nxe.CoverTimeouts
import io.github.kalasyan.recompa.ui.nxe.audio.NxeSound
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class RecompaApplication : Application(), SingletonImageLoader.Factory {
    val installManager: InstallManager by lazy { InstallManager(this, storage, prefs::storageFor) }
    val storage: DownloadStorage by lazy { DownloadStorage(this) }
    val prefs: UserPrefs by lazy { UserPrefs(this) }

    override fun onCreate() {
        super.onCreate()
        // Background check for port updates only. ReNXE has no self-updater and sends no
        // telemetry: the upstream app-update check and version ping are disabled.
        UpdateCheckWorker.schedule(this)
        // Low-latency UI ticks; the Guide's Sound toggle flips this at runtime.
        NxeSound.init(this)
        NxeSound.enabled = prefs.soundEnabled.value
    }

    /**
     * Cover art is cached on disk, so the library still has its covers offline. A short connect
     * timeout: when a CDN is blocked the cover moves on to its next source in seconds instead
     * of OkHttp's default ten.
     */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(true)
            .components {
                // Fast-fail cover art: a dead host must give up in seconds so the
                // chain can jump to IGDB/the icon instead of pinning tiles for10 s.
                val client = OkHttpClient.Builder()
                    .connectTimeout(CoverTimeouts.CONNECT_SECONDS, TimeUnit.SECONDS)
                    .readTimeout(CoverTimeouts.READ_SECONDS, TimeUnit.SECONDS)
                    .callTimeout(CoverTimeouts.CALL_SECONDS, TimeUnit.SECONDS)
                    .build()
                add(OkHttpNetworkFetcherFactory(callFactory = client))
            }
            .build()
}
