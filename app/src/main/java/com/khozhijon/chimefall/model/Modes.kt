package com.khozhijon.chimefall.model

import kotlin.math.abs
import kotlin.random.Random

/** A level solved by ear: which tune, how many pairs of bars have traded notes, and a fixed seed. */
data class Level(val tuneId: String, val swaps: Int, val seed: Int, val name: String)

object Levels {
    val all =
        listOf(
            Level("mary", 1, 11, "One wrong turn"),
            Level("twinkle", 1, 23, "Night shift"),
            Level("joy", 2, 41, "Crossed wires"),
            Level("lullaby", 2, 37, "Half asleep"),
            Level("canon", 2, 53, "Out of order"),
            Level("rain", 3, 67, "Storm damage"),
        )

    /**
     * Which pairs of bars trade their notes. The two notes of a pair are at least two steps apart,
     * so an ear can tell them. [near] puts one bar of the first pair in front of the player, for the
     * first level. Same seed, same puzzle.
     */
    fun swaps(degrees: List<Int>, count: Int, seed: Int, near: Boolean = false): List<Pair<Int, Int>> {
        val random = Random(seed)
        val free = degrees.indices.toMutableList()
        val out = mutableListOf<Pair<Int, Int>>()
        repeat(count) { k ->
            val pairs = free.flatMap { a -> free.filter { b -> b > a && abs(degrees[a] - degrees[b]) >= 2 }.map { a to it } }
            val choice = if (k == 0 && near) pairs.filter { it.first in 1..2 }.ifEmpty { pairs } else pairs
            if (choice.isEmpty()) return out
            val pair = choice[random.nextInt(choice.size)]
            out += pair
            free.remove(pair.first)
            free.remove(pair.second)
        }
        return out
    }

    /** One trade that puts at least one wrong bar right, or null when [now] already sounds like [home]. */
    fun fix(now: List<Int>, home: List<Int>): Pair<Int, Int>? {
        val i = now.indices.firstOrNull { now[it] != home[it] } ?: return null
        val wrong = now.indices.filter { it != i && now[it] == home[i] && home[it] != now[it] }
        val j = wrong.firstOrNull { home[it] == now[i] } ?: wrong.first()
        return i to j
    }

    /** Three stars for one drop to listen and one to check; fewer for guessing, and one less per hint. */
    fun stars(drops: Int, hints: Int = 0): Int = ((if (drops <= 2) 3 else if (drops <= 4) 2 else 1) - hints).coerceAtLeast(1)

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
