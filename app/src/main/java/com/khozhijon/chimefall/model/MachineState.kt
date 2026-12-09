package com.khozhijon.chimefall.model

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** LISTEN: play a tune's machine. PUZZLE: repair one. COMPOSE: write a tune. BUILD: make your own contraption. AROUND: the tune's machine surrounds you. */
enum class Mode { LISTEN, PUZZLE, COMPOSE, BUILD, AROUND }

/** Single source of truth for the machine on the board: panels and the 3D scene both read it. */
class MachineState(context: Context, machines: List<Machine>) {
    private val prefs = context.getSharedPreferences("chimefall", Context.MODE_PRIVATE)
    private val library = mutableStateListOf<Machine>().apply { addAll(machines) }

    var mode by mutableStateOf(Mode.AROUND)
        private set

    var index by mutableIntStateOf(0)
        private set

    var level by mutableIntStateOf(0)
        private set

    /** The bars as they are now. */
    val bars = mutableStateListOf<Bar>()

    /** Where the bars belong, when the board holds a composed machine; empty in free build. */
    val tuned = mutableStateListOf<Bar>()

    /** Bumped when bars are added, removed or replaced; the scene rebuilds them. */
    var structureVersion by mutableIntStateOf(0)
        private set

    /** Bumped when bars only move or turn. */
    var layoutVersion by mutableIntStateOf(0)
        private set

    var playing by mutableStateOf(false)
        private set

    /** Bumped for every drop of the song marble, so the scene restarts it. */
    var run by mutableIntStateOf(0)
        private set

    var pours by mutableIntStateOf(0)
        private set

    var notesPlayed by mutableIntStateOf(0)
        private set

    var message by mutableStateOf("")
        private set

    /** LISTEN: some bars were knocked loose with the Scramble button. */
    var scrambled by mutableStateOf(false)
        private set

    /** PUZZLE: test drops used on this level, and whether it has been solved just now. */
    var drops by mutableIntStateOf(0)
    private var hints = 0
        private set

    var solved by mutableStateOf(false)
        private set

    var progressVersion by mutableIntStateOf(0)
        private set

    /** COMPOSE: the notes typed so far. */
    val draft = mutableStateListOf<Note>()

    var building by mutableStateOf(false)
        private set

    /** Bumped when a note should simply be sounded (a key press), with which one. */
    var previews by mutableIntStateOf(0)
        private set

    var previewDegree = 0
        private set

    /** BUILD: the selected bar and the note the next added bar will have. */
    var selected by mutableIntStateOf(-1)
        private set

    var nextDegree by mutableIntStateOf(0)
        private set

    val machine: Machine
        get() = if (mode == Mode.PUZZLE) byId(Levels.all[level].tuneId) else library[index.coerceIn(0, library.lastIndex)]

    val tunes: List<Tune>
        get() = library.map { it.tune }

    private fun byId(id: String) = library.first { it.tune.id == id }

    /** AROUND: how far each bar has slid down its stand, in metres; empty slots are home. */
    val sag = mutableStateListOf<Float>()

    var roomVersion by mutableIntStateOf(0)
        private set

    /** The note each bar in the room sounds now; a level by ear starts with some of them traded. */
    val voices = mutableStateListOf<Int>()

    /** PUZZLE: the bar last tapped, and the bar picked up to be traded; -1 for none. */
    var touched by mutableIntStateOf(-1)
        private set

    var picked by mutableIntStateOf(-1)
        private set

    /** Bumped when two bars trade notes, so the scene sounds them both. */
    var trades by mutableIntStateOf(0)
        private set

    var lastTrade = 0 to 0
        private set

    /** Bumped when the player asks to hear the song as it should be. */
    var songs by mutableIntStateOf(0)
        private set

    /** The bars keep their colours to themselves until the song is right. */
    val hidden: Boolean
        get() = mode == Mode.PUZZLE && !solved

    /** How many bars sound a wrong note. */
    val wrong: Int
        get() = voices.indices.count { voices[it] != machine.tune.notes.getOrNull(it)?.degree }

    /** A full run just reached the bowl. */
    var completed by mutableStateOf(false)
        private set

    init {
        draft.addAll(Codec.notes(prefs.getString("draft", null)) ?: emptyList())
        board(emptyList(), emptyList())
        resetRoom()
        message = AROUND_HELLO
    }

    /** The tune's machine surrounds the player: listening and the puzzle both happen in the room. */
    val inRoom: Boolean
        get() = mode == Mode.AROUND || mode == Mode.PUZZLE

    /** The bar the floating note points at, or -1 for the marble. */
    val guideBar: Int
        get() =
            when {
                mode == Mode.PUZZLE -> if (solved) -1 else if (picked >= 0) picked else touched
                mode == Mode.AROUND -> sag.indices.firstOrNull { !roomHome(it) } ?: -1
                else -> -1
            }

    /** The floating note in the room: what to do next, or null while the marble flies. */
    val guide: String?
        get() =
            when {
                !inRoom || playing -> null
                mode == Mode.PUZZLE ->
                    when {
                        solved -> "Solved!"
                        picked >= 0 -> "Now tap its partner"
                        touched >= 0 -> "Tap again to pick up"
                        drops == 0 -> "Tap the marble and listen"
                        else -> "Tap a bar to hear it"
                    }
                roomLoose > 0 -> "Pull this bar up"
                completed -> "Full circle!"
                else -> "Tap the marble to drop it"
            }

    fun roomHome(i: Int): Boolean = (sag.getOrNull(i) ?: 0f) < ROOM_SNAP

    val roomLoose: Int
        get() = sag.indices.count { !roomHome(it) }

    private fun resetRoom() {
        completed = false
        sag.clear()
        repeat(machine.tune.notes.size) { sag.add(0f) }
        voices.clear()
        voices.addAll(machine.tune.notes.map { it.degree })
        touched = -1
        picked = -1
        roomVersion++
    }

    /** Slide three bars down their stands; the first is the one straight ahead. */
    fun knockLoose() {
        if (mode != Mode.AROUND || playing) return
        resetRoom()
        for (i in listOf(1, sag.size / 2, sag.size - 3).distinct()) if (i in sag.indices) sag[i] = ROOM_SLIP
        roomVersion++
        message = (if (roomLoose == 1) "1 bar slid" else "$roomLoose bars slid") + " down. Pull each one up to its golden outline."
    }

    fun putBack() {
        if (mode != Mode.AROUND) return
        resetRoom()
        message = "All bars home."
    }

    /** Drag bar [i] up (positive) or down its stand. */
    fun lift(i: Int, up: Float) {
        if (!inRoom || i !in sag.indices || sag[i] == 0f) return
        sag[i] = (sag[i] - up).coerceIn(0.001f, ROOM_SLIP)
        roomVersion++
    }

    /** Let go close to the outline: the bar clicks home. */
    fun settle(i: Int) {
        if (!inRoom || i !in sag.indices || sag[i] == 0f || sag[i] >= ROOM_SNAP) return
        sag[i] = 0f
        roomVersion++
        message = if (roomLoose == 0) "Repaired. Drop the marble to hear it whole." else "Click! $roomLoose to go."
    }

    /** True when the marble can be dropped: the board holds a composed machine. */
    val hasSong: Boolean
        get() = mode == Mode.LISTEN

    fun inPlace(i: Int): Boolean = i in tuned.indices && (bars[i].center - tuned[i].center).length < SNAP

    /** The bar as drawn: close enough to its tuned spot, it is shown exactly home. */
    fun shown(i: Int): Bar = if (inPlace(i)) tuned[i] else bars[i]

    val misplaced: Int
        get() = tuned.indices.count { !inPlace(it) }

    private fun board(current: List<Bar>, home: List<Bar>) {
        playing = false
        notesPlayed = 0
        bars.clear()
        bars.addAll(current)
        tuned.clear()
        tuned.addAll(home)
        structureVersion++
        layoutVersion++
    }

    private fun showTune() {
        scrambled = false
        board(machine.bars, machine.bars)
    }

    fun switchTo(next: Mode) {
        if (next == mode) return
        mode = next
        selected = -1
        when (next) {
            Mode.LISTEN -> {
                if (library[index].bars.isEmpty()) index = 0
                showTune()
                message = "Pick a tune and drop the marble."
            }
            Mode.PUZZLE -> startLevel(firstUnsolved())
            Mode.COMPOSE -> {
                showDraft()
                message = "Tap at least 4 keys to write a tune, then press Build my machine."
            }
            Mode.AROUND -> {
                board(emptyList(), emptyList())
                resetRoom()
                message = AROUND_HELLO
            }
            Mode.BUILD -> {
                board(Codec.bars(prefs.getString("build", null)), emptyList())
                message = "Add bars, drag them anywhere, then pour marbles on your own machine."
            }
        }
    }

    // ---- listen ----

    fun choose(i: Int) {
        if ((mode != Mode.LISTEN && mode != Mode.AROUND) || i !in library.indices) return
        if (mode == Mode.LISTEN && library[i].bars.isEmpty()) {
            message = "That tune is too tangled for the flat board. Play it in Around you."
            return
        }
        index = i
        if (mode == Mode.AROUND) {
            board(emptyList(), emptyList())
            resetRoom()
        } else {
            showTune()
        }
        message = "Built the machine for ${machine.tune.title}."
    }

    fun scramble() {
        if (mode != Mode.LISTEN) return
        val moved = Levels.scramble(machine.bars, 3, run + structureVersion)
        board(machine.bars.mapIndexed { i, b -> b.copy(center = moved[i]) }, machine.bars)
        scrambled = true
        message = "Three bars slipped. Drag each back to its golden outline."
    }

    fun repair() {
        showTune()
        message = "Machine repaired."
    }

    fun play() {
        if ((!hasSong && !inRoom) || playing) return
        completed = false
        notesPlayed = 0
        playing = true
        if (mode == Mode.PUZZLE) drops++
        touched = -1
        picked = -1
        roomVersion++
        run++
        message = "Listen: every bounce is a note."
    }

    fun pour() {
        pours++
        message = "Loose marbles: real physics, your own accidental music."
    }

    fun noteHit() {
        notesPlayed++
    }

    fun finished(missedAt: Int) {
        if (!playing) return
        playing = false
        if (missedAt >= 0) {
            message = "The tune broke at bar ${missedAt + 1}. Put it back and drop again."
            return
        }
        if (mode == Mode.PUZZLE && wrong > 0) {
            message = "Not yet: " + (if (wrong == 1) "1 bar still sounds" else "$wrong bars still sound") + " wrong. Turn toward the wrong sound, then tap that bar twice."
            return
        }
        completed = inRoom
        if (mode == Mode.PUZZLE) {
            solved = true
            roomVersion++
            val stars = Levels.stars(drops, hints)
            if (stars > stars(level)) prefs.edit().putInt("ear_$level", stars).apply()
            progressVersion++
            message = "Solved! " + "★".repeat(stars) + "☆".repeat(3 - stars)
        } else {
            message = "That was ${machine.tune.title}, played by one falling marble."
        }
    }

    // ---- puzzle ----

    fun stars(i: Int): Int = prefs.getInt("ear_$i", 0)

    val totalStars: Int
        get() = Levels.all.indices.sumOf { stars(it) }

    private fun firstUnsolved(): Int = Levels.all.indices.firstOrNull { stars(it) == 0 } ?: 0

    fun startLevel(i: Int) {
        if (mode != Mode.PUZZLE || i !in Levels.all.indices) return
        level = i
        drops = 0
        hints = 0
        solved = false
        val l = Levels.all[i]
        board(emptyList(), emptyList())
        resetRoom()
        Levels.swaps(voices.toList(), l.swaps, l.seed, near = i == 0).forEach { (a, b) -> swap(a, b) }
        message =
            (if (l.swaps == 1) "Two bars have traded notes." else "${l.swaps} pairs of bars have traded notes.") +
                " Press Hear the song, then Drop the marble and turn to the wrong sound. Tap that bar twice, then tap the bar that has its note."
    }

    private fun swap(a: Int, b: Int) {
        val note = voices[a]
        voices[a] = voices[b]
        voices[b] = note
        roomVersion++
    }

    private fun trade(a: Int, b: Int) {
        swap(a, b)
        touched = -1
        picked = -1
        lastTrade = a to b
        trades++
    }

    /**
     * A tap on a bar in the room. By ear: one tap sounds it, a second tap picks it up, and a tap on
     * another bar then trades their notes. Returns false when the trade itself will make the sound.
     */
    fun tapBar(i: Int): Boolean {
        if (mode != Mode.PUZZLE || playing || solved || i !in voices.indices) return true
        when {
            picked == i -> {
                picked = -1
                touched = -1
                message = "Put back."
            }
            picked >= 0 -> {
                trade(picked, i)
                message = "Traded. Drop the marble to check."
                return false
            }
            touched == i -> {
                picked = i
                message = "Picked up. Now tap the bar that has its note."
            }
            else -> touched = i
        }
        roomVersion++
        return true
    }

    /** PUZZLE: hear the song as it should sound, from the front. */
    fun hearSong() {
        if (mode != Mode.PUZZLE || playing) return
        songs++
        message = "This is how it should sound."
    }

    /** PUZZLE: trade one wrong bar home. It costs a star. */
    fun hint() {
        if (mode != Mode.PUZZLE || playing || solved) return
        val (a, b) = Levels.fix(voices.toList(), machine.tune.notes.map { it.degree }) ?: return
        trade(a, b)
        hints++
        message = if (wrong == 0) "All notes home, for one star less. Drop the marble to hear it whole." else "One trade made, for a star. Listen for the rest."
    }

    // ---- moving bars (all modes with bars) ----

    /** Drag bar [i] by metres in the machine plane. */
    fun drag(i: Int, dx: Float, dy: Float) {
        if (i !in bars.indices) return
        val wasHome = inPlace(i)
        val b = bars[i]
        bars[i] = b.copy(center = Workshop.clampCenter(P(b.center.x + dx, b.center.y + dy)))
        if (mode == Mode.BUILD) {
            selected = i
            saveBuild()
        }
        layoutVersion++
        if (tuned.isNotEmpty() && !wasHome && inPlace(i)) {
            message = if (misplaced == 0) "All bars home. Drop the marble to hear it whole." else "Click! $misplaced to go."
        }
    }

    /** The drag ended: a bar let go close to its tuned spot clicks fully home. */
    fun release(i: Int) {
        if (i !in tuned.indices || (bars[i].center - tuned[i].center).length >= SNAP * 1.7f) return
        val wasLoose = bars[i].center != tuned[i].center
        bars[i] = tuned[i]
        layoutVersion++
        if (wasLoose) message = if (misplaced == 0) "All bars home. Drop the marble to hear it whole." else "Click! $misplaced to go."
    }

    // ---- compose ----

    fun key(degree: Int) {
        if (mode != Mode.COMPOSE || building || draft.size >= Composer.MAX_NOTES) return
        draft.add(Note(degree))
        saveDraft()
        preview(degree)
    }

    /** Make the last note long or short again. */
    fun hold() {
        val last = draft.lastOrNull() ?: return
        draft[draft.lastIndex] = last.copy(beats = if (last.beats > 1f) 1f else 1.8f)
        saveDraft()
    }

    fun undo() {
        if (draft.isNotEmpty()) draft.removeAt(draft.lastIndex)
        saveDraft()
    }

    fun clearDraft() {
        draft.clear()
        saveDraft()
    }

    private fun preview(degree: Int) {
        previewDegree = degree
        previews++
    }

    private fun saveDraft() {
        prefs.edit().putString("draft", Codec.notes(draft)).apply()
        if (mode == Mode.COMPOSE) showDraft()
    }

    /** While composing, the board shows the tune as a score: left to right, higher notes higher. */
    private fun showDraft() {
        val score =
            draft.mapIndexed { i, note ->
                val x = -0.7f + (i % 8) * 0.2f
                val y = (if (i < 8) 1.62f else 1.0f) + note.degree * 0.028f
                Bar(P(x, y), if (note.beats > 1f) 0f else 20f, Composer.barLength(note.degree), note.degree)
            }
        board(score, emptyList())
    }

    val canBuild: Boolean
        get() = draft.size >= MIN_NOTES && !building

    fun startBuilding(): Tune? {
        if (!canBuild) return null
        building = true
        message = "Working out where every bar must go…"
        return Tune(MY_ID, "My tune", "Written by you", MY_TEMPO, draft.toList())
    }

    /** The composer's answer, delivered on the main thread. */
    fun built(result: Machine?) {
        building = false
        if (result == null) {
            message = "That tune would not hang. Try a shorter one or change some notes."
            return
        }
        val at = library.indexOfFirst { it.tune.id == MY_ID }
        if (at >= 0) library[at] = result else library.add(result)
        prefs.edit().putString("mine", Codec.notes(result.tune.notes)).apply()
        mode = Mode.AROUND
        index = library.indexOfFirst { it.tune.id == MY_ID }
        board(emptyList(), emptyList())
        resetRoom()
        message = "Your machine is built. Drop the marble to hear your tune."
    }

    // ---- free build ----

    fun pickNote(degree: Int) {
        nextDegree = degree.coerceIn(0, 14)
        preview(nextDegree)
    }

    fun addBar() {
        if (mode != Mode.BUILD || bars.size >= Workshop.MAX_BARS) return
        val tilt = if (bars.size % 2 == 0) -28f else 28f
        bars.add(Bar(Workshop.freeSpot(bars), tilt, Composer.barLength(nextDegree), nextDegree))
        selected = bars.lastIndex
        preview(nextDegree)
        nextDegree = (nextDegree + 2) % 15
        changedStructure()
    }

    fun select(i: Int) {
        if (mode == Mode.BUILD && i in bars.indices) {
            selected = i
            layoutVersion++
        }
    }

    fun turn(degrees: Float) {
        val i = selected
        if (mode != Mode.BUILD || i !in bars.indices) return
        bars[i] = bars[i].copy(angle = Workshop.clampAngle(bars[i].angle + degrees))
        saveBuild()
        layoutVersion++
    }

    fun nudge(dx: Float, dy: Float) {
        if (selected in bars.indices) drag(selected, dx, dy)
    }

    fun removeSelected() {
        val i = selected
        if (mode != Mode.BUILD || i !in bars.indices) return
        bars.removeAt(i)
        selected = bars.lastIndex
        changedStructure()
    }

    fun clearBuild() {
        if (mode != Mode.BUILD) return
        bars.clear()
        selected = -1
        changedStructure()
    }

    private fun changedStructure() {
        saveBuild()
        structureVersion++
        layoutVersion++
    }

    private fun saveBuild() = prefs.edit().putString("build", Codec.bars(bars)).apply()

    companion object {
        /** AROUND: how far a knocked bar slides, and how close counts as home. */
        const val ROOM_SLIP = 0.34f
        const val ROOM_SNAP = 0.07f
        private const val AROUND_HELLO = "Tap the marble, then turn with it. Puzzle: find the wrong notes by ear."

        const val SNAP = 0.06f
        const val MIN_NOTES = 4
        const val MY_ID = "mine"
        const val MY_TEMPO = 0.45f

        /** The user's saved tune, if any, for composing at start-up. */
        fun savedTune(context: Context): Tune? =
            Codec.notes(context.getSharedPreferences("chimefall", Context.MODE_PRIVATE).getString("mine", null))
                ?.takeIf { it.size >= MIN_NOTES }
                ?.let { Tune(MY_ID, "My tune", "Written by you", MY_TEMPO, it) }
    }
}
