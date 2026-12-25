package app.mascota.widget

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** Beeps of an old handheld, made on the spot: no recordings. */
object Sounds {
    /** From one pitch to another, in Hz, during some milliseconds. 0 is silence. */
    private class Note(val from: Double, val to: Double, val ms: Int, val soft: Boolean = false, val noise: Double = 0.0)

    private const val RATE = 22050
    private val player = Executors.newSingleThreadExecutor()

    fun care(care: Care, species: Species) = play(when (care) {
        Care.FEED -> List(3) { listOf(Note(220.0, 160.0, 60, noise = .5), Note(0.0, 0.0, 90)) }.flatten() + Note(660.0, 880.0, 90)
        Care.PLAY -> listOf(Note(523.0, 523.0, 80), Note(659.0, 659.0, 80), Note(784.0, 784.0, 80), Note(1047.0, 1047.0, 140))
        Care.CLEAN -> List(6) { Note(500.0 + it * 130, 800.0 + it * 130, 55, soft = true) }
        Care.WALK -> listOf(392.0, 523.0, 659.0, 523.0, 587.0, 784.0).map { Note(it, it, 110) }
        Care.CUDDLE -> voice(species)
        Care.SLEEP -> listOf(Note(659.0, 659.0, 180, true), Note(523.0, 523.0, 180, true), Note(392.0, 392.0, 320, true))
        Care.CURE -> listOf(Note(440.0, 440.0, 90), Note(554.0, 554.0, 90), Note(659.0, 659.0, 90), Note(880.0, 880.0, 220))
        Care.TRICK -> listOf(Note(587.0, 587.0, 70), Note(784.0, 784.0, 70), Note(988.0, 988.0, 130))
        Care.PARTY -> listOf(523.0, 523.0, 659.0, 784.0, 659.0, 784.0, 1047.0).map { Note(it, it, 120) }
    })

    fun refuse() = play(listOf(Note(220.0, 220.0, 90), Note(0.0, 0.0, 40), Note(165.0, 165.0, 160)))
    fun tap() = play(listOf(Note(880.0, 880.0, 35)))
    fun hello(species: Species) = play(voice(species))

    private fun voice(species: Species) = when (species) {
        Species.DOG -> listOf(Note(420.0, 240.0, 90, noise = .25), Note(0.0, 0.0, 70), Note(460.0, 250.0, 110, noise = .25))
        Species.CAT -> listOf(Note(560.0, 860.0, 130, true), Note(860.0, 600.0, 260, true))
        Species.FISH -> listOf(Note(500.0, 900.0, 50, true), Note(0.0, 0.0, 50), Note(650.0, 1150.0, 50, true))
        Species.PONY -> List(5) { Note(1150.0 - it * 130, 950.0 - it * 130, 75, true) }
        Species.CLOUD -> listOf(Note(1800.0, 300.0, 90, noise = .3), Note(0.0, 0.0, 30), Note(90.0, 60.0, 260, noise = .5))
        Species.CAPYBARA -> listOf(Note(900.0, 1250.0, 110, true), Note(0.0, 0.0, 40), Note(950.0, 1400.0, 150, true))
    }

    private fun play(notes: List<Note>) = player.execute {
        try {
            val data = render(notes)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(data.size * 2).build()
            track.write(data, 0, data.size)
            track.play()
            Thread.sleep(data.size * 1000L / RATE + 60)
            track.release()
        } catch (e: Exception) {
            Log.w("Sounds", "No sound", e)
        }
    }

    private fun render(notes: List<Note>): ShortArray {
        val out = ArrayList<Short>()
        var phase = 0.0
        val random = Random(1)
        for (n in notes) {
            val count = n.ms * RATE / 1000
            for (i in 0 until count) {
                val t = i.toDouble() / count
                phase += (n.from + (n.to - n.from) * t) / RATE
                val wave = if (n.soft) sin(phase * 2 * PI) else if (phase % 1 < .5) .6 else -.6
                val mixed = wave * (1 - n.noise) + (random.nextDouble() * 2 - 1) * n.noise
                val edge = minOf(1.0, i / 60.0, (count - i) / 200.0)
                out += if (n.from == 0.0) 0 else (mixed * edge * .3 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        // A static track needs some length.
        while (out.size < 2000) out += 0
        return out.toShortArray()
    }
}
