package io.github.kalasyan.recompa.ui.nxe.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import io.github.kalasyan.recompa.R

/**
 * The dashboard's sound board: every cue is the **real** NXE sound extracted from
 * `joecons97/Nostalgic-Xenia-Dashboard/Assets/Audio` WAV clips, converted to Ogg Vorbis
 * (`tools/convert_nxe_assets.py`) and played through a low-latency SoundPool —
 * no synthetic beeps.
 *
 * | cue                | source wav          | used for                          |
 * |--------------------|---------------------|-----------------------------------|
 * | select / back      | select.wav/back.wav | A and B presses, pill taps        |
 * | focus              | focus.wav           | tile focus crossing               |
 * | unfold             | panel-unfold.wav    | deck rebuild (store sub-filter)   |
 * | blade1/2/3         | BladeSwitch_*.wav   | Guide tab moves (random pick)     |
 * | channel_up/down    | snd_channel*.wav   | vertical channel switching        |
 * | panel_left/right   | snd_panel*.wav      | horizontal tile gliding           |
 * | hud_open/close     | HUD_open/close.wav  | Guide open / close                |
 * | vk_focus/select    | vk_*.wav            | Quick Search keyboard focus/enter |
 */
object NxeSound {
    @Volatile var enabled: Boolean = true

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
        val res = context.applicationContext.resources
        for ((name, raw) in RAWS) {
            val id = p.load(res, raw, 1)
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

    /** Guide tab moves pick one of the three BladeSwitch clips, like the original. */
    fun playBladeSwitch() {
        play(listOf("blade1", "blade2", "blade3").random())
    }

    private val RAWS: List<Pair<String, Int>> = listOf(
        "select" to R.raw.nxe_select,
        "back" to R.raw.nxe_back,
        "focus" to R.raw.nxe_focus,
        "unfold" to R.raw.nxe_unfold,
        "blade1" to R.raw.nxe_blade1,
        "blade2" to R.raw.nxe_blade2,
        "blade3" to R.raw.nxe_blade3,
        "channel_up" to R.raw.nxe_channel_up,
        "channel_down" to R.raw.nxe_channel_down,
        "panel_left" to R.raw.nxe_panel_left,
        "panel_right" to R.raw.nxe_panel_right,
        "hud_open" to R.raw.nxe_hud_open,
        "hud_close" to R.raw.nxe_hud_close,
        "vk_focus" to R.raw.nxe_vk_focus,
        "vk_select" to R.raw.nxe_vk_select,
    )
}
