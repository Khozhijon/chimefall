package com.khozhijon.chimefall.model

import kotlin.random.Random

/** A puzzle level: which tune's machine, how many bars have slipped, and a fixed seed. */
data class Level(val tuneId: String, val slipped: Int, val seed: Int, val name: String)

object Levels {
    val all =
        listOf(
            Level("mary", 2, 11, "First slip"),
            Level("twinkle", 3, 23, "Night shift"),
            Level("jacques", 4, 37, "Wake up"),
            Level("joy", 5, 41, "Loose screws"),
            Level("jingle", 6, 53, "Sleigh crash"),
            Level("rain", 7, 67, "Storm damage"),
        )

    /**
     * Which bars slid down their stands in the room, and how far in metres. The second bar, straight
     * ahead of the player, is always one of them, so the puzzle shows itself. Same seed, same puzzle.
     */
    fun roomSlips(bars: Int, count: Int, seed: Int): Map<Int, Float> {
        val random = Random(seed)
        val ahead = 1.coerceAtMost(bars - 1)
        val others = (0 until bars).filter { it != ahead }.shuffled(random)
        return (listOf(ahead) + others).take(count.coerceAtMost(bars)).associateWith { 0.2f + random.nextFloat() * 0.14f }
    }

    /** Three stars for fixing it before the first test drop, one fewer for each extra drop. */
    fun stars(drops: Int): Int = (4 - drops).coerceIn(1, 3)

    /**
     * Knock [count] bars of [bars] out of place. Each moves clearly away from its spot, stays on the
     * board, and does not land on top of another bar's spot. The same seed gives the same puzzle.
     */
    fun scramble(bars: List<Bar>, count: Int, seed: Int): List<P> {
        val random = Random(seed)
        val moved = bars.map { it.center }.toMutableList()
        bars.indices.shuffled(random).take(count.coerceAtMost(bars.size)).forEach { i ->
            val home = bars[i].center
            var best = P(home.x + if (home.x < 0f) 0.18f else -0.18f, home.y)
            var bestRoom = -1f
            repeat(60) {
                val dx = (0.13f + random.nextFloat() * 0.2f) * if (random.nextBoolean()) 1f else -1f
                val p = P(home.x + dx, home.y + (random.nextFloat() - 0.5f) * 0.24f)
                if (kotlin.math.abs(p.x) > 0.82f || p.y < 0.75f || p.y > 2.05f) return@repeat
                val room = moved.indices.filter { it != i }.minOf { (moved[it] - p).length }
                if (room > bestRoom) {
                    bestRoom = room
                    best = p
                }
            }
            moved[i] = best
        }
        return moved
    }
}

/** Reading and writing what the user made, as short strings for SharedPreferences. */
object Codec {
    fun notes(notes: List<Note>): String = notes.joinToString(",") { "${it.degree}:${it.beats}" }

    fun notes(text: String?): List<Note>? {
        if (text.isNullOrBlank()) return null
        val out =
            text.split(',').map { part ->
                val bits = part.split(':')
                val degree = bits.getOrNull(0)?.toIntOrNull()
                val beats = bits.getOrNull(1)?.toFloatOrNull()
                if (degree == null || beats == null || degree !in 0..14 || beats !in 0.4f..3f) return null
                Note(degree, beats)
            }
        return out.takeIf { it.size <= Composer.MAX_NOTES }
    }

    fun bars(bars: List<Bar>): String = bars.joinToString(";") { "${it.center.x},${it.center.y},${it.angle},${it.degree}" }

    fun bars(text: String?): List<Bar> {
        if (text.isNullOrBlank()) return emptyList()
        return text.split(';').mapNotNull { part ->
            val v = part.split(',')
            val x = v.getOrNull(0)?.toFloatOrNull()
            val y = v.getOrNull(1)?.toFloatOrNull()
            val angle = v.getOrNull(2)?.toFloatOrNull()
            val degree = v.getOrNull(3)?.toIntOrNull()
            if (x == null || y == null || angle == null || degree == null || degree !in 0..14) null
            else Bar(P(x, y), angle, Composer.barLength(degree), degree)
        }.take(Workshop.MAX_BARS)
    }
}

/** Free-build rules. */
object Workshop {
    const val MAX_BARS = 24

    fun clampCenter(p: P): P = P(p.x.coerceIn(-0.84f, 0.84f), p.y.coerceIn(0.68f, 2.15f))

    fun clampAngle(a: Float): Float = a.coerceIn(-75f, 75f)

    /** A free spot for a new bar: walk a spiral from the middle until nothing is close. */
    fun freeSpot(bars: List<Bar>): P {
        for (k in 0 until 60) {
            val r = 0.07f * k / 3f
            val a = k * 2.4
            val p = clampCenter(P((r * kotlin.math.cos(a)).toFloat(), 1.45f + (r * kotlin.math.sin(a)).toFloat()))
            if (bars.none { (it.center - p).length < 0.19f }) return p
        }
        return P(0f, 1.45f)
    }
}
