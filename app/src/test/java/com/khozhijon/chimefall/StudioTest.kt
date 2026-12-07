package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Levels
import com.khozhijon.chimefall.model.Note
import com.khozhijon.chimefall.model.RoomComposer
import com.khozhijon.chimefall.model.Studio
import com.khozhijon.chimefall.model.Tune
import com.khozhijon.chimefall.model.Tunes
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioTest {
    @Test
    fun aTuneTooTangledForTheBoardIsStillBuilt() {
        val random = Random(7)
        var refusedByBoard = 0
        for (i in 0 until 300) {
            val notes = List(Composer.MAX_NOTES) { Note(random.nextInt(0, 15), if (random.nextInt(5) == 0) 1.8f else 1f) }
            val tune = Tune("s$i", "s", "s", 0.45f, notes)
            val machine = Studio.build(tune)
            assertNotNull("tune $i was refused", machine)
            if (machine!!.bars.isEmpty()) refusedByBoard++
        }
        println("board refused $refusedByBoard of 300, all were built")
    }

    @Test
    fun everyRoomLevelSlipsTheRightBarsFarEnoughToMatter() {
        Levels.all.forEach { level ->
            val bars = Tunes.byId(level.tuneId).notes.size
            val slips = Levels.roomSlips(bars, level.slipped, level.seed)
            assertEquals(level.name, level.slipped, slips.size)
            assertTrue(slips.keys.all { it in 0 until bars })
            assertTrue("the bar ahead is one of them", 1 in slips.keys)
            assertTrue(slips.values.all { it in 0.2f..0.34f })
            assertEquals(slips, Levels.roomSlips(bars, level.slipped, level.seed))
        }
    }

    @Test
    fun theSideOfABarIsSaidFromTheWayThePlayerFirstFaces() {
        assertEquals("ahead", RoomComposer.side(-28f))
        assertEquals("to your right", RoomComposer.side(90f))
        assertEquals("behind you", RoomComposer.side(180f))
        assertEquals("to your left", RoomComposer.side(270f))
        assertEquals("ahead", RoomComposer.side(340f))
    }
}
