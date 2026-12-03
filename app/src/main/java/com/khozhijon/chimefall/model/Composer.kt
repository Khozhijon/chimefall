package com.khozhijon.chimefall.model

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Chimefall's core idea: given a tune, build the marble machine that plays it.
 *
 * The composer places one chime bar per note so that a marble bouncing from bar to bar reaches each
 * one exactly when that note is due. Between bars the marble flies a true ballistic arc; each bar is
 * tilted so that the bounce is a reflection off its surface. Pure Kotlin, so it is unit tested.
 *
 * Coordinates are metres in the machine's plane: x to the right, y up.
 */
data class P(val x: Float, val y: Float) {
    operator fun plus(o: P) = P(x + o.x, y + o.y)

    operator fun minus(o: P) = P(x - o.x, y - o.y)

    operator fun times(k: Float) = P(x * k, y * k)

    fun dot(o: P) = x * o.x + y * o.y

    val length: Float
        get() = hypot(x, y)

    fun unit(): P = if (length < 1e-6f) P(0f, 1f) else times(1f / length)
}

/** A note: [degree] steps up the major scale from middle C, held for [beats]. */
data class Note(val degree: Int, val beats: Float = 1f)

data class Tune(val id: String, val title: String, val credit: String, val secondsPerBeat: Float, val notes: List<Note>)

/** A chime bar: centre, tilt (degrees, counter-clockwise) and length, tuned to [degree]. */
data class Bar(val center: P, val angle: Float, val length: Float, val degree: Int)

/** One ballistic flight of the marble, starting at [start] with [velocity], lasting [duration]. */
data class Flight(val start: P, val velocity: P, val startTime: Float, val duration: Float) {
    fun at(t: Float): P = P(start.x + velocity.x * t, start.y + velocity.y * t - 0.5f * Composer.GRAVITY * t * t)

    fun velocityAt(t: Float): P = P(velocity.x, velocity.y - Composer.GRAVITY * t)
}

/** A built machine. Flight i ends on bar i; the last flight drops into the bowl. */
data class Machine(val tune: Tune, val bars: List<Bar>, val flights: List<Flight>) {
    val release: P
        get() = flights.first().start

    /** When the marble strikes bar [i]. */
    fun hitTime(i: Int): Float = flights[i].startTime + flights[i].duration

    val duration: Float
        get() = flights.last().let { it.startTime + it.duration }
}

object Composer {
    const val GRAVITY = 4.2f
    const val MARBLE = 0.032f
    const val THICK = 0.026f
    const val TOP = 1.86f
    const val BOTTOM = 0.86f
    const val HALF_WIDTH = 0.78f
    private const val DROP = 0.42f
    const val MAX_NOTES = 16

    /** Longer bars for lower notes, as on a real glockenspiel. */
    fun barLength(degree: Int): Float = 0.17f - 0.0055f * degree.coerceIn(0, 14)

    /** Distance between two segments in the plane. */
    fun segmentDistance(p: P, a: P, b: P): Float {
        val ab = b - a
        val t = if (ab.dot(ab) < 1e-9f) 0f else ((p - a).dot(ab) / ab.dot(ab)).coerceIn(0f, 1f)
        return (p - (a + ab * t)).length
    }

    fun ends(bar: Bar): Pair<P, P> {
        val r = Math.toRadians(bar.angle.toDouble())
        val half = P(Math.cos(r).toFloat(), Math.sin(r).toFloat()) * (bar.length / 2f)
        return (bar.center - half) to (bar.center + half)
    }

    /** True if [flight] passes through [bar] away from the moments named by [skipStart]/[skipEnd]. */
    fun collides(flight: Flight, bar: Bar, skipStart: Float = 0f, skipEnd: Float = 0f, slack: Float = 0.004f): Boolean {
        // Plain floats throughout: this runs hundreds of thousands of times during a search.
        val r = Math.toRadians(bar.angle.toDouble())
        val ux = Math.cos(r).toFloat()
        val uy = Math.sin(r).toFloat()
        val half = bar.length / 2f
        val clearance = MARBLE + THICK / 2f + slack
        if (clearance <= 0f) return false
        val reach = half + clearance
        val x0 = flight.start.x
        val y0 = flight.start.y
        val vx = flight.velocity.x
        val vy = flight.velocity.y
        // A flight is monotonic in x: skip bars it never comes level with.
        val xEnd = x0 + vx * flight.duration
        if (bar.center.x < minOf(x0, xEnd) - reach || bar.center.x > maxOf(x0, xEnd) + reach) return false
        var t = skipStart
        val last = flight.duration - skipEnd
        while (t <= last) {
            val dx = x0 + vx * t - bar.center.x
            val dy = y0 + vy * t - 0.5f * GRAVITY * t * t - bar.center.y
            if (dx < reach && dx > -reach && dy < reach && dy > -reach) {
                val along = (dx * ux + dy * uy).coerceIn(-half, half)
                val ex = dx - along * ux
                val ey = dy - along * uy
                if (ex * ex + ey * ey < clearance * clearance) return true
            }
            t += 0.012f
        }
        return false
    }

    /** The velocity needed to travel from [from] to [to] in [time]. */
    private fun launch(from: P, to: P, time: Float): P =
        P((to.x - from.x) / time, (to.y - from.y + 0.5f * GRAVITY * time * time) / time)

    /** The bar that turns velocity [before] into [after] at contact point [hit]. */
    private fun barFor(hit: P, before: P, after: P, degree: Int): Bar {
        val normal = (after - before).unit()
        var angle = Math.toDegrees(atan2(-normal.x.toDouble(), normal.y.toDouble())).toFloat()
        if (angle > 90f) angle -= 180f
        if (angle < -90f) angle += 180f
        return Bar(hit - normal * (MARBLE + THICK / 2f), angle, barLength(degree), degree)
    }

    /** How lively the bounce looks: outgoing over incoming speed along the bar's normal. */
    fun bounciness(before: P, after: P): Float {
        val n = (after - before).unit()
        return after.dot(n) / max(1e-3f, -before.dot(n))
    }

    private val columns = listOf(0.22f, 0.34f, 0.46f, 0.58f, 0.7f, 0.28f, 0.52f, 0.4f, 0.64f, 0.16f)

    /**
     * Search for bar positions, note by note, backing up when a choice leaves the marble no clean
     * way on. [strictness] is lowered in steps if a long tune cannot be packed at the first try.
     */
    fun build(tune: Tune): Machine = tryBuild(tune) ?: error("No machine found for ${tune.id}")

    /** Like [build], but returns null for a tune that cannot be packed onto the board. */
    fun tryBuild(tune: Tune): Machine? {
        if (tune.notes.isEmpty() || tune.notes.size > MAX_NOTES) return null
        for (slack in listOf(0.012f, 0.004f, -0.004f, -0.016f, -0.026f)) {
            solve(tune, slack)?.let { return it }
        }
        return null
    }

    private fun solve(tune: Tune, slack: Float): Machine? {
        val n = tune.notes.size
        val step = if (n > 1) (TOP - BOTTOM) / (n - 1) else 0f
        val bars = ArrayList<Bar>(n)
        val flights = ArrayList<Flight>(n + 1)
        var budget = 25_000

        // The marble is released above the first bar and falls straight onto it.
        val firstHit = P(-0.34f, TOP)
        val fall = sqrt(2f * DROP / GRAVITY)
        val first = Flight(firstHit + P(0f, DROP), P(0f, 0f), 0f, fall)

        fun place(i: Int, hit: P, incoming: Flight): Boolean {
            if (--budget < 0) return false
            val before = incoming.velocityAt(incoming.duration)
            val seconds = tune.notes[i].beats * tune.secondsPerBeat
            val startTime = incoming.startTime + incoming.duration
            val side = if (hit.x < 0f) 1f else -1f
            val targets =
                if (i == n - 1) listOf(P(0f, BOTTOM - 0.22f))
                else columns.indices.map { k -> P(side * columns[(k + i * 3) % columns.size], TOP - step * (i + 1)) }
            for (target in targets) {
                val after = launch(hit, target, if (i == n - 1) 0.55f else seconds)
                val e = bounciness(before, after)
                if (i < n - 1 && (e < 0.25f || e > 1.7f || after.length > 3.8f)) continue
                val bar = barFor(hit, before, after, tune.notes[i].degree)
                if (abs(bar.angle) > 72f) continue
                val next = Flight(hit, after, startTime, if (i == n - 1) 0.55f else seconds)
                // The new bar must be clear of every flight so far, and the new flight of every bar.
                val (a, b) = ends(bar)
                if (bars.any { o -> val (c, d) = ends(o); (0..8).any { segmentDistance(a + (b - a) * (it / 8f), c, d) < THICK + 0.012f } }) continue
                if (collides(incoming, bar, skipEnd = 0.06f, slack = slack)) continue
                if (flights.any { f -> f !== incoming && collides(f, bar, slack = slack) }) continue
                if (bars.any { collides(next, it, slack = slack) }) continue
                if (collides(next, bar, skipStart = 0.06f, slack = slack)) continue
                bars.add(bar)
                flights.add(next)
                if (i == n - 1 || place(i + 1, target, next)) return true
                bars.removeAt(bars.lastIndex)
                flights.removeAt(flights.lastIndex)
                if (budget < 0) return false
            }
            return false
        }

        flights.add(first)
        return if (place(0, firstHit, first)) Machine(tune, bars.toList(), flights.toList()) else null
    }
}

/** Bundled tunes: traditional or long out of copyright, plus one written for the app. */
object Tunes {
    private fun n(vararg d: Int) = d.map { Note(it) }

    val all =
        listOf(
            Tune(
                "twinkle", "Twinkle, Twinkle", "Traditional, public domain", 0.46f,
                n(0, 0, 4, 4, 5, 5) + Note(4, 1.7f) + n(3, 3, 2, 2, 1, 1) + Note(0, 1.7f),
            ),
            Tune(
                "joy", "Ode to Joy", "Beethoven, public domain", 0.44f,
                n(2, 2, 3, 4, 4, 3, 2, 1, 0, 0, 1) + Note(2, 1.5f) + Note(1, 0.8f) + Note(1, 1.6f),
            ),
            Tune(
                "mary", "Mary's Lamb", "Traditional, public domain", 0.44f,
                n(2, 1, 0, 1, 2, 2) + Note(2, 1.6f) + n(1, 1) + Note(1, 1.6f) + n(2, 4) + Note(4, 1.6f),
            ),
            Tune(
                "jacques", "Frère Jacques", "Traditional, public domain", 0.44f,
                n(0, 1, 2, 0, 0, 1, 2, 0, 2, 3) + Note(4, 1.7f) + n(2, 3) + Note(4, 1.7f),
            ),
            Tune(
                "jingle", "Jingle Bells", "James Pierpont, 1857, public domain", 0.4f,
                n(2, 2) + Note(2, 1.8f) + n(2, 2) + Note(2, 1.8f) + n(2, 4) + Note(0, 1.3f) + Note(1, 0.7f) + Note(2, 2f),
            ),
            Tune(
                "rain", "Rain on the Roof", "Written for Chimefall", 0.42f,
                listOf(Note(9), Note(7), Note(4), Note(5), Note(7, 1.5f), Note(11), Note(9), Note(7, 1.5f), Note(4), Note(2), Note(0, 1.8f)),
            ),
        )

    fun byId(id: String): Tune = all.first { it.id == id }
}
