package io.github.recompa.nxe.ui.nxe

import io.github.kalasyan.recompa.install.InstallPhase
import io.github.recompa.nxe.BuildConfig
import io.github.recompa.nxe.ui.nxe.deck.DeckItem
import io.github.kalasyan.recompa.data.StorageChoice
import io.github.recompa.nxe.R

/**
 * The channel → deck list mapping: every channel builds its own list from
 * [DashboardData], so a Game Store group filter can never leak into My Games /
 * Favorites / Downloads / System, and each channel's focus clamps into its own
 * current list. Pure JVM — unit-tested directly (`DeckChannelsTest`).
 *
 * The Game Store carousel is exactly what the spec demands: **All Games** with the
 * real MC360 game-library glyph (one tile, full catalog count — never a take(100)
 * cap) plus one real console-logo tile per platform. Genres are not fifteen
 * price-tag tiles; they stay behind the `Platforms | Genres` header toggle
 * (Milestone 4/5), with the [StoreFilter] mechanics ready here.
 */

/** A filter inside the Game Store channel (platform/genre folders, NXE-style). */
internal data class StoreFilter(val id: String, val platform: String?, val genre: String?)

/** Builds the deck for [channel] (0 My Games … 4 System). */
internal fun deckItemsFor(
    channel: Int,
    data: DashboardData,
    storeFilter: StoreFilter?,
    phases: Map<String, InstallPhase>,
    soundOn: Boolean = true,
    oled: Boolean = false,
    downloadStorage: StorageChoice = StorageChoice.INTERNAL,
    wallpaper: Int = 0,
): List<DeckItem> = when (channel) {
    0 -> data.myGames.map { DeckItem.Game(it) }
    1 -> {
        if (storeFilter == null) {
            val folders = mutableListOf<DeckItem.Folder>()
            folders += DeckItem.Folder(
                id = "store:all",
                label = "All Games",
                sub = "${data.all.size} games",
                // The real MC360 gamepad glyph (benderthemes icon-gamelib) — never
                // a wordmark spelled out inside the icon.
                iconRes = R.drawable.nxe_allgames,
                accent = true,
            )
            data.all.groupingBy { it.port.originalPlatform }.eachCount()
                .entries.sortedBy { it.key }
                .forEach { (platformId, count) ->
                    folders += DeckItem.Folder(
                        id = "platform:$platformId",
                        label = data.platformNames[platformId] ?: platformId,
                        sub = "$count games",
                        iconRes = platformIconFor(platformId),
                    )
                }
            folders
        } else if (storeFilter.id == "genre:list") {
            // The Genres half of the header toggle: one row per genre with its
            // live count — no price-tag glyphs, no repeated wordmark tiles.
            data.genreCounts.map { (genre, count) ->
                DeckItem.Folder(
                    id = "genre:$genre",
                    label = genre.replaceFirstChar { it.uppercase() },
                    sub = "$count games",
                    iconRes = null,
                )
            }
        } else {
            // No synthetic "back" tile: index 0 is the first real game of the group.
            // "All Games" maps the FULL catalog directly — no filter, no cap of any
            // kind; the deck itself is windowed by TileDeck, so 894 games stay 894.
            val group = if (storeFilter.id == "store:all") {
                data.all
            } else {
                data.all.filter { entry ->
                    (storeFilter.platform == null ||
                        entry.port.originalPlatform == storeFilter.platform) &&
                        (storeFilter.genre == null ||
                            entry.port.genres.contains(storeFilter.genre))
                }
            }
            group.map { DeckItem.Game(it) }
        }
    }
    2 -> data.favorites.map { DeckItem.Game(it) }
    3 -> {
        val active = phases.filterValues { it !is InstallPhase.Idle }
            .entries.sortedBy { it.key }
        val downloads = active.mapNotNull { (portId, phase) ->
            val entry = data.all.firstOrNull { it.port.id == portId } ?: return@mapNotNull null
            DeckItem.Download(entry = entry, portId = portId, phase = phase)
        }
        val updates = data.updates.map { DeckItem.Update(it) }
        buildList {
            if (data.updates.isNotEmpty()) {
                add(
                    DeckItem.Folder(
                        id = "update_all",
                        label = "Update All",
                        sub = "${data.updates.size} ready",
                        iconRes = R.drawable.nxe_update,
                        accent = true,
                    ),
                )
            }
            addAll(downloads)
            addAll(updates)
        }
    }
    // Every System tile carries live state (or an action cue) right on the face.
    else -> listOf(
        DeckItem.Setting("audio", "Audio", if (soundOn) "On" else "Off", R.drawable.nxe_sys_audio),
        DeckItem.Setting(
            "storage", "Download Storage", storageLabel(downloadStorage), R.drawable.nxe_sys_storage,
        ),
        DeckItem.Setting(
            "display", "OLED Horizon", if (oled) "On" else "Off", R.drawable.nxe_sys_display,
        ),
        DeckItem.Setting(
            "wallpaper", "Wallpaper", "${wallpaper + 1} of $WALLPAPER_COUNT", R.drawable.nxe_themes,
        ),
        DeckItem.Setting(
            "refresh", "Refresh Catalog", "Check now", R.drawable.nxe_sys_refresh,
        ),
        DeckItem.Setting(
            "about", "About / Credits", BuildConfig.VERSION_NAME, R.drawable.nxe_sys_about,
        ),
    )
}

/** Number of shipped, luminance-verified wallpapers (see tools/import_assets.py). */
internal const val WALLPAPER_COUNT = 9

private fun storageLabel(choice: StorageChoice): String = when (choice) {
    StorageChoice.INTERNAL -> "Internal storage"
    StorageChoice.SD -> "SD card"
}

/**
 * Crisp real console logo per platform id — the exact art-book rasterizations
 * shipped by `tools/rasterize_logos.mjs`. Unknown ids fall back to the real
 * `ports` mark; the platform's display name always ships as the tile label.
 */
internal fun platformIconFor(platformId: String): Int {
    val id = platformId.lowercase()
    EXACT_LOGOS[id]?.let { return it }
    return when {
        id.startsWith("ps") -> R.drawable.logo_psx // any newer PlayStation
        id.startsWith("xbox") -> R.drawable.logo_xbox
        else -> R.drawable.logo_ports // the real `ports` mark
    }
}

/** The NXE background for a wallpaper slot: the nine luminance-verified skies. */
internal fun wallpaperRes(index: Int): Int = when (index) {
    1 -> R.drawable.nxe_wall_2
    2 -> R.drawable.nxe_wall_3
    3 -> R.drawable.nxe_wall_4
    4 -> R.drawable.nxe_wall_5
    5 -> R.drawable.nxe_wall_6
    6 -> R.drawable.nxe_wall_7
    7 -> R.drawable.nxe_wall_8
    8 -> R.drawable.nxe_wall_9
    else -> R.drawable.nxe_wall_1
}

/**
 * Per-channel empty states: a group filter only ever affects the Game Store, so a
 * stale filter can no longer stamp "No games in this group." onto other channels.
 */
internal fun emptyHint(channel: Int, filter: StoreFilter?): String = when {
    channel == 1 && filter != null -> "No games in this group."
    channel == 0 -> "No installed games yet — grab some from the Game Store."
    channel == 1 -> "The Game Store is empty."
    channel == 2 -> "Pin games to Favorites from their details page."
    channel == 3 -> "All games are up to date."
    else -> "Nothing here yet."
}

/**
 * The closed set of rasterized art-book logo drawables [platformIconFor] may ever
 * return — the unit test asserts membership, so a homemade glyph can never slip in.
 */
internal val artBookLogos: Set<Int>
    get() = EXACT_LOGOS.values.toSet()

/** Exact platform id -> art-book logo drawable. */
private val EXACT_LOGOS: Map<String, Int> = mapOf(
    "nes" to R.drawable.logo_nes, "snes" to R.drawable.logo_snes,
    "sfc" to R.drawable.logo_sfc, "famicom" to R.drawable.logo_famicom,
    "n64" to R.drawable.logo_n64, "gc" to R.drawable.logo_gc,
    "gamecube" to R.drawable.logo_gc, "wii" to R.drawable.logo_wii,
    "wiiu" to R.drawable.logo_wiiu, "switch" to R.drawable.logo_switch,
    "switch2" to R.drawable.logo_switch, "gb" to R.drawable.logo_gb,
    "gbc" to R.drawable.logo_gbc, "gba" to R.drawable.logo_gba,
    "nds" to R.drawable.logo_nds, "ds" to R.drawable.logo_nds,
    "3ds" to R.drawable.logo_n3ds, "n3ds" to R.drawable.logo_n3ds,
    "virtual" to R.drawable.logo_virtualboy, "virtualboy" to R.drawable.logo_virtualboy,
    "ps1" to R.drawable.logo_psx, "psx" to R.drawable.logo_psx,
    "ps2" to R.drawable.logo_ps2, "ps3" to R.drawable.logo_ps3,
    "ps4" to R.drawable.logo_ps4, "ps5" to R.drawable.logo_psx,
    "psp" to R.drawable.logo_psp, "psvita" to R.drawable.logo_psvita,
    "xbox" to R.drawable.logo_xbox, "xbox360" to R.drawable.logo_xbox360,
    "dc" to R.drawable.logo_dreamcast, "dreamcast" to R.drawable.logo_dreamcast,
    "saturn" to R.drawable.logo_saturn, "genesis" to R.drawable.logo_megadrive,
    "megadrive" to R.drawable.logo_megadrive, "scd" to R.drawable.logo_segacd,
    "segacd" to R.drawable.logo_segacd, "32x" to R.drawable.logo_sega32x,
    "mastersystem" to R.drawable.logo_mastersystem, "gamegear" to R.drawable.logo_gamegear,
    "pc" to R.drawable.logo_pc, "win" to R.drawable.logo_windows,
    "windows" to R.drawable.logo_windows, "dos" to R.drawable.logo_dos,
    "mac" to R.drawable.logo_macintosh, "macos" to R.drawable.logo_macintosh,
    "linux" to R.drawable.logo_desktop, "steam" to R.drawable.logo_steam,
    "epic" to R.drawable.logo_epic,
    "arcade" to R.drawable.logo_arcade, "mame" to R.drawable.logo_mame,
    "fbneo" to R.drawable.logo_fbneo, "fba" to R.drawable.logo_fba,
    "neogeo" to R.drawable.logo_neogeo, "cp" to R.drawable.logo_cps1,
    "cps" to R.drawable.logo_cps1, "cps1" to R.drawable.logo_cps1,
    "3do" to R.drawable.logo_3do, "jag" to R.drawable.logo_atarijaguar,
    "jaguar" to R.drawable.logo_atarijaguar, "atari" to R.drawable.logo_atari2600,
    "cdi" to R.drawable.logo_cdimono1, "odyssey" to R.drawable.logo_odyssey2,
    "odyssey2" to R.drawable.logo_odyssey2, "channelf" to R.drawable.logo_channelf,
    "amiga" to R.drawable.logo_amiga, "tg16" to R.drawable.logo_tg16,
    "pcengine" to R.drawable.logo_pcengine, "wonderswan" to R.drawable.logo_wonderswan,
    "ngpc" to R.drawable.logo_ngpc, "pico8" to R.drawable.logo_pico8,
    // Neo Geo Pocket Color under every id the live catalog has ever used —
    // never the generic `logo_ports` fallback.
    "ngp" to R.drawable.logo_ngpc, "neogeopocket" to R.drawable.logo_ngpc,
    "neogeopocketcolor" to R.drawable.logo_ngpc, "neo_geo_pocket" to R.drawable.logo_ngpc,
    "zxspectrum" to R.drawable.logo_zxspectrum, "msx" to R.drawable.logo_msx,
    "c64" to R.drawable.logo_c64, "apple2" to R.drawable.logo_apple2,
    "scummvm" to R.drawable.logo_scummvm,
    "other" to R.drawable.logo_ports, "unknown" to R.drawable.logo_ports,
)
