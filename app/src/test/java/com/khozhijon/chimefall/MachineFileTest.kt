package com.khozhijon.chimefall

import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.MachineFile
import com.khozhijon.chimefall.model.Tunes
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MachineFileTest {
    private val machines by lazy { Tunes.all.map { Composer.build(it) } }

    @Test
    fun theBundledFileIsTheComposersOwnWork() {
        val fresh = MachineFile.encode(machines)
        val file = File("src/main/assets/" + MachineFile.NAME)
        val stored = if (file.exists()) file.readText() else ""
        if (stored != fresh) {
            file.parentFile?.mkdirs()
            file.writeText(fresh)
        }
        assertEquals("assets/${MachineFile.NAME} was stale and has been rewritten: run the tests again", fresh, stored)
    }

    @Test
    fun theFileReadsBackAndDamageIsRejected() {
        val text = MachineFile.encode(machines)
        val read = MachineFile.decode(text, Tunes.all)
        assertNotNull(read)
        assertEquals(machines, read)
        assertNull(MachineFile.decode(text.lines().drop(1).joinToString("\n"), Tunes.all))
        assertNull(MachineFile.decode("twinkle|1,2|3", Tunes.all))
    }
}
