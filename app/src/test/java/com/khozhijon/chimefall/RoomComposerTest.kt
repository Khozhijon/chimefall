package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.MachineState
import com.khozhijon.chimefall.model.Note
import com.khozhijon.chimefall.model.RoomComposer
import com.khozhijon.chimefall.model.Tune
import com.khozhijon.chimefall.model.Tunes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomComposerTest {
    @Test
    fun everyBundledTuneSurroundsTheListener() {
        for (tune in Tunes.all) {
            val m = RoomComposer.build(tune)
            assertEquals(tune.notes.size, m.bars.size)
            for (i in m.bars.indices) {
                val hit = m.flights[i].at(m.flights[i].duration)
                assertTrue("${tune.id} $i flights join", (m.flights[i + 1].start - hit).length < 1e-3f)
                assertEquals("${tune.id} $i marble meets the bar", RoomComposer.MARBLE + RoomComposer.THICK / 2f, (hit - m.bars[i].center).length, 1e-3f)
                if (i > 0) assertEquals("${tune.id} $i on the beat", tune.notes[i - 1].beats * tune.secondsPerBeat, m.hitTime(i) - m.hitTime(i - 1), 1e-3f)
                val e = RoomComposer.bounciness(m.flights[i].velocityAt(m.flights[i].duration), m.flights[i + 1].velocity)
                assertTrue("${tune.id} $i bounce $e", e > 0.15f && e < 2.1f)
                val c = m.bars[i].center
                val radius = kotlin.math.hypot(c.x, c.z)
                assertTrue("${tune.id} $i radius $radius", radius > 1.3f && radius < 2.0f)
                assertTrue("${tune.id} $i height ${c.y}", c.y > 0.6f && c.y < 2.1f)
            }
            val turned = m.bars.last().azimuth - m.bars.first().azimuth
            assertTrue("${tune.id} goes round: $turned", turned > 200f)
        }
    }

    /** A player's own melody must never be able to break the room machine. */
    @Test
    fun anyTunePlayedOnTheKeysCanHangAroundTheListener() {
        val random = java.util.Random(7)
        repeat(400) { n ->
            val length = MachineState.MIN_NOTES + random.nextInt(Composer.MAX_NOTES - MachineState.MIN_NOTES + 1)
            val notes = List(length) { Note(random.nextInt(15), if (random.nextInt(5) == 0) 1.8f else 1f) }
            val tune = Tune("random$n", "Random", "test", MachineState.MY_TEMPO, notes)
            val m = RoomComposer.build(tune)
            assertEquals(length, m.bars.size)
            for (bar in m.bars) assertTrue("random$n height ${bar.center.y}", bar.center.y > 0.4f && bar.center.y < 2.3f)
        }
    }

    @Test
    fun theThreeTurnsRebuildTheNormal() {
        for (bar in RoomComposer.build(Tunes.byId("twinkle")).bars) {
            val (yaw, pitch, roll) = RoomComposer.turns(bar)
            val p = Math.toRadians(pitch.toDouble())
            val r = Math.toRadians(roll.toDouble())
            val y = Math.toRadians(yaw.toDouble())
            // (0,1,0) after roll about z, then pitch about x, then yaw about y.
            val x1 = -Math.sin(r)
            val y1 = Math.cos(r) * Math.cos(p)
            val z1 = Math.cos(r) * Math.sin(p)
            val x2 = x1 * Math.cos(y) + z1 * Math.sin(y)
            val z2 = -x1 * Math.sin(y) + z1 * Math.cos(y)
            assertEquals(bar.normal.x.toDouble(), x2, 1e-3)
            assertEquals(bar.normal.y.toDouble(), y1, 1e-3)
            assertEquals(bar.normal.z.toDouble(), z2, 1e-3)
        }
    }
}
