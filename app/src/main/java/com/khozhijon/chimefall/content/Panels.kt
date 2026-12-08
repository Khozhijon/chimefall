package com.khozhijon.chimefall.content

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Levels
import com.khozhijon.chimefall.model.MachineState
import com.khozhijon.chimefall.model.Mode
import com.khozhijon.chimefall.model.Workshop
import com.khozhijon.chimefall.scene.MachineScene
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

private val Ink = Color(0xFFF9F1E4)
private val Muted = Color(0xFFD1BFA6)
private val Gold = Color(0xFFFFD166)
private val Night = Color(0xFF1E120C)
private val Faint = Color(0x1FFFFFFF)
private val PanelBrush = Brush.verticalGradient(listOf(Color(0xF5452A1B), Color(0xF51F120C)))
private val GoldBrush = Brush.horizontalGradient(listOf(Color(0xFFFFE7A8), Color(0xFFF2B640)))

/** Note names by step of the scale, low C to high C. */
fun noteName(degree: Int): String = listOf("C", "D", "E", "F", "G", "A", "B")[degree % 7] + if (degree >= 14) "''" else if (degree >= 7) "'" else ""

private fun noteColor(degree: Int) = Color(MachineScene.NOTE_COLORS[degree % MachineScene.NOTE_COLORS.size])

@Composable
private fun Key(label: String, primary: Boolean = false, selected: Boolean = false, enabled: Boolean = true, small: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.clip(shape)
            .then(if (primary) Modifier.background(GoldBrush) else Modifier.background(if (selected) Color(0x40FFD166) else Faint))
            .border(2.dp, if (selected) Gold else Color(0x33FFFFFF), shape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.38f }
            .spatialHoverEffect()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (small) 18.dp else 23.dp, vertical = if (small) 9.dp else 13.dp)
    ) {
        Text(label, color = if (primary) Night else Ink, fontSize = if (small) 21.sp else 23.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** One key of the little keyboard: its note's colour, named for screen readers and automation. */
@Composable
private fun NoteKey(degree: Int, selected: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        Modifier.width(52.dp)
            .height(64.dp)
            .clip(shape)
            .background(noteColor(degree))
            .border(if (selected) 5.dp else 1.5.dp, if (selected) Color.White else Color(0x66000000), shape)
            .spatialHoverEffect()
            .semantics { contentDescription = "Note ${degree + 1}: ${noteName(degree)}" }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Text(noteName(degree), color = Night, fontSize = 19.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
    }
}

@Composable
private fun Keyboard(selected: Int = -1, onKey: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        for (d in 0..14) NoteKey(d, d == selected) { onKey(d) }
    }
}

/** The floating note beside the marble or the next loose bar. */
@Composable
fun GuideNote(state: MachineState?) {
    val shape = RoundedCornerShape(30.dp)
    Box(Modifier.width(360.dp).clip(shape).background(PanelBrush).border(3.dp, Gold, shape).padding(horizontal = 20.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        Text(state?.guide ?: " ", color = Gold, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
fun ControlPanel(state: MachineState?, onBuild: () -> Unit) {
    val shape = RoundedCornerShape(38.dp)
    Column(
        Modifier.width(980.dp).clip(shape).background(PanelBrush).border(2.dp, Color(0x99E9B949), shape).padding(horizontal = 34.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Chimefall", color = Gold, fontSize = 58.sp, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(16.dp))
            Text("choose a tune: its marble machine builds itself around you", color = Muted, fontSize = 20.sp, modifier = Modifier.weight(1f).padding(top = 12.dp))
            if (state != null) {
                @Suppress("UNUSED_VARIABLE") val v = state.progressVersion
                Text("★ ${state.totalStars} / ${Levels.all.size * 3}", color = Gold, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        if (state == null) {
            Text("Composing the machines…", color = Ink, fontSize = 24.sp)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Mode.AROUND to "Around you", Mode.PUZZLE to "Puzzle", Mode.COMPOSE to "Compose", Mode.LISTEN to "Board", Mode.BUILD to "Free build").forEach { (mode, label) ->
                Key(label, selected = state.mode == mode) { state.switchTo(mode) }
            }
        }
        when (state.mode) {
            Mode.LISTEN -> Listen(state)
            Mode.PUZZLE -> Puzzle(state)
            Mode.COMPOSE -> Compose(state, onBuild)
            Mode.BUILD -> Build(state)
            Mode.AROUND -> Around(state)
        }
    }
}

@Composable
private fun Message(state: MachineState) {
    Text(state.message, color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Medium)
}

@Composable
private fun Listen(state: MachineState) {
    state.tunes.chunked(4).forEachIndexed { row, tunes ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tunes.forEachIndexed { col, tune ->
                val i = row * 4 + col
                Key(tune.title, selected = i == state.index, small = true) { state.choose(i) }
            }
        }
    }
    Text("${state.machine.tune.credit}  ·  ${state.machine.bars.size} bars  ·  ${played(state.notesPlayed)}", color = Muted, fontSize = 20.sp)
    Message(state)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Key("Drop the marble", primary = true, enabled = !state.playing) { state.play() }
        Key("Pour marbles") { state.pour() }
        if (state.scrambled) Key("Repair") { state.repair() } else Key("Scramble") { state.scramble() }
    }
}

@Composable
private fun Around(state: MachineState) {
    state.tunes.chunked(4).forEachIndexed { row, tunes ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            tunes.forEachIndexed { col, tune ->
                val i = row * 4 + col
                Key(tune.title, selected = i == state.index, small = true) { state.choose(i) }
            }
        }
    }
    Text("${state.machine.tune.credit}  ·  ${state.machine.tune.notes.size} bars around you  ·  ${played(state.notesPlayed)}", color = Muted, fontSize = 20.sp)
    Message(state)
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Key("Drop the marble", primary = true, enabled = !state.playing) { state.play() }
        @Suppress("UNUSED_VARIABLE") val moved = state.roomVersion
        Key("Knock bars loose", enabled = !state.playing) { state.knockLoose() }
        if (state.roomLoose > 0) Key("Put them back", enabled = !state.playing) { state.putBack() }
    }
}

private fun count(n: Int, noun: String) = "$n $noun" + if (n == 1) "" else "s"

@Composable
private fun Puzzle(state: MachineState) {
    @Suppress("UNUSED_VARIABLE") val v = state.progressVersion
    @Suppress("UNUSED_VARIABLE") val moved = state.roomVersion
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Levels.all.forEachIndexed { i, level ->
            val stars = state.stars(i)
            Key("${i + 1}" + if (stars > 0) " " + "★".repeat(stars) else "", selected = i == state.level, small = true) { state.startLevel(i) }
        }
    }
    val level = Levels.all[state.level]
    Text("Level ${state.level + 1}: ${level.name}  ·  ${state.machine.tune.title}  ·  by ear: ${count(level.swaps, "pair")} traded  ·  ${count(state.drops, "drop")}", color = Muted, fontSize = 20.sp)
    Message(state)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Key("Drop the marble", primary = true, enabled = !state.playing) { state.play() }
        Key("Hear the song", enabled = !state.playing) { state.hearSong() }
        Key("Hint", enabled = !state.playing && !state.solved) { state.hint() }
        Key("Restart") { state.startLevel(state.level) }
        if (state.solved && state.level < Levels.all.lastIndex) Key("Next level", primary = true) { state.startLevel(state.level + 1) }
    }
}

@Composable
private fun Compose(state: MachineState, onBuild: () -> Unit) {
    Keyboard { state.key(it) }
    Text(
        if (state.draft.isEmpty()) "Your tune: nothing yet"
        else "Your tune (${state.draft.size} of ${Composer.MAX_NOTES}): " + state.draft.joinToString(" ") { noteName(it.degree) + if (it.beats > 1f) "–" else "" },
        color = Muted,
        fontSize = 18.sp,
    )
    Message(state)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Key(if (state.building) "Building…" else "Build my machine", primary = true, enabled = state.canBuild, onClick = onBuild)
        Key("Hold last note", enabled = state.draft.isNotEmpty()) { state.hold() }
        Key("Undo", enabled = state.draft.isNotEmpty()) { state.undo() }
        Key("Clear tune", enabled = state.draft.isNotEmpty()) { state.clearDraft() }
    }
}

@Composable
private fun Build(state: MachineState) {
    @Suppress("UNUSED_VARIABLE") val moved = state.layoutVersion
    val chosen = state.bars.getOrNull(state.selected)
    Keyboard(selected = state.nextDegree) { state.pickNote(it) }
    Text(
        "${state.bars.size} of ${Workshop.MAX_BARS} bars" + (chosen?.let { "  ·  selected: ${noteName(it.degree)}, tilt ${it.angle.toInt()}°" } ?: "") + "  ·  drag any bar to move it",
        color = Muted,
        fontSize = 18.sp,
    )
    Message(state)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Key("Add bar", primary = true, small = true, enabled = state.bars.size < Workshop.MAX_BARS) { state.addBar() }
        Key("Tilt left", small = true, enabled = chosen != null) { state.turn(12f) }
        Key("Tilt right", small = true, enabled = chosen != null) { state.turn(-12f) }
        Key("Remove bar", small = true, enabled = chosen != null) { state.removeSelected() }
        Key("Pour marbles", primary = true, small = true) { state.pour() }
        Key("Clear board", small = true, enabled = state.bars.isNotEmpty()) { state.clearBuild() }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Key("Move left", small = true, enabled = chosen != null) { state.nudge(-0.08f, 0f) }
        Key("Move right", small = true, enabled = chosen != null) { state.nudge(0.08f, 0f) }
        Key("Move up", small = true, enabled = chosen != null) { state.nudge(0f, 0.08f) }
        Key("Move down", small = true, enabled = chosen != null) { state.nudge(0f, -0.08f) }
        Text("", textAlign = TextAlign.Center)
    }
}

private fun played(n: Int) = if (n == 1) "1 note played" else "$n notes played"
