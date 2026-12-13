package io.github.recompa.nxe

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import io.github.kalasyan.recompa.data.DownloadStorage
import io.github.kalasyan.recompa.data.UserPrefs
import io.github.kalasyan.recompa.install.InstallManager
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * The application object: the install pipeline, download storage and user preferences that
 * the foreground service and the receivers run through. Cover art loading starts here too —
 * a disk-cached Coil loader with a short connect timeout, upgraded per milestone.
 */
class RecompaApplication : Application(), SingletonImageLoader.Factory {
    val installManager: InstallManager by lazy { InstallManager(this, storage, prefs::storageFor) }
    val storage: DownloadStorage by lazy { DownloadStorage(this) }
    val prefs: UserPrefs by lazy { UserPrefs(this) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .crossfade(false)
            .components {
                val client = OkHttpClient.Builder()
                    .connectTimeout(4, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .build()
                add(OkHttpNetworkFetcherFactory(callFactory = client))
            }
            .build()
}
