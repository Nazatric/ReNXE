package io.github.recompa.nxe.ui.nxe.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.github.recompa.nxe.R

/**
 * The dashboard's sound board: every cue is a real Xbox 360 dashboard sound converted
 * to Ogg Vorbis by `tools/import_assets.py` (benderthemes DHT-Verified MC360 Blades,
 * pegasus-theme-npe, dashx360) and played through a low-latency SoundPool — no
 * synthetic beeps anywhere.
 *
 * | cue            | source                                     | used for                    |
 * |----------------|--------------------------------------------|-----------------------------|
 * | select/confirm | bender `select`, dashx360 `blades-select`  | A presses, pill taps        |
 * | back           | pegasus `back`                             | B presses, closing          |
 * | focus          | pegasus `focus`                            | tile focus crossing         |
 * | channel_up/dn  | pegasus `channel-up/down`                  | vertical channel switching  |
 * | panel_left/rt  | pegasus `panel-left/right`                 | horizontal tile gliding     |
 * | panel_unfold   | pegasus `panel-unfold`                     | deck rebuild (sub-filter)   |
 * | blade_switch   | dashx360 `blade-switch-2`                  | Guide tab moves             |
 * | hud_open/close | bender verified `guide_open/close`         | Guide open / close          |
 * | guide_select   | dashx360 `guide-select`                    | Guide row focus             |
 * | guide_back     | dashx360 `guide-back`                      | Guide back                  |
 * | menu_open      | dashx360 `blades-menu-open`                | Start menu                  |
 */
object NxeSound {
    @Volatile
    var enabled: Boolean = true

    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val loaded = HashSet<Int>()

    fun init(context: Context) {
        if (pool != null) return
        val p = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
        pool = p
        for ((name, raw) in RAWS) {
            val id = p.load(context, raw, 1)
            ids[name] = id
            p.setOnLoadCompleteListener { _, sampleId, _ ->
                synchronized(loaded) { loaded.add(sampleId) }
            }
        }
    }

    /** Plays the cue [name] (`"select"`, `"channel_up"`, …) if sounds are on. */
    fun play(name: String) {
        if (!enabled) return
        val p = pool ?: return
        val id = ids[name] ?: return
        synchronized(loaded) {
            if (id !in loaded) return
        }
        p.play(id, 0.55f, 0.55f, 1, 0, 1f)
    }

    /** Guide tab moves use the real dashx360 blade-switch cue. */
    fun playBladeSwitch() {
        play("blade_switch")
    }

    private val RAWS: List<Pair<String, Int>> = listOf(
        "select" to R.raw.nxe_select,
        "confirm" to R.raw.nxe_confirm,
        "back" to R.raw.nxe_back,
        "focus" to R.raw.nxe_focus,
        "channel_up" to R.raw.nxe_channel_up,
        "channel_down" to R.raw.nxe_channel_down,
        "panel_left" to R.raw.nxe_panel_left,
        "panel_right" to R.raw.nxe_panel_right,
        "panel_unfold" to R.raw.nxe_panel_unfold,
        "blade_switch" to R.raw.nxe_blade_switch,
        "hud_open" to R.raw.nxe_hud_open,
        "hud_close" to R.raw.nxe_hud_close,
        "guide_select" to R.raw.nxe_guide_select,
        "guide_back" to R.raw.nxe_guide_back,
        "menu_open" to R.raw.nxe_menu_open,
    )
}
