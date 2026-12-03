package com.khozhijon.chimefall.model

/**
 * The bundled tunes' machines, stored in assets/machines.txt so the app opens at once. The file is
 * the composer's own output: a unit test rebuilds every machine and fails if the file is stale.
 * Tunes the user writes are composed on the device.
 */
object MachineFile {
    const val NAME = "machines.txt"

    fun encode(machines: List<Machine>): String =
        machines.joinToString("\n") { m ->
            val bars = m.bars.joinToString(";") { "${it.center.x},${it.center.y},${it.angle},${it.length},${it.degree}" }
            val flights = m.flights.joinToString(";") { "${it.start.x},${it.start.y},${it.velocity.x},${it.velocity.y},${it.startTime},${it.duration}" }
            "${m.tune.id}|$bars|$flights"
        } + "\n"

    /** Null unless the text holds a complete machine for every one of [tunes]. */
    fun decode(text: String, tunes: List<Tune>): List<Machine>? {
        val lines = text.lineSequence().filter { it.isNotBlank() }.associateBy { it.substringBefore('|') }
        return tunes.map { tune ->
            val parts = lines[tune.id]?.split('|') ?: return null
            if (parts.size != 3) return null
            val bars =
                parts[1].split(';').map { item ->
                    val v = item.split(',').map { it.toFloatOrNull() ?: return null }
                    if (v.size != 5) return null
                    Bar(P(v[0], v[1]), v[2], v[3], v[4].toInt())
                }
            val flights =
                parts[2].split(';').map { item ->
                    val v = item.split(',').map { it.toFloatOrNull() ?: return null }
                    if (v.size != 6) return null
                    Flight(P(v[0], v[1]), P(v[2], v[3]), v[4], v[5])
                }
            if (bars.size != tune.notes.size || flights.size != bars.size + 1) return null
            Machine(tune, bars, flights)
        }
    }
}
