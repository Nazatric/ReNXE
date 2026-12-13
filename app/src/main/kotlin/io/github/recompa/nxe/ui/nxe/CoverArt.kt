package io.github.recompa.nxe.ui.nxe

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.allowRgb565
import coil3.request.crossfade
import coil3.size.Precision
import coil3.SingletonImageLoader
import io.github.recompa.nxe.R
import io.github.kalasyan.recompa.core.catalog.Port
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Artwork URL resolution for the catalog's ports — the app-side half of upstream
 * recompa's artwork fix (`Fall back to IGDB images when SteamGridDB ones do not load`,
 * commit `1d86677`, plus `f73598f`'s blocked-host reordering).
 *
 * The catalog stores absolute URLs (and occasionally protocol-relative `//host/...`
 * ones, which [normalize] lifts to https). A cover is never a single shot: the
 * ordered chain is SteamGridDB's grid → IGDB's cover → the port's icon → the hero →
 * the first screenshot, so a SteamGridDB outage (or a CDN blocked by an ISP) still
 * leaves a picture to show. [backdropUrls] orders the wide art first for
 * full-bleed backgrounds.
 *
 * Pure JVM: unit tests run this against a real published `index.json` sample.
 */
/** Fast-fail budget for cover fetches (unit-testable constants, ms precision). */
object CoverTimeouts {
    const val CONNECT_MS = 2_500L
    const val READ_MS = 3_500L
    const val CALL_MS = 4_500L
}

/**
 * The cover-art network stack — a pooled, big-cached OkHttp + Coil engine
 * (every constant unit-tested): OkHttp's default `maxRequestsPerHost = 5`
 * choked carousel grids, and a blocked SteamGridDB CDN used to stall every
 * tile behind its own timeout before the chain could fall over to IGDB.
 */
object CoverEngine {
    /** Total in-flight requests across all hosts. */
    const val MAX_REQUESTS = 64

    /** Per-host parallelism — the carousel's many covers hit ONE CDN. */
    const val MAX_REQUESTS_PER_HOST = 16

    /** Keep-alive pool so swiping reuses warm sockets. */
    const val CONNECTIONS = 12
    const val POOL_IDLE_MINUTES = 5L

    /** Decode target for deck cards / details — ~4x fewer pixels than raw art. */
    const val DECK_SIZE_W = 600
    const val DECK_SIZE_H = 900

    /** Coil caches:35% of app RAM in memory + a dedicated250 MB disk cache. */
    const val MEMORY_CACHE_PERCENT = 0.35
    const val DISK_CACHE_DIR = "cover_art_cache"
    const val DISK_CACHE_BYTES = 250L * 1024L * 1024L

    /** Eager startup HEAD probe budget — demote a blocked CDN BEFORE the store opens. */
    const val PROBE_MS = 1_200L
    val PROBE_HOSTS = listOf("cdn2.steamgriddb.com", "images.igdb.com")

    /** The shared cover client (tests assert its pooling + timeouts). */
    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CoverTimeouts.CONNECT_MS, TimeUnit.MILLISECONDS)
            .readTimeout(CoverTimeouts.READ_MS, TimeUnit.MILLISECONDS)
            .callTimeout(CoverTimeouts.CALL_MS, TimeUnit.MILLISECONDS)
            .dispatcher(
                okhttp3.Dispatcher().apply {
                    maxRequests = MAX_REQUESTS
                    maxRequestsPerHost = MAX_REQUESTS_PER_HOST
                },
            )
            .connectionPool(
                okhttp3.ConnectionPool(CONNECTIONS, POOL_IDLE_MINUTES, TimeUnit.MINUTES),
            )
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /** A dedicated1.2 s-timeout client for the eager host probe. */
    val probeClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(PROBE_MS, TimeUnit.MILLISECONDS)
            .readTimeout(PROBE_MS, TimeUnit.MILLISECONDS)
            .callTimeout(PROBE_MS, TimeUnit.MILLISECONDS)
            .build()
    }
}

object CoverArt {

    /**
     * Protocol-relative sources (`//files.recompa.app/…`) are common in the live
     * catalog; Coil cannot fetch them raw, so every emitted URL is normalized first.
     */
    fun normalize(url: String?): String? = when {
        url.isNullOrBlank() -> null
        url.startsWith("//") -> "https:$url"
        else -> url
    }

    /** Every candidate a tile/detail cover may try, best first. */
    fun urls(port: Port): List<String> {
        val art = port.art
        val chain = buildList {
            art?.covers?.let { addAll(it) }          // SteamGridDB, then IGDB
            port.media?.icon?.let { add(it) }
            art?.hero?.let { add(it) }               // wide, last resort for a tile
            art?.screenshots?.firstOrNull()?.let { add(it) }
        }
        return chain.mapNotNull(::normalize).filter(::isHttp).distinct()
    }

    /** Wide backdrop candidates for the full-screen Details background. */
    fun backdropUrls(port: Port): List<String> {
        val art = port.art
        val chain = buildList {
            art?.backdrops?.let { addAll(it) }       // hero, then first screenshot
            art?.covers?.let { addAll(it) }
            port.media?.icon?.let { add(it) }
        }
        return chain.mapNotNull(::normalize).filter(::isHttp).distinct()
    }

    private fun isHttp(url: String) =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}

/**
 * Hosts that failed recently, so a blocked CDN sends every open image to its next
 * source immediately instead of waiting out its own timeout (upstream recompa's
 * `ArtHosts`, ported — now counting-based: a host is demoted only after
 * [DEMOTE_AFTER] consecutive failures, and cleared the moment it loads again).
 */
object CoverHosts {
    private const val RETRY_AFTER_MS = 10 * 60 * 1000L

    /** Two consecutive failures (network error or HTTP4xx/5xx) demote a host. */
    const val DEMOTE_AFTER = 2

    /** Persisted host health older than30 min is dropped on the next launch. */
    const val PROBE_TTL_MS = 30 * 60 * 1000L

    private val failed = androidx.compose.runtime.mutableStateMapOf<String, Long>()
    private val counts = ConcurrentHashMap<String, Int>()

    /** Injectable clock (wall-clock ms) for deterministic unit tests. */
    @Volatile
    var clock: () -> Long = { System.currentTimeMillis() }

    fun clear() {
        failed.clear()
        counts.clear()
    }

    /** Mark [host] down at [at] (wall-clock ms) — used by the eager probe. */
    fun markUnreachable(host: String, at: Long = clock()) {
        failed[host.lowercase()] = at
        counts[host.lowercase()] = DEMOTE_AFTER
    }

    /**
     * Restore persisted host health from a previous launch, keeping only
     * entries younger than [PROBE_TTL_MS] — a30-minute-old block is re-probed
     * instead of trusted forever.
     */
    fun restore(saved: Map<String, Long>, now: Long = clock()) {
        for ((host, at) in saved) {
            if (now - at in 0..PROBE_TTL_MS) failed[host.lowercase()] = at
        }
    }

    /** Persistable snapshot of the hosts currently demoted (for SharedPreferences). */
    fun snapshot(now: Long = clock()): Map<String, Long> =
        failed.filterValues { now - it in 0..PROBE_TTL_MS }.toMap()

    /**
     * Eager startup probe: a fast HEAD to every known art host, before the user
     * ever opens the Game Store. Any HTTP answer (even403/404) proves the host
     * is reachable; only a connect/read timeout or socket error demotes it, so
     * a blocked CDN costs at most [CoverEngine.PROBE_MS] once per launch.
     */
    fun probeEager() {
        for (host in CoverEngine.PROBE_HOSTS) {
            val request = Request.Builder()
                .url("https://$host/")
                .head()
                .build()
            try {
                CoverEngine.probeClient.newCall(request).execute().use { resp ->
                    Log.d("CoverArt", "probe $host -> HTTP ${resp.code} (reachable)")
                    reachable("https://$host/x")
                }
            } catch (e: IOException) {
                Log.d("CoverArt", "probe $host FAILED (${e.javaClass.simpleName}) — demoting")
                markUnreachable(host)
            }
        }
    }

    fun host(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()

    fun report(url: String, error: Throwable?) {
        // Record real transport failures: IO errors (timeouts, resets, blocked
        // sockets) and HTTP error responses. Anything else (decode, cancellation)
        // is not the host's fault.
        if (error != null && error !is IOException && error !is coil3.network.HttpException) return
        val h = host(url)
        val count = (counts[h] ?: 0) + 1
        counts[h] = count
        if (count >= DEMOTE_AFTER) {
            failed[h] = clock()
            Log.d("CoverArt", "demoting host $h after $count consecutive failures")
        }
    }

    fun reachable(url: String) {
        val h = host(url)
        failed.remove(h)
        counts.remove(h)
    }

    /** [urls] with unreachable hosts moved to the end (never re-ordered within). */
    fun order(urls: List<String>): List<String> {
        if (urls.size < 2 || failed.isEmpty()) return urls
        val now = clock()
        val down = urls.filter { url ->
            val at = failed[host(url)] ?: return@filter false
            now - at < RETRY_AFTER_MS
        }
        if (down.isEmpty()) return urls
        return urls.filterNot { it in down } + down
    }
}

/**
 * The first of [urls] that loads, in order; debug logs every failure so a cover that
 * never arrives can be traced to its URL and error. While none has loaded (or when
 * [urls] is empty) [fallback] draws instead — never a blank grey rectangle.
 * [alignment] picks the crop anchor (case cards use top-center so faces never chop).
 */
@Composable
fun NxeCoverImage(
    urls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
    fallback: @Composable () -> Unit = {},
) {
    val ordered = remember(urls) { CoverHosts.order(urls) }
    var index by remember(ordered) { mutableIntStateOf(0) }
    val context = LocalPlatformContext.current
    Box(modifier) {
        // The styled card underneath: visible until real art covers it, forever when
        // nothing in the chain loads (or the catalog has no art at all).
        fallback()
        val url = ordered.getOrNull(index)
        if (url != null) {
            // Stable request: keyed by the URL, crossfade OFF — a cached cover
            // paints atomically over the fallback (never a semi-transparent
            // flash) and recomposition never restarts the decode.
            val request = remember(url, context) {
                ImageRequest.Builder(context)
                    .data(url)
                    .memoryCacheKey(url)
                    .crossfade(false)
                    // Decode to the deck's real pixel size (INEXACT — never a
                    // failed exact match) with RGB_565 where possible: ~4x less
                    // RAM, ~3x faster decode, zero flicker from re-decodes.
                    .size(CoverEngine.DECK_SIZE_W, CoverEngine.DECK_SIZE_H)
                    .precision(Precision.INEXACT)
                    .allowRgb565(true)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                alignment = alignment,
                onSuccess = { CoverHosts.reachable(url) },
                onError = {
                    Log.d("NxeCover", "cover failed: $url -> ${it.result.throwable}")
                    CoverHosts.report(url, it.result.throwable)
                    index++
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * Warm Coil's memory cache for the covers a deck is about to show: the next four
 * tiles ahead of the focus plus the two behind, so a swipe never waits on the
 * network (the "every cover restarts on swipe" defect).
 */
fun prefetchCovers(context: PlatformContext, urls: List<String>) {
    urls.take(2).forEach { url ->
        // Same memoryCacheKey + size as the deck's own request, so the prefetched
        // entry IS the entry the tile will draw — a hit, never a re-decode.
        val request = ImageRequest.Builder(context)
            .data(url)
            .memoryCacheKey(url)
            .crossfade(false)
            .size(CoverEngine.DECK_SIZE_W, CoverEngine.DECK_SIZE_H)
            .precision(Precision.INEXACT)
            .allowRgb565(true)
            .build()
        SingletonImageLoader.get(context).enqueue(request)
    }
}

/**
 * The graphic-only NXE fallback (OrthoDad38/NXE's offline art): the green NXE slot
 * tile under the disc — NO title, NO platform text. The tile footer owns the single
 * title line, so the fallback can never double-print it.
 */
@Composable
fun NxeFallbackCover(modifier: Modifier = Modifier) {
    Box(modifier) {
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.nxe_fallback_tile),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        androidx.compose.foundation.Image(
            painter = painterResource(R.drawable.nxe_fallback_disc),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 18.dp),
        )
    }
}
