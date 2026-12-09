package io.github.kalasyan.recompa.core.catalog

/**
 * The games-only view of the catalog this launcher ships.
 *
 * Recompa's `index.json` also carries content this app must never show: the Tools section
 * (emulator apps and on-device port builders), entries whose type is an *embedded* emulator,
 * and the separately published GPU drivers. This fork is strictly a native game port launcher,
 * so every ingestion path (see `data/CatalogRepository`) runs the catalog through [gamesOnly]
 * and only native game ports reach the UI.
 *
 * Native game ports are the catalog's `recomp` (recompilation), `decomp` (decompilation) and
 * source port types, plus collections (one APK that plays several games) — everything that is
 * not a tool, an emulator or a driver.
 */

/** Whether this port is a native game port rather than a tool, an emulator or a driver page. */
val Port.isNativeGamePort: Boolean
    get() = when {
        // Tools section: emulator apps (`emulator-app`) and on-device port builders.
        isEmulator -> false
        toolKind == Port.EMULATOR_KIND -> false
        toolKind == Port.PORT_BUILDER -> false
        // A port whose own type is an embedded emulator, not a native recompilation.
        type == Port.EMULATOR_KIND -> false
        // Recompa itself is never a game in this launcher.
        id in CatalogParser.HIDDEN_PORT_IDS -> false
        else -> true
    }

/**
 * This catalog with every non-game entry stripped: only [isNativeGamePort] ports remain, and
 * the emulators, drivers and GPU families lists are emptied so no other ingestion path can
 * surface them. Parsing stays untouched ([CatalogParser] still understands the full schema);
 * filtering happens here, once, where the app ingests the catalog.
 */
fun CatalogIndex.gamesOnly(): CatalogIndex = copy(
    ports = ports.filter { it.isNativeGamePort },
    emulators = emptyList(),
    drivers = emptyList(),
    gpus = emptyList(),
    linkedPages = emptyList(),
)
