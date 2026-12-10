package io.github.kalasyan.recompa.ui.nxe

import io.github.kalasyan.recompa.core.catalog.CatalogParser
import io.github.kalasyan.recompa.core.catalog.Art
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.kalasyan.recompa.ui.nxe.deck.DeckItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    // ------------------------------------------------- fail-over hardening (D)

    @Test
    fun `protocol-relative urls are normalized to https`() {
        assertEquals(
            "https://files.recompa.app/cover.jpg",
            CoverArt.normalize("//files.recompa.app/cover.jpg"),
        )
        assertEquals(
            "https://cdn.example.com/a.png",
            CoverArt.normalize("https://cdn.example.com/a.png"),
        )
        assertNull(CoverArt.normalize(null))
        assertNull(CoverArt.normalize("   "))
        // A // URL stored in the live schema survives the chain as fetchable https.
        val protoRelative = ports.first().copy(
            art = Art(cover = "//files.recompa.app/wiiu-cover.jpg"),
        )
        assertEquals(
            listOf("https://files.recompa.app/wiiu-cover.jpg"),
            CoverArt.urls(protoRelative),
        )
    }

    @Test
    fun `a host demotes only after two consecutive failures and recovers`() {
        CoverHosts.clear()
        var now = 1_000L
        val previousClock = CoverHosts.clock
        CoverHosts.clock = { now }
        try {
            val blocked = "https://blocked.example.com/cover.jpg"
            val healthy = "https://healthy.example.com/cover.jpg"
            val chain = listOf(blocked, healthy)

            //1st failure: not yet demoted — the order is untouched.
            CoverHosts.report(blocked, java.io.IOException("reset"))
            assertEquals(chain, CoverHosts.order(chain))

            // 2nd consecutive failure: demoted to the back, so every remaining tile
            // jumps to IGDB/the icon immediately.
            CoverHosts.report(blocked, java.io.IOException("reset"))
            assertEquals(listOf(healthy, blocked), CoverHosts.order(chain))

            // A load clears the count: later failures must re-earn the demotion.
            CoverHosts.reachable(blocked)
            assertEquals(chain, CoverHosts.order(chain))
            CoverHosts.report(blocked, java.io.IOException("reset"))
            assertEquals(chain, CoverHosts.order(chain))

            // Non-transport errors never demote a host.
            CoverHosts.report(blocked, IllegalStateException("decode"))
            assertEquals(chain, CoverHosts.order(chain))

            // The retry window expires and the host is tried again.
            CoverHosts.report(blocked, java.io.IOException("reset"))
            now += 11 * 60 * 1000L
            assertEquals(chain, CoverHosts.order(chain))
        } finally {
            CoverHosts.clock = previousClock
            CoverHosts.clear()
        }
    }

    @Test
    fun `cover fetches fail over within five seconds`() {
        // Dedicated fast-fail OkHttp: connect3 + read4 under a5s call budget, so a
        // dead host hands the chain to the next URL in milliseconds, never10s.
        assertEquals(3L, CoverTimeouts.CONNECT_SECONDS)
        assertEquals(4L, CoverTimeouts.READ_SECONDS)
        assertEquals(5L, CoverTimeouts.CALL_SECONDS)
        assertTrue(
            "call budget must cover connect+read",
            CoverTimeouts.CALL_SECONDS <= CoverTimeouts.CONNECT_SECONDS + CoverTimeouts.READ_SECONDS + 1,
        )
    }

    @Test
    fun `wii u and the whole catalog resolve from the live schema`() {
        val wiiU = ports.filter { it.originalPlatform == "wiiu" }
        assertTrue("fixture must carry Wii U entries", wiiU.isNotEmpty())
        wiiU.forEach { port ->
            val urls = CoverArt.urls(port)
            assertTrue("Wii U ${port.game} resolved nothing", urls.isNotEmpty())
            assertTrue(urls.all(::httpOk))
        }
        // The Store channel exposes both the All Games and the Wii U folders.
        fun entry(port: io.github.kalasyan.recompa.core.catalog.Port) = GameEntry(
            port = port,
            platformName = port.originalPlatform,
            typeName = port.type,
            coverUrl = null,
            status = PortStatus.NotInstalled,
        )
        val store = deckItemsFor(
            1,
            DashboardData(all = ports.map(::entry)),
            null,
            emptyMap(),
        )
        val ids = store.mapNotNull {
            when (it) {
                is DeckItem.Folder -> it.id
                is DeckItem.Setting -> it.id
                else -> null
            }
        }
        assertTrue("All Games folder", "store:all" in ids)
        assertTrue("Wii U folder", "platform:wiiu" in ids)
        val allGames = store.filterIsInstance<DeckItem.Folder>().first { it.id == "store:all" }
        // The real MC360 gamepad glyph — never a wordmark spelled out in the icon.
        assertEquals(io.github.kalasyan.recompa.R.drawable.nxe_allgames, allGames.iconRes)
    }

    @Test
    fun `every fixture platform maps to a real extracted console logo`() {
        val platforms = ports.map { it.originalPlatform }.distinct()
        assertTrue(platforms.size >= 20)
        for (id in platforms) {
            val icon = io.github.kalasyan.recompa.ui.nxe.platformIconFor(id)
            assertTrue("no logo for platform $id", icon != 0)
            // Real extracted marks only: never the deleted homemade generic icons.
            assertTrue(
                "logo for $id must be an art-book logo",
                icon != io.github.kalasyan.recompa.R.drawable.ic_empty_library,
            )
        }
        // Named guarantees from the acceptance list.
        assertEquals(
            io.github.kalasyan.recompa.R.drawable.logo_xbox360,
            io.github.kalasyan.recompa.ui.nxe.platformIconFor("xbox360"),
        )
        assertEquals(
            io.github.kalasyan.recompa.R.drawable.logo_wiiu,
            io.github.kalasyan.recompa.ui.nxe.platformIconFor("wiiu"),
        )
        assertEquals(
            io.github.kalasyan.recompa.R.drawable.logo_ports,
            io.github.kalasyan.recompa.ui.nxe.platformIconFor("something-new"),
        )
    }

    @Test
    fun `the coil image loader factory is implemented by the application`() {
        // NxeCoverImage must go through the globally registered fast-fail loader.
        assertTrue(
            "RecompaApplication must implement SingletonImageLoader.Factory",
            coil3.SingletonImageLoader.Factory::class.java.isAssignableFrom(
                io.github.kalasyan.recompa.RecompaApplication::class.java,
            ),
        )
    }
}
