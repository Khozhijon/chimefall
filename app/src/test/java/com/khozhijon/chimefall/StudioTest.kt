package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Note
import com.khozhijon.chimefall.model.Studio
import com.khozhijon.chimefall.model.Tune
import kotlin.random.Random
import org.junit.Assert.assertNotNull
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
}
