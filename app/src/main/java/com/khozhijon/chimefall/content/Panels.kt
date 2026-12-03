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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.khozhijon.chimefall.model.MachineState
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

private val Ink = Color(0xFFF9F1E4)
private val Muted = Color(0xFFD1BFA6)
private val Gold = Color(0xFFFFD166)
private val Night = Color(0xFF1E120C)
private val PanelBrush = Brush.verticalGradient(listOf(Color(0xF5452A1B), Color(0xF51F120C)))
private val GoldBrush = Brush.horizontalGradient(listOf(Color(0xFFFFE7A8), Color(0xFFF2B640)))

@Composable
private fun Key(label: String, primary: Boolean = false, selected: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.clip(shape)
            .then(if (primary) Modifier.background(GoldBrush) else Modifier.background(if (selected) Color(0x40FFD166) else Color(0x1FFFFFFF)))
            .border(2.dp, if (selected) Gold else Color(0x33FFFFFF), shape)
            .spatialHoverEffect()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 13.dp)
    ) {
        Text(label, color = if (primary) Night else Ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ControlPanel(state: MachineState?) {
    val shape = RoundedCornerShape(38.dp)
    Column(
        Modifier.width(960.dp).clip(shape).background(PanelBrush).border(2.dp, Color(0x99E9B949), shape).padding(horizontal = 36.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text("Chimefall", color = Gold, fontSize = 62.sp, fontFamily = FontFamily.Cursive, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(18.dp))
            Text("pick a tune, and the room builds the machine that plays it", color = Muted, fontSize = 20.sp, modifier = Modifier.padding(top = 14.dp))
        }
        if (state == null) {
            Text("Composing the machines…", color = Ink, fontSize = 24.sp)
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            state.tunes.forEachIndexed { i, tune -> Key(tune.title, selected = i == state.index) { state.choose(i) } }
        }
        Text(
            "${state.machine.tune.credit}  ·  ${state.machine.bars.size} bars  ·  ${state.notesPlayed} notes played",
            color = Muted,
            fontSize = 18.sp,
        )
        Text(state.message, color = Ink, fontSize = 23.sp, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Key("Drop the marble", primary = true, enabled = !state.playing) { state.play() }
            Key("Pour marbles") { state.pour() }
            if (state.puzzle) Key("Repair") { state.repair() } else Key("Scramble") { state.scramble() }
        }
    }
}
