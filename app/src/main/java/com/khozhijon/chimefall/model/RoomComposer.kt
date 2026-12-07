package com.khozhijon.chimefall.model

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The machine that surrounds you: the same idea as [Composer], in three dimensions. The bars hang on
 * a circle round the listener, at different depths, spiralling down. The marble flies a true
 * ballistic arc from each bar to the next and lands exactly when the next note is due, so the tune
 * travels all the way round you.
 *
 * Coordinates are metres in the room: x to the right, y up, the listener at x = z = 0 looking
 * towards negative z. An azimuth is in degrees, 0 straight ahead, positive to the right.
 */
data class P3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: P3) = P3(x + o.x, y + o.y, z + o.z)

    operator fun minus(o: P3) = P3(x - o.x, y - o.y, z - o.z)

    operator fun times(k: Float) = P3(x * k, y * k, z * k)

    fun dot(o: P3) = x * o.x + y * o.y + z * o.z

    val length: Float
        get() = sqrt(dot(this))

    fun unit(): P3 = if (length < 1e-6f) P3(0f, 1f, 0f) else times(1f / length)
}

/** A bar in the room: its centre, the way its striking face points, and where on the circle it hangs. */
data class RoomBar(val center: P3, val normal: P3, val azimuth: Float, val length: Float, val degree: Int)

data class RoomFlight(val start: P3, val velocity: P3, val startTime: Float, val duration: Float) {
    fun at(t: Float) = P3(start.x + velocity.x * t, start.y + velocity.y * t - 0.5f * Composer.GRAVITY * t * t, start.z + velocity.z * t)

    fun velocityAt(t: Float) = P3(velocity.x, velocity.y - Composer.GRAVITY * t, velocity.z)
}

/** Flight i ends on bar i; the last flight drops into the bowl. */
data class RoomMachine(val tune: Tune, val bars: List<RoomBar>, val flights: List<RoomFlight>) {
    val release: P3
        get() = flights.first().start

    val bowl: P3
        get() = flights.last().let { it.at(it.duration) }

    fun hitTime(i: Int): Float = flights[i].startTime + flights[i].duration

    val duration: Float
        get() = flights.last().let { it.startTime + it.duration }
}

object RoomComposer {
    const val RADIUS = 1.65f
    const val TOP = 1.98f
    const val BOTTOM = 0.84f
    const val START = -28f
    const val MARBLE = 0.056f
    const val THICK = 0.042f
    const val WIDTH = 0.14f
    private const val DROP = 0.42f
    private const val LAST = 0.55f
    private val depths = listOf(0f, 0.2f, -0.14f, 0.12f, -0.2f, 0.07f, -0.07f)

    /** Which way to look for something hung at [azimuth], said from the way the player first faces. */
    fun side(azimuth: Float): String {
        val a = ((azimuth % 360f) + 540f) % 360f - 180f
        return when {
            kotlin.math.abs(a) <= 55f -> "ahead"
            kotlin.math.abs(a) >= 135f -> "behind you"
            a > 0f -> "to your right"
            else -> "to your left"
        }
    }

    fun point(azimuth: Float, radius: Float, y: Float): P3 {
        val a = Math.toRadians(azimuth.toDouble())
        return P3((radius * sin(a)).toFloat(), y, (-radius * cos(a)).toFloat())
    }

    private class Choice(val to: P3, val seconds: Float, val azimuth: Float)

    /**
     * Search note by note for the next hanging place: a bit further round, nearer or farther, higher
     * or lower, backing up when no choice gives a believable bounce. The bounce limits are widened
     * in steps for a tune that cannot be hung at the first try.
     */
    fun build(tune: Tune): RoomMachine {
        require(tune.notes.isNotEmpty())
        for (range in listOf(0.3f..1.6f, 0.2f..2.0f, 0.1f..3.5f, -100f..100f)) {
            solve(tune, range)?.let { return it }
        }
        error("No room machine for ${tune.id}")
    }

    private fun solve(tune: Tune, range: ClosedFloatingPointRange<Float>): RoomMachine? {
        val n = tune.notes.size
        val turn = if (n > 1) (330f / (n - 1)).coerceIn(22f, 30f) else 27f
        val fall = if (n > 1) (TOP - BOTTOM) / (n - 1) else 0f
        val bars = ArrayList<RoomBar>(n)
        val flights = ArrayList<RoomFlight>(n + 1)
        var budget = 40_000

        fun choices(i: Int, hit: P3, azimuth: Float): List<Choice> {
            // The final hop into the bowl may take whatever time bounces best.
            if (i == n - 1) {
                return listOf(LAST, 0.45f, 0.7f, 0.85f).flatMap { t ->
                    listOf(0.3f, 0.15f, 0.5f).flatMap { drop ->
                        listOf(1f, 0.6f, 1.5f).map { k -> Choice(point(azimuth + turn * k, RADIUS, hit.y - drop), t, azimuth + turn * k) }
                    }
                }
            }
            // Between notes the time is the note's length; longer notes like to travel farther.
            val t = tune.notes[i].beats * tune.secondsPerBeat
            val reach = (0.55f + 0.45f * tune.notes[i].beats).coerceIn(0.8f, 1.35f)
            return listOf(0f, 0.14f, -0.12f, 0.28f).flatMap { rise ->
                listOf(1f, 1.25f, 0.8f, 1.5f).flatMap { k ->
                    val next = azimuth + turn * reach * k
                    val y = (TOP - fall * (i + 1) + rise).coerceIn(0.72f, TOP + 0.04f)
                    depths.indices.map { d -> Choice(point(next, RADIUS + depths[(d + i * 2 + 1) % depths.size], y), t, next) }
                }
            }
        }

        fun place(i: Int, hit: P3, azimuth: Float, incoming: RoomFlight): Boolean {
            val before = incoming.velocityAt(incoming.duration)
            for (choice in choices(i, hit, azimuth)) {
                if (--budget < 0) return false
                val after = launch(hit, choice.to, choice.seconds)
                if (after.length > 4.2f || bounciness(before, after) !in range) continue
                val normal = (after - before).unit()
                // A bar must face upwards enough to look like something a marble can land on.
                if (normal.y < 0.35f && range.endInclusive < 50f) continue
                val degree = tune.notes[i].degree
                val next = RoomFlight(hit, after, incoming.startTime + incoming.duration, choice.seconds)
                bars.add(RoomBar(hit - normal * (MARBLE + THICK / 2f), normal, azimuth, Composer.barLength(degree) * 1.75f, degree))
                flights.add(next)
                if (i == n - 1 || place(i + 1, choice.to, choice.azimuth, next)) return true
                bars.removeAt(bars.lastIndex)
                flights.removeAt(flights.lastIndex)
                if (budget < 0) return false
            }
            return false
        }

        val first = point(START, RADIUS, TOP)
        val fallIn = RoomFlight(first + P3(0f, DROP, 0f), P3(0f, 0f, 0f), 0f, sqrt(2f * DROP / Composer.GRAVITY))
        flights.add(fallIn)
        return if (place(0, first, START, fallIn)) RoomMachine(tune, bars.toList(), flights.toList()) else null
    }

    private fun launch(from: P3, to: P3, time: Float) =
        P3((to.x - from.x) / time, (to.y - from.y + 0.5f * Composer.GRAVITY * time * time) / time, (to.z - from.z) / time)

    fun bounciness(before: P3, after: P3): Float {
        val n = (after - before).unit()
        return after.dot(n) / maxOf(1e-3f, -before.dot(n))
    }

    /**
     * The three turns that lay a bar flat against its [RoomBar.normal]: round the listener (yaw),
     * then lean towards or away from them (pitch), then slope along the circle (roll). Degrees.
     */
    fun turns(bar: RoomBar): Triple<Float, Float, Float> {
        val a = Math.toRadians(bar.azimuth.toDouble())
        val along = bar.normal.x * cos(a) + bar.normal.z * sin(a)
        val inward = -bar.normal.x * sin(a) + bar.normal.z * cos(a)
        val roll = Math.toDegrees(kotlin.math.asin((-along).coerceIn(-1.0, 1.0)))
        val pitch = if (abs(inward) + abs(bar.normal.y) < 1e-6) 0.0 else Math.toDegrees(kotlin.math.atan2(inward, bar.normal.y.toDouble()))
        return Triple(-bar.azimuth, pitch.toFloat(), roll.toFloat())
    }
}
