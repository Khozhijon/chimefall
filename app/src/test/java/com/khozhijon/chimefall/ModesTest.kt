package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Bar
import com.khozhijon.chimefall.model.Codec
import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Levels
import com.khozhijon.chimefall.model.Note
import com.khozhijon.chimefall.model.P
import com.khozhijon.chimefall.model.Tune
import com.khozhijon.chimefall.model.Tunes
import com.khozhijon.chimefall.model.Workshop
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesTest {
    @Test
    fun tunesThatUsersTypeGetAMachine() {
        val random = Random(2027)
        var built = 0
        val total = 40
        repeat(total) {
            val size = random.nextInt(4, Composer.MAX_NOTES + 1)
            val notes = List(size) { Note(random.nextInt(0, 15), if (random.nextInt(5) == 0) 1.8f else 1f) }
            val machine = Composer.tryBuild(Tune("t$it", "t", "t", 0.45f, notes))
            if (machine != null) {
                built++
                assertEquals(size, machine.bars.size)
            }
        }
        assertTrue("only $built of $total built", built >= total - 1)
    }

    @Test
    fun everyLevelTradesAudibleNotesBetweenTheRightNumberOfBars() {
        Levels.all.forEachIndexed { n, level ->
            val home = Tunes.byId(level.tuneId).notes.map { it.degree }
            val pairs = Levels.swaps(home, level.swaps, level.seed, near = n == 0)
            assertEquals(level.name, level.swaps, pairs.size)
            assertEquals("no bar trades twice", level.swaps * 2, pairs.flatMap { listOf(it.first, it.second) }.distinct().size)
            assertTrue(pairs.all { (a, b) -> kotlin.math.abs(home[a] - home[b]) >= 2 })
            assertEquals(pairs, Levels.swaps(home, level.swaps, level.seed, near = n == 0))
            if (n == 0) assertTrue("one wrong bar is in front", pairs.first().first in 1..2)
        }
    }

    @Test
    fun hintsAlwaysLeadBackToTheSong() {
        val random = Random(9)
        repeat(300) {
            val home = List(12) { random.nextInt(0, 8) }
            val now = home.shuffled(random).toMutableList()
            var steps = 0
            while (true) {
                val (a, b) = Levels.fix(now, home) ?: break
                val wrong = now.indices.count { now[it] != home[it] }
                now[a] = now[b].also { now[b] = now[a] }
                assertTrue(now.indices.count { now[it] != home[it] } < wrong)
                assertTrue(++steps <= 12)
            }
            assertEquals(home, now)
        }
    }

    @Test
    fun theBoardScrambleMovesBarsAndKeepsThemOnIt() {
        val home = Composer.build(Tunes.byId("twinkle")).bars
        val moved = Levels.scramble(home, 3, 5)
        assertEquals(3, home.indices.count { (moved[it] - home[it].center).length > 0.1f })
        assertTrue(moved.all { kotlin.math.abs(it.x) <= 0.85f && it.y in 0.6f..2.2f })
        assertEquals(moved, Levels.scramble(home, 3, 5))
    }

    @Test
    fun starsRewardListeningOverGuessing() {
        assertEquals(3, Levels.stars(1))
        assertEquals(3, Levels.stars(2))
        assertEquals(2, Levels.stars(4))
        assertEquals(1, Levels.stars(5))
        assertEquals(2, Levels.stars(1, hints = 1))
        assertEquals(1, Levels.stars(1, hints = 3))
    }

    @Test
    fun savedWorkSurvivesAndDamagedTextIsRejected() {
        val notes = listOf(Note(0), Note(4, 1.8f), Note(14))
        assertEquals(notes, Codec.notes(Codec.notes(notes)))
        assertNull(Codec.notes("3:1,99:1"))
        assertNull(Codec.notes("nonsense"))
        assertNull(Codec.notes(null))
        val bars = listOf(Bar(P(0.1f, 1.2f), -28f, Composer.barLength(3), 3))
        assertEquals(bars, Codec.bars(Codec.bars(bars)))
        assertTrue(Codec.bars("1,2,3").isEmpty())
    }

    @Test
    fun newBarsFindFreeRoom() {
        val bars = ArrayList<Bar>()
        repeat(12) {
            val spot = Workshop.freeSpot(bars)
            assertTrue(bars.all { b -> (b.center - spot).length >= 0.18f })
            bars.add(Bar(spot, 0f, Composer.barLength(0), 0))
        }
    }
}
