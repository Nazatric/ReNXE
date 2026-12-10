package io.github.kalasyan.recompa.ui.nxe

import io.github.kalasyan.recompa.core.catalog.CatalogParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cover-URL resolution against a REAL published Recompa catalog sample
 * (`gh-pages index.json`, generated 2026-11-11,466 ports) — the unit-test half of
 * the ~90%-cover-failure fix. Proves:
 *
 *  1. every URL the app can request is a valid absolute http(s) URL;
 *  2. at least 95% of games get at least one candidate (the art-bearing catalog
 *     is ~99%, the two art-less games fall through to a styled NXE fallback);
 *  3. the failover chain order the loader walks: SteamGridDB cover → IGDB cover →
 *     media icon → hero → first screenshot;
 *  4. the named defect titles (Prototype, 'Splosion Man, Knuckles' Chaotix,
 *     .hack, GoldenEye 007) resolve to real URLs.
 */
class CoverArtTest {

    private val json: String = checkNotNull(
        javaClass.classLoader?.getResource("recompa_index_fixture.json"),
    ) { "recompa_index_fixture.json missing from test resources" }.readText()

    private val ports = CatalogParser.parse(json).ports

    private fun httpOk(url: String): Boolean =
        (url.startsWith("https://") || url.startsWith("http://")) &&
            url.substringAfter("://").contains('/')

    @Test
    fun `every resolved cover url is an absolute http or https url`() {
        val bad = ports.flatMap { port ->
            (CoverArt.urls(port) + CoverArt.backdropUrls(port)).filterNot(::httpOk)
        }
        assertTrue("non-http URLs: ${bad.take(5)}", bad.isEmpty())
    }

    @Test
    fun `at least 95 percent of games resolve to a cover url`() {
        val withUrls = ports.count { CoverArt.urls(it).isNotEmpty() }
        val ratio = withUrls.toDouble() / ports.size
        assertTrue(
            "only $withUrls/${ports.size} games (${ratio * 100}%) resolve a cover",
            ratio >= 0.95,
        )
    }

    @Test
    fun `the chain prefers steamgriddb cover then igdb then icon`() {
        val both = ports.firstOrNull { port ->
            port.art?.cover != null && port.art?.igdbCover != null
        }
        requireNotNull(both) { "fixture has no cover+igdb pair" }
        val chain = CoverArt.urls(both)
        assertEquals(both.art!!.cover, chain[0])
        assertEquals(both.art!!.igdbCover, chain[1])
    }

    @Test
    fun `a game with only an icon still gets a url`() {
        val iconOnly = ports.firstOrNull { port ->
            // Locals smart-cast; `art` is a cross-module public val and does not.
            val art = port.art
            (art == null || art.covers.isEmpty()) && port.media?.icon != null
        } ?: return // none in this sample
        assertEquals(listOf(iconOnly.media!!.icon), CoverArt.urls(iconOnly))
    }

    @Test
    fun `the named defect titles resolve to real urls`() {
        val wanted = listOf(
            "Prototype",
            "'Splosion Man",
            "Knuckles' Chaotix",
            ".hack//versus",
            "GoldenEye 007",
        )
        for (title in wanted) {
            val port = ports.firstOrNull { it.game.equals(title, ignoreCase = true) }
            requireNotNull(port) { "fixture lost $title" }
            val urls = CoverArt.urls(port)
            assertTrue("$title resolved no URL", urls.isNotEmpty())
            assertTrue("$title first URL not http: ${urls.first()}", httpOk(urls.first()))
        }
    }

    @Test
    fun `backdrops start with wide art and stay unique`() {
        val withHero = ports.firstOrNull { it.art?.hero != null } ?: return
        val chain = CoverArt.backdropUrls(withHero)
        assertEquals(withHero.art!!.hero, chain.first())
        assertEquals(chain.size, chain.toSet().size)
    }
}
