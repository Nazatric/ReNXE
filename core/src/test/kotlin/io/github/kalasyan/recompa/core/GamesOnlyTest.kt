package io.github.kalasyan.recompa.core

import io.github.kalasyan.recompa.core.catalog.CatalogParser
import io.github.kalasyan.recompa.core.catalog.gamesOnly
import io.github.kalasyan.recompa.core.catalog.isNativeGamePort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GamesOnlyTest {
    private val mixed = """
        {
          "schema_version": 1,
          "generated_at": "2026-12-01T00:00:00Z",
          "ports": [
            {
              "id": "starship", "name": "Starship", "game": "Star Fox 64",
              "original_platform": "n64", "type": "decomp",
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "recomp-game", "name": "Recomp Game", "game": "Recomp Game",
              "original_platform": "switch", "type": "recomp",
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "source-game", "name": "Source Game", "game": "Source Game",
              "original_platform": "pc", "type": "source-port",
              "forks": [], "requirements": {"abi": [], "min_sdk": 26}
            },
            {
              "id": "collection", "name": "Duo Pack", "game": "Duo Pack",
              "original_platform": "n64", "type": "recomp", "kind": "collection",
              "games": [{"id": "a", "name": "Game A"}, {"id": "b", "name": "Game B"}],
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "emu-game", "name": "Emulated Game", "game": "Emulated Game",
              "original_platform": "ps2", "type": "emulator",
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "tool-app", "name": "Some Tool", "game": "Some Tool",
              "original_platform": "other", "type": "emulator-app",
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "port-builder", "name": "Port Builder", "game": "Port Builder",
              "original_platform": "other", "type": "emulator-app", "kind": "port-builder",
              "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
            },
            {
              "id": "recompa-app", "name": "Recompa", "game": "Recompa",
              "original_platform": "other", "type": "source-port",
              "forks": [], "requirements": {"abi": [], "min_sdk": 26}
            }
          ],
          "emulators": [{
            "id": "lemuroid", "name": "Lemuroid", "game": "Lemuroid",
            "original_platform": "nes", "type": "emulator-app",
            "forks": [], "requirements": {"abi": ["arm64-v8a"], "min_sdk": 24}
          }],
          "drivers": [{
            "id": "turnip", "name": "Turnip", "vendor": "K11MCH1", "gpus": ["adreno7xx"],
            "forks": []
          }],
          "gpus": [{"id": "adreno7xx", "name": "Adreno 7xx", "renderer_regex": "Adreno \\(TM\\) 7\\d\\d"}]
        }
    """.trimIndent()

    @Test
    fun keepsOnlyNativeGamePorts() {
        val index = CatalogParser.parse(mixed).gamesOnly()
        assertEquals(listOf("starship", "recomp-game", "source-game", "collection"), index.ports.map { it.id })
        assertTrue(index.ports.all { it.isNativeGamePort })
    }

    @Test
    fun stripsToolsEmulatorsAndDrivers() {
        val raw = CatalogParser.parse(mixed)
        val index = raw.gamesOnly()
        assertTrue(index.emulators.isEmpty())
        assertTrue(index.drivers.isEmpty())
        assertTrue(index.gpus.isEmpty())
        assertTrue(index.linkedPages.isEmpty())
        // The raw catalog really did carry them, and none of them survived the filter.
        assertTrue(raw.ports.any { it.id in setOf("emu-game", "tool-app", "port-builder") })
        assertTrue(index.ports.none { it.id in setOf("emu-game", "tool-app", "port-builder") })
    }

    @Test
    fun rejectsEveryNonGameKind() {
        val index = CatalogParser.parse(mixed)
        assertFalse(index.ports.first { it.id == "emu-game" }.isNativeGamePort)
        assertFalse(index.ports.first { it.id == "tool-app" }.isNativeGamePort)
        assertFalse(index.ports.first { it.id == "port-builder" }.isNativeGamePort)
        assertTrue(index.ports.first { it.id == "collection" }.isNativeGamePort)
        assertTrue(index.ports.first { it.id == "starship" }.isNativeGamePort)
        assertTrue(index.ports.first { it.id == "source-game" }.isNativeGamePort)
    }
}
