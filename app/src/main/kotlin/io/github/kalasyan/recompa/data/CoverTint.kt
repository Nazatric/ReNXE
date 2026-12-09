package io.github.kalasyan.recompa.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Samples the average colour of a cover image so the horizon can tint its sky from the
 * focused game's art. Decodes a small downsampled copy on the IO dispatcher, keeps an
 * in-memory cache per URL, and never blocks the frame: a failed sample simply leaves the
 * previous tint.
 */
object CoverTint {
    private const val MAX_SAMPLES = 4096

    private val cache = ConcurrentHashMap<String, Color>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun sample(url: String?): Color? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        cache[url]?.let { return@withContext it }
        val color = runCatching { fetch(url) }.getOrNull() ?: return@withContext null
        cache[url] = color
        color
    }

    private fun fetch(url: String): Color? {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val bytes = response.body?.bytes() ?: return null
            if (bytes.isEmpty()) return null
            val options = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                val step = (pixels.size / MAX_SAMPLES).coerceAtLeast(1)
                var red = 0L
                var green = 0L
                var blue = 0L
                var count = 0L
                var i = 0
                while (i < pixels.size) {
                    val p = pixels[i]
                    if (p ushr 24 >= 128) { // ignore transparent pixels
                        red += (p shr 16 and 0xFF)
                        green += (p shr 8 and 0xFF)
                        blue += (p and 0xFF)
                        count++
                    }
                    i += step
                }
                if (count == 0L) return null
                return Color(
                    red = (red / count) / 255f,
                    green = (green / count) / 255f,
                    blue = (blue / count) / 255f,
                )
            } finally {
                bitmap.recycle()
            }
        }
    }
}
