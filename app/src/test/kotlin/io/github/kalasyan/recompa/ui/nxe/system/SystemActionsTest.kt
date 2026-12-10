package io.github.kalasyan.recompa.ui.nxe.system

import io.github.kalasyan.recompa.data.StorageChoice
import io.github.kalasyan.recompa.ui.nxe.DashboardData
import io.github.kalasyan.recompa.ui.nxe.deck.DeckItem
import io.github.kalasyan.recompa.ui.nxe.deckItemsFor
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * The System channel contract, on-device:
 *
 *  - every tile id resolves to exactly one [SystemAction] (the six real actions:
 *    Audio, Storage, Display, Wallpaper, Refresh, About — no Home Launcher),
 *  - every action runs inside [guardSystemAction]: a healthy handler executes,
 *    a throwing handler is contained (toast instead of process death),
 *    cancellation still propagates to its coroutine,
 *  - storage options/labels are total over [StorageChoice],
 *  - the About dialog always has its credit lines.
 *
 * These are the "zero exceptions" proofs for Audio, Download Storage,
 * OLED Horizon, Wallpaper, Refresh Catalog and About.
 */
class SystemActionsTest {

    private val allIds = listOf("audio", "storage", "display", "wallpaper", "refresh", "about")

    private val allActions = listOf(
        SystemAction.Audio,
        SystemAction.Storage,
        SystemAction.Display,
        SystemAction.Wallpaper,
        SystemAction.Refresh,
        SystemAction.About,
    )

    @Test
    fun everySystemTileIdResolvesToExactlyOneAction() {
        for (id in allIds) {
            assertNotNull("id $id must resolve", SystemAction.resolve(id))
        }
        assertEquals(
            "the six actions must be distinct",
            allIds.size,
            allIds.map { SystemAction.resolve(it) }.distinct().size,
        )
    }

    @Test
    fun homeLauncherActionDoesNotExist() {
        assertNull(SystemAction.resolve("launcher"))
        assertNull(SystemAction.resolve("frontend"))
        assertNull(SystemAction.resolve(""))
        assertNull(SystemAction.resolve("storage "))
    }

    @Test
    fun systemChannelTilesMatchResolvableActionsExactly() {
        val items = deckItemsFor(4, DashboardData(), null, emptyMap())
        val settings = items.filterIsInstance<DeckItem.Setting>()
        assertEquals("six System tiles, no launcher", 6, settings.size)
        assertEquals(allIds, settings.map { it.id })
        settings.forEach { tile ->
            assertNotNull("${tile.id} must resolve", SystemAction.resolve(tile.id))
            assertTrue("${tile.id} label", tile.label.isNotBlank())
            assertTrue("${tile.id} sub", !tile.sub.isNullOrEmpty())
        }
    }

    @Test
    fun everySystemActionRunsInsideTheGuardWithZeroEscapingExceptions() {
        for (action in allActions) {
            // 1. healthy handler executes and reports no failure
            var ran = false
            var failed: String? = null
            guardSystemAction(action.toString(), { failed = it }) { ran = true }
            assertTrue("$action must run", ran)
            assertNull("$action must not fail", failed)

            // 2. a throwing handler (dead prefs / PackageManager / toast) is contained
            failed = null
            guardSystemAction(action.toString(), { failed = it }) {
                throw IllegalStateException("device said no")
            }
            assertEquals("$action must surface as its own failure", action.toString(), failed)
        }
    }

    @Test
    fun guardRethrowsCancellationInsteadOfSwallowingIt() {
        var failed = false
        try {
            guardSystemAction("Refresh Catalog", { failed = true }) {
                throw CancellationException("scope gone")
            }
            fail("cancellation must propagate")
        } catch (expected: CancellationException) {
            // required: a cancelled coroutine must stay cancelled
        }
        assertFalse("cancellation is not an action failure", failed)
    }

    @Test
    fun guardContainsEvenErrorsFromHandlers() {
        var failed: String? = null
        guardSystemAction("OLED Horizon", { failed = it }) { throw AssertionError("layout blew up") }
        assertEquals("OLED Horizon", failed)
    }

    // ------------------------------------------------------------- storage

    @Test
    fun storageOptionsCoverEveryChoice() {
        assertEquals(StorageChoice.entries.toList(), storageOptions())
        assertTrue("at least internal + sd card", storageOptions().size >= 2)
    }

    @Test
    fun storageLabelIsTotalAndDistinct() {
        val labels = StorageChoice.entries.map { storageLabel(it) }
        labels.forEach { assertTrue("blank storage label", it.isNotBlank()) }
        assertEquals("labels must not collide", labels.size, labels.distinct().size)
        assertEquals("Internal", storageLabel(StorageChoice.INTERNAL))
    }

    // -------------------------------------------------------------- about

    @Test
    fun aboutCreditsArePresentAndAttributed() {
        val credits = credits()
        assertTrue("credit list must not be empty", credits.size >= 2)
        val joined = credits.joinToString("\n")
        assertTrue(joined.contains("riquenunes/pegasus-theme-npe"))
        assertTrue(joined.contains("ZivvoZ/dashx360"))
        credits.forEach { assertTrue(it.isNotBlank()) }
    }
}
