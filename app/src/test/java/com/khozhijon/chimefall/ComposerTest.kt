package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Tunes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerTest {
    private val machines by lazy { Tunes.all.map { Composer.build(it) } }

    @Test
    fun oneBarPerNoteAndTheMarbleArrivesOnTheBeat() {
        machines.forEach { m ->
            assertEquals(m.tune.notes.size, m.bars.size)
            for (i in 1 until m.bars.size) {
                assertEquals(m.tune.notes[i - 1].beats * m.tune.secondsPerBeat, m.hitTime(i) - m.hitTime(i - 1), 0.001f)
            }
        }
    }

    @Test
    fun flightsAreContinuousAndEndOnTheirBar() {
        machines.forEach { m ->
            for (i in m.bars.indices) {
                val end = m.flights[i].at(m.flights[i].duration)
                assertEquals(end.x, m.flights[i + 1].start.x, 0.002f)
                assertEquals(end.y, m.flights[i + 1].start.y, 0.002f)
                val (a, b) = Composer.ends(m.bars[i])
                assertEquals(Composer.MARBLE + Composer.THICK / 2, Composer.segmentDistance(end, a, b), 0.004f)
            }
        }
    }

    @Test
    fun theMachineFitsInFrontOfTheUser() {
        machines.forEach { m ->
            m.flights.forEach { f ->
                var t = 0f
                while (t <= f.duration) {
                    val p = f.at(t)
                    assertTrue("${m.tune.id} x ${p.x}", kotlin.math.abs(p.x) <= 0.86f)
                    assertTrue("${m.tune.id} y ${p.y}", p.y in 0.5f..2.4f)
                    t += 0.02f
                }
            }
        }
    }

    @Test
    fun theMarbleNeverPassesThroughAnotherBar() {
        machines.forEach { m ->
            m.flights.forEachIndexed { f, flight ->
                m.bars.forEachIndexed { b, bar ->
                    val own = b == f || b == f - 1
                    if (!own) assertTrue("${m.tune.id}: flight $f hits bar $b", !Composer.collides(flight, bar, slack = -0.02f))
                }
            }
        }
    }
}
