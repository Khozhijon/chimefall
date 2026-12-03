package com.khozhijon.chimefall.model

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

/** Single source of truth for the machine: which tune, where the bars are, what just happened. */
class MachineState(private val machines: List<Machine>) {
    var index by mutableIntStateOf(0)
        private set

    val machine: Machine
        get() = machines[index]

    val tunes: List<Tune>
        get() = machines.map { it.tune }

    /** Where each bar is now. The composer's positions are the "tuned" ones. */
    val bars = mutableStateListOf<P>()

    var layoutVersion by mutableIntStateOf(0)
        private set

    var playing by mutableStateOf(false)
        private set

    /** Bumped for every new run, so the scene restarts the marble. */
    var run by mutableIntStateOf(0)
        private set

    var pours by mutableIntStateOf(0)
        private set

    var notesPlayed by mutableIntStateOf(0)
        private set

    var message by mutableStateOf("The machine was built for this tune. Drop the marble.")
        private set

    var puzzle by mutableStateOf(false)
        private set

    init {
        reset()
    }

    fun choose(i: Int) {
        if (i !in machines.indices || i == index) return
        index = i
        puzzle = false
        reset()
        message = "Built a new machine for ${machine.tune.title}."
    }

    private fun reset() {
        playing = false
        notesPlayed = 0
        bars.clear()
        bars.addAll(machine.bars.map { it.center })
        layoutVersion++
    }

    fun inPlace(i: Int): Boolean = (bars[i] - machine.bars[i].center).length < SNAP

    val misplaced: Int
        get() = bars.indices.count { !inPlace(it) }

    fun play() {
        notesPlayed = 0
        playing = true
        run++
        message = "Listen: every bounce is a note."
    }

    fun pour() {
        pours++
        message = "Loose marbles: real physics, your own accidental music."
    }

    /** Knock a few bars out of place; the tune breaks there until they are dragged back. */
    fun scramble(random: Random = Random.Default) {
        reset()
        puzzle = true
        bars.indices.shuffled(random).take(3).forEach { i ->
            val c = machine.bars[i].center
            val dx = (0.13f + random.nextFloat() * 0.07f) * (if (c.x < 0f) 1f else -1f)
            bars[i] = P(c.x + dx, c.y + (random.nextFloat() - 0.5f) * 0.08f)
        }
        layoutVersion++
        message = "Three bars slipped. Drag each back to its glowing outline."
    }

    fun repair() {
        reset()
        puzzle = false
        message = "Machine repaired."
    }

    /** Drag bar [i] by metres in the machine plane. Within [SNAP] of its tuned spot it is shown home. */
    fun drag(i: Int, dx: Float, dy: Float) {
        if (i !in bars.indices) return
        val moved = P((bars[i].x + dx).coerceIn(-0.9f, 0.9f), (bars[i].y + dy).coerceIn(0.6f, 2.2f))
        val wasHome = inPlace(i)
        bars[i] = moved
        layoutVersion++
        if (puzzle && !wasHome && inPlace(i)) {
            message = if (misplaced == 0) "All bars home. Drop the marble to hear it whole." else "Click! $misplaced to go."
        }
    }

    fun noteHit() {
        notesPlayed++
    }

    fun finished(missedAt: Int) {
        playing = false
        message =
            if (missedAt < 0) "That was ${machine.tune.title}, played by one falling marble."
            else "The tune broke at bar ${missedAt + 1}. Put it back and drop again."
    }

    companion object {
        const val SNAP = 0.06f
    }
}
