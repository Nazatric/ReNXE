package io.github.kalasyan.recompa.ui.nxe

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import io.github.kalasyan.recompa.R
import io.github.kalasyan.recompa.core.catalog.Port

/**
 * Artwork URL resolution for the catalog's ports — the app-side half of upstream
 * recompa's artwork fix (`Fall back to IGDB images when SteamGridDB ones do not load`,
 * commit `1d86677`, plus `f73598f`'s blocked-host reordering).
 *
 * The catalog stores absolute URLs. A cover is never a single shot: the ordered chain
 * is SteamGridDB's grid → IGDB's cover → the port's icon → the hero → the first
 * screenshot, so a SteamGridDB outage (or a CDN blocked by an ISP) still leaves a
 * picture to show. [backdrops] orders the wide art first for full-bleed backgrounds.
 *
 * Pure JVM: unit tests run this against a real published `index.json` sample.
 */
object CoverArt {

    /** Every candidate a tile/detail cover may try, best first. */
    fun urls(port: Port): List<String> {
        val art = port.art
        val chain = buildList {
            art?.covers?.let { addAll(it) }          // SteamGridDB, then IGDB
            port.media?.icon?.let { add(it) }
            art?.hero?.let { add(it) }               // wide, last resort for a tile
            art?.screenshots?.firstOrNull()?.let { add(it) }
        }
        return chain.filter(::isHttp).distinct()
    }

    /** Wide backdrop candidates for the full-screen Details background. */
    fun backdropUrls(port: Port): List<String> {
        val art = port.art
        val chain = buildList {
            art?.backdrops?.let { addAll(it) }       // hero, then first screenshot
            art?.covers?.let { addAll(it) }
            port.media?.icon?.let { add(it) }
        }
        return chain.filter(::isHttp).distinct()
    }

    private fun isHttp(url: String) =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
}

/**
 * Hosts that failed recently, so a blocked CDN sends every open image to its next
 * source immediately instead of waiting out its own timeout (upstream recompa's
 * `ArtHosts`, ported). Only touched from the UI thread at runtime.
 */
object CoverHosts {
    private const val RETRY_AFTER_MS = 10 * 60 * 1000L
    private val failed = androidx.compose.runtime.mutableStateMapOf<String, Long>()

    fun host(url: String): String =
        url.substringAfter("://").substringBefore('/').substringBefore(':').lowercase()

    fun report(url: String, error: Throwable?) {
        if (error is coil3.network.HttpException || error !is java.io.IOException) return
        failed[host(url)] = android.os.SystemClock.elapsedRealtime()
    }

    fun reachable(url: String) {
        failed.remove(host(url))
    }

    /** [urls] with unreachable hosts moved to the end. */
    fun order(urls: List<String>): List<String> {
        if (urls.size < 2 || failed.isEmpty()) return urls
        val down = urls.filter { url ->
            val at = failed[host(url)] ?: return@filter false
            android.os.SystemClock.elapsedRealtime() - at < RETRY_AFTER_MS
        }
        if (down.isEmpty()) return urls
        return urls.filterNot { it in down } + down
    }
}

/**
 * The first of [urls] that loads, in order; debug logs every failure so a cover that
 * never arrives can be traced to its URL and error. While none has loaded (or when
 * [urls] is empty) [fallback] draws instead — never a blank grey rectangle.
 */
@Composable
fun NxeCoverImage(
    urls: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit = {},
) {
    val ordered = remember(urls) { CoverHosts.order(urls) }
    var index by remember(ordered) { mutableIntStateOf(0) }
    Box(modifier) {
        // The styled card underneath: visible until real art covers it, forever when
        // nothing in the chain loads (or the catalog has no art at all).
        fallback()
        val url = ordered.getOrNull(index)
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = contentScale,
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
 * The styled NXE fallback card (OrthoDad38/NXE's offline fallback): the green NXE slot
 * tile under the disc art, with a readable title — shown only when a game genuinely has
 * no artwork that loads.
 */
@Composable
fun NxeFallbackCover(
    title: String,
    platform: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier.background(Color(0xFF2E4A0A))) {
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
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        0.55f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )
        Text(
            text = title,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 18.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style = TextStyle(shadow = androidx.compose.ui.graphics.Shadow(color = Color.Black, blurRadius = 4f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 8.dp, vertical = 8.dp),
        )
        if (platform.isNotBlank()) {
            Text(
                text = platform.uppercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 9.sp,
                maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp),
            )
        }
    }
}
