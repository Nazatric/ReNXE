package io.github.recompa.nxe.ui.nxe

import io.github.kalasyan.recompa.core.catalog.Fork
import io.github.kalasyan.recompa.core.catalog.Port
import io.github.kalasyan.recompa.core.catalog.Requirements
import io.github.kalasyan.recompa.core.install.PortStatus
import io.github.recompa.nxe.ui.nxe.deck.DeckItem
import io.github.recompa.nxe.ui.nxe.deck.clampDeckFocus
import io.github.recompa.nxe.ui.nxe.deck.deckKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Channel/state isolation — the on-device contract:
 *
 *  - every channel builds its own list; a Game Store group filter never leaks into
 *    My Games / Favorites / Downloads / System (the stale "6 of 6" / group-empty
 *    text on other channels must be impossible),
 *  - inside a group, index 0 is the first real game (no synthetic back tile),
 *  - each channel's persisted focus clamps into the current list (0 when empty),
 *  - empty states are channel-specific,
 *  - System tiles carry live On/Off state.
 */
class DeckChannelsTest {

    private fun game(id: String, platform: String = "nes", genre: String = "action") = GameEntry(
        port = Port(
            id = id,
            name = id,
            game = "Game $id",
            originalPlatform = platform,
            type = "Decompilation",
            forks = listOf(Fork(repo = "https://example.com/$id", assetPattern = "*.zip")),
            requirements = Requirements(listOf("arm64-v8a"), 26),
            genres = listOf(genre),
        ),
        platformName = platform,
        typeName = "Decompilation",
        coverUrl = null,
        status = PortStatus.NotInstalled,
    )

    private val data = DashboardData(
        all = listOf(game("a", "nes"), game("b", "nes"), game("c", "snes")),
        myGames = listOf(game("a")),
        favorites = listOf(game("c")),
        platformNames = mapOf("nes" to "Nintendo", "snes" to "Super NES"),
        genreCounts = listOf("action" to 3),
    )

    private val nesGroup = StoreFilter("platform:nes", platform = "nes", genre = null)

    /** Stable identity per tile kind: port id for games, the id/label for the rest. */
    private fun ids(items: List<DeckItem>) = items.map {
        when (it) {
            is DeckItem.Game -> it.entry.port.id
            is DeckItem.Folder -> it.id
            is DeckItem.Update -> it.update.entry.port.id
            is DeckItem.Download -> it.portId
            is DeckItem.Setting -> it.id
            is DeckItem.Empty -> it.label
        }
    }

    private fun settings(items: List<DeckItem>) = items.filterIsInstance<DeckItem.Setting>()

    // ---------------------------------------------------------------- store

    @Test
    fun groupViewStartsAtTheFirstRealGame() {
        val items = deckItemsFor(1, data, nesGroup, emptyMap())
        assertTrue("group view must not be empty", items.isNotEmpty())
        assertTrue("index 0 must be a real game", items.first() is DeckItem.Game)
        assertFalse(
            "the synthetic store:clear tile must be gone",
            items.any { it is DeckItem.Folder },
        )
        assertEquals(listOf("a", "b"), ids(items))
    }

    @Test
    fun storeRootListsFoldersFirst() {
        val items = deckItemsFor(1, data, null, emptyMap())
        assertTrue(items.first() is DeckItem.Folder)
        val folderIds = items.filterIsInstance<DeckItem.Folder>().map { it.id }
        assertEquals("store:all", folderIds.first())
        assertTrue(folderIds.contains("platform:nes"))
        assertTrue(folderIds.contains("platform:snes"))
        // Genres never clutter the main carousel — one dedicated entry.
        assertTrue(folderIds.none { it.startsWith("genre:") })
    }

    // ------------------------------------------------------------ isolation

    @Test
    fun groupFilterNeverLeaksIntoOtherChannels() {
        // Downloads & Updates with a group filter active: no group games, no group
        // text — the filter only ever applies to the Game Store itself.
        val downloads = deckItemsFor(3, data, nesGroup, emptyMap())
        assertTrue(downloads.none { it is DeckItem.Game })
        assertEquals("All games are up to date.", emptyHint(3, nesGroup))

        // My Games ignores the filter entirely.
        val myGames = deckItemsFor(0, data, nesGroup, emptyMap())
        assertEquals(listOf("a"), ids(myGames))

        // Favorites too.
        val favorites = deckItemsFor(2, data, nesGroup, emptyMap())
        assertEquals(listOf("c"), ids(favorites))
    }

    @Test
    fun eachChannelBuildsItsOwnList() {
        val myGames = ids(deckItemsFor(0, data, null, emptyMap()))
        val store = ids(deckItemsFor(1, data, null, emptyMap()))
        val favorites = ids(deckItemsFor(2, data, null, emptyMap()))
        assertEquals(listOf("a"), myGames)
        assertEquals(listOf("c"), favorites)
        assertTrue(store.containsAll(listOf("store:all", "platform:nes", "platform:snes")))
        assertTrue(store.none { it == "a" || it == "b" || it == "c" })
    }

    // -------------------------------------------------------- empty states

    @Test
    fun emptyStatesAreChannelSpecific() {
        assertEquals("No installed games yet — grab some from the Game Store.", emptyHint(0, null))
        assertEquals("The Game Store is empty.", emptyHint(1, null))
        assertEquals("No games in this group.", emptyHint(1, nesGroup))
        assertEquals("Pin games to Favorites from their details page.", emptyHint(2, null))
        assertEquals("All games are up to date.", emptyHint(3, null))
        assertEquals("Nothing here yet.", emptyHint(4, null))
        // A stale filter on another channel must NOT produce the group text.
        assertEquals("All games are up to date.", emptyHint(3, nesGroup))
        assertEquals("Pin games to Favorites from their details page.", emptyHint(2, nesGroup))
    }

    // -------------------------------------------------- Platforms | Genres

    @Test
    fun genresViewListsOneLabelRowPerGenreBehindTheToggle() {
        // The header toggle switches the deck to the Genres list: one Folder per
        // genre with its live count, no games, no price-tag glyph.
        val genres = deckItemsFor(1, data, StoreFilter("genre:list", platform = null, genre = null), emptyMap())
        val folders = genres.filterIsInstance<DeckItem.Folder>()
        assertEquals(listOf("genre:action"), folders.map { it.id })
        assertEquals("Action", folders.first().label)
        assertEquals("3 games", folders.first().sub)
        assertNull(folders.first().iconRes)
        assertTrue(genres.none { it is DeckItem.Game })

        // Picking a genre drills into its games through the same filter path.
        val picked = deckItemsFor(
            1, data, StoreFilter("genre:action", platform = null, genre = "action"), emptyMap(),
        )
        assertEquals(listOf("a", "b", "c"), ids(picked))
    }

    // ------------------------------------------------------------- focus

    @Test
    fun persistedFocusClampsIntoTheCurrentList() {
        assertEquals(0, clampDeckFocus(5, 0))
        assertEquals(0, clampDeckFocus(0, 3))
        assertEquals(2, clampDeckFocus(5, 3))
        assertEquals(0, clampDeckFocus(-4, 3))
        assertEquals(1, clampDeckFocus(1, 2))
    }

    // ----------------------------------------------------------- system

    @Test
    fun systemTilesCarryLiveState() {
        fun setting(items: List<DeckItem>, id: String) =
            settings(items).first { it.id == id }

        val off = deckItemsFor(
            4, data, null, emptyMap(),
            soundOn = false, oled = true,
        )
        assertEquals("Off", setting(off, "audio").sub)
        assertEquals("On", setting(off, "display").sub)
        assertTrue(setting(off, "storage").sub != null)
        assertTrue(setting(off, "refresh").sub != null)
        assertTrue(setting(off, "about").sub != null)

        val on = deckItemsFor(
            4, data, null, emptyMap(),
            soundOn = true, oled = false,
        )
        assertEquals("On", setting(on, "audio").sub)
        assertEquals("Off", setting(on, "display").sub)
    }

    @Test
    fun homeLauncherTileIsGone() {
        // ReNXE is a standalone game launcher, never a home screen: no launcher
        // tile, no frontend-mode preference, no manifest activity-alias.
        val items = deckItemsFor(4, data, null, emptyMap())
        assertTrue(settings(items).none { it.id == "launcher" })
        assertTrue(items.none { it is DeckItem.Folder && it.id == "launcher" })
    }

    // ------------------------------------------------------- no-cap contract

    @Test
    fun allGamesGroupContainsEveryGameWithNoCap() {
        // The on-device "1 of 100" defect: opening All Games must yield the
        // WHOLE catalog (894 in production) — never a take(100)-style cap.
        val big = DashboardData(all = (1..250).map { game("g$it") })
        val items = deckItemsFor(
            1, big, StoreFilter("store:all", platform = null, genre = null), emptyMap(),
        )
        assertEquals(250, items.size)
        assertTrue(items.all { it is DeckItem.Game })
        assertEquals("g1", ids(items).first())
        assertEquals("g250", ids(items).last())

        // …and the store-root folder advertises the same full count.
        val root = deckItemsFor(1, big, null, emptyMap())
        val allFolder = root.filterIsInstance<DeckItem.Folder>()
            .first { it.id == "store:all" }
        assertEquals("250 games", allFolder.sub)
    }

    @Test
    fun platformAndGenreGroupsStayFiltered() {
        val mixed = DashboardData(
            all = listOf(
                game("a", "nes", "action"),
                game("b", "nes", "rpg"),
                game("c", "snes", "action"),
            ),
        )
        val nes = deckItemsFor(
            1, mixed, StoreFilter("platform:nes", platform = "nes", genre = null),
            emptyMap(),
        )
        assertEquals(listOf("a", "b"), ids(nes))
        val action = deckItemsFor(
            1, mixed, StoreFilter("genre:action", platform = null, genre = "action"),
            emptyMap(),
        )
        assertEquals(listOf("a", "c"), ids(action))
    }

    // ------------------------------------------------- composition key contract

    @Test
    fun deckKeysAreStableIdentitiesNeverSlotIndexes() {
        val a = game("a")
        val b = game("b")
        assertEquals(
            "same game, same key (covers never restart on a window slide)",
            deckKey(DeckItem.Game(a)),
            deckKey(DeckItem.Game(a.copy(platformName = "renamed"))),
        )
        assertTrue(deckKey(DeckItem.Game(a)) != deckKey(DeckItem.Game(b)))
        assertEquals("folder:store:all", deckKey(DeckItem.Folder("store:all", "All", null, null)))
        assertEquals("setting:wallpaper", deckKey(DeckItem.Setting("wallpaper", "Wallpaper", null, 0)))
        // No cross-kind collision on equal ids.
        assertTrue(
            deckKey(DeckItem.Folder("x", "X", null, null)) !=
                deckKey(DeckItem.Setting("x", "X", null, 0)),
        )
        // Unique across a whole deck of games.
        val keys = (1..50).map { deckKey(DeckItem.Game(game("g$it"))) }
        assertEquals(50, keys.toSet().size)
    }

    // ------------------------------------------------------- genre structure

    @Test
    fun genresNeverClutterTheMainCarousel() {
        // The Game Store carousel = All Games + real console logos ONLY. Genres are
        // served by the unobtrusive Platforms | Genres header toggle (never fifteen
        // price-tag tiles), so no genre:* folder may ever appear in a deck.
        val root = deckItemsFor(1, data, null, emptyMap())
        val rootFolders = root.filterIsInstance<DeckItem.Folder>().map { it.id }
        assertTrue(rootFolders.contains("store:all"))
        assertTrue(rootFolders.none { it.startsWith("genre:") })

        // The StoreFilter mechanics still serve the Genres view behind the toggle.
        val action = deckItemsFor(
            1, data, StoreFilter("genre:action", platform = null, genre = "action"),
            emptyMap(),
        )
        // All three fixture games carry the default "action" genre.
        assertEquals(listOf("a", "b", "c"), ids(action))
    }
}
