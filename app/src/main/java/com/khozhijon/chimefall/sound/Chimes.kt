package com.khozhijon.chimefall.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import android.util.Log
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.ObjectAudioComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.audio.AudioPlayerController
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.core.math.Vector3

/**
 * The 15 chime notes (synthesized by tools/make_notes.py). Each note is played as spatial audio
 * from the bar that was struck; if that is unavailable it falls back to SoundPool. Every pitch has a
 * few voices used in turn, so a bar struck on the same pitch as an earlier one gets its own place in
 * the room and does not cut off the note still ringing from the other.
 *
 * Every played note is also written to the log with a timestamp, so the demo video's sound track can
 * be rebuilt from exactly what the app played.
 */
class Chimes(private val context: Context) {
    private val pool =
        SoundPool.Builder()
            .setMaxStreams(8)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            .build()

    private val ids = (0 until NOTES).map { pool.load(context, raw(it), 1) }
    private val emitters = mutableListOf<List<Entity>>()
    private val players = mutableListOf<List<AudioPlayerController>>()
    private val turn = IntArray(NOTES)
    private val resources = mutableListOf<AudioResource>()

    private fun raw(degree: Int): Int = context.resources.getIdentifier("note%02d".format(degree), "raw", context.packageName)

    fun attach(root: Entity) {
        try {
            val started = System.currentTimeMillis()
            repeat(NOTES) { degree ->
                val resource = AudioResource.load("note$degree", Uri.parse("android.resource://${context.packageName}/${raw(degree)}"), context)
                resources += resource
                val voices = List(VOICES) {
                    Entity().also { emitter ->
                        emitter.components.set(ObjectAudioComponent())
                        root.addChild(emitter)
                    }
                }
                emitters += voices
                players += voices.map { it.prepareAudio(resource) }
            }
            Log.i("Chimefall", "spatial notes ready in ${System.currentTimeMillis() - started} ms")
        } catch (e: Throwable) {
            players.clear()
            Log.w("Chimefall", "spatial audio unavailable: $e")
        }
    }

    fun play(degree: Int, at: Vector3, volume: Float = 1f) {
        val d = degree.coerceIn(0, NOTES - 1)
        Log.i("Chimefall", "note $d ${System.currentTimeMillis()} $volume ${at.x} ${at.z}")
        val voice = turn[d]
        val player = players.getOrNull(d)?.get(voice)
        if (player == null) {
            pool.play(ids[d], volume, volume, 1, 0, 1f)
            return
        }
        try {
            turn[d] = (voice + 1) % VOICES
            emitters[d][voice].components[TransformComponent::class.java]?.position = at
            player.setVolume(volume)
            player.stop()
            player.play()
        } catch (e: Throwable) {
            Log.w("Chimefall", "spatial note failed, played flat: $e")
            pool.play(ids[d], volume, volume, 1, 0, 1f)
        }
    }

    fun release() {
        players.flatten().forEach { runCatching { it.close() } }
        resources.forEach { runCatching { it.close() } }
        pool.release()
    }

    private companion object {
        const val NOTES = 15
        const val VOICES = 3
    }
}
