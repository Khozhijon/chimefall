package com.khozhijon.chimefall.scene

import com.khozhijon.chimefall.model.MachineState
import com.khozhijon.chimefall.model.P3
import com.khozhijon.chimefall.model.RoomBar
import com.khozhijon.chimefall.model.RoomComposer
import com.khozhijon.chimefall.model.RoomMachine
import com.khozhijon.chimefall.sound.Chimes
import com.khozhijon.chimefall.scene.MachineScene.Companion.brass
import com.khozhijon.chimefall.scene.MachineScene.Companion.model
import com.khozhijon.chimefall.scene.MachineScene.Companion.pbr
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MaterialTextureParameter
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionInfoDetailLevel
import com.pico.spatial.core.ecs.simulation.CollisionResponseMode
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The surrounding machine: bars on brass stands in a circle round the listener, and one marble that
 * flies from each to the next, so every note comes from its own direction.
 */
class RoomScene(private val chimes: Chimes) {
    val root = Entity()

    private val stage = Entity()
    private val bars = mutableListOf<Entity>()
    private val halos = mutableListOf<Entity>()
    private val pools = mutableListOf<Entity>()
    private val ghosts = mutableListOf<Entity>()
    private val kick = mutableListOf<Float>()
    private val lit = mutableListOf<Boolean>()
    private val sag = mutableListOf<Float>()
    private var missedAt = -1
    private val marble = Entity()
    private val marbleFace = Entity()
    private val trail = mutableListOf<Entity>()
    private val history = ArrayDeque<Vector3>()
    private val funnel = Entity()
    private val bowl = Entity()

    private lateinit var glowTex: TextureResource
    private lateinit var flareTex: TextureResource

    private var machine: RoomMachine? = null
    private var time = 0f
    private var runTime = 0f
    private var running = false
    private var nextBar = 0
    private var built = false
    /** Seconds since a full run ended, while the circle rings round again; negative when idle. */
    private var finale = -1f
    private var finaleBar = 0

    fun build(parts: Parts) {
        if (built) return
        glowTex = Art.texture(Art.glow(), "room-glow")
        flareTex = Art.texture(Art.flare(), "room-flare")
        root.setName("room")
        parts.funnel?.let { funnel.addChild(it) }
        parts.bowl?.let { bowl.addChild(it) }
        root.addChild(funnel)
        root.addChild(bowl)
        root.addChild(stage)

        marble.addChild(model(MeshResource.createSphere(RoomComposer.MARBLE), pbr(0xFFD7F1FF, 0.04f, 0.65f, emissive = 0xFF2C6C99)))
        marbleFace.addChild(sprite(0.46f, 0.46f, 0xFF6FC4FF, 0.95f, flareTex))
        marbleFace.addChild(sprite(0.2f, 0.2f, 0xFFFFFFFF, 0.75f, glowTex))
        marble.addChild(marbleFace)
        // Tapping the waiting marble drops it.
        marble.components.set(
            CollisionComponent(
                collisionShape = listOf(ShapeResource.createBox(Vector3(0.24f, 0.24f, 0.24f))),
                physicsMaterial = PhysicsMaterialResource(0.05f, 0.05f, 0.7f),
                collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
            )
        )
        marble.components.set(InteractableComponent())
        marble.components.set(HoverEffectComponent())
        root.addChild(marble)
        repeat(TRAIL) { i ->
            val s = 0.25f * (1f - i / TRAIL.toFloat()) + 0.04f
            val dot = Entity().at(HIDDEN)
            dot.addChild(sprite(s, s, 0xFF6EC8FF, 0.85f * (1f - i / TRAIL.toFloat()), glowTex))
            trail += dot
            root.addChild(dot)
        }
        root.at(HIDDEN)
        built = true
    }

    fun show(next: RoomMachine) {
        if (!built) return
        calm()
        if (next != machine) {
            machine = next
            stage.getChildren().toList().forEach { it.destroy() }
            bars.clear()
            halos.clear()
            pools.clear()
            ghosts.clear()
            kick.clear()
            lit.clear()
            sag.clear()
            next.bars.forEachIndexed { i, bar -> add(bar, i) }
            funnel.at(vector(next.release)).rotated(EulerAngles(0f, -RoomComposer.START, 0f))
            bowl.at(vector(next.bowl) + Vector3(0f, -0.1f, 0f))
        }
        marble.at(vector(next.release))
        face(marbleFace, vector(next.release))
        trail.forEach { it.at(HIDDEN) }
        root.at(Vector3(0f, 0f, 0f))
    }

    /** Stop any run and put the lights out. */
    private fun calm() {
        running = false
        finale = -1f
        for (i in lit.indices) douse(i)
        trail.forEach { it.at(HIDDEN) }
    }

    private fun douse(i: Int) {
        lit[i] = false
        kick[i] = 0f
        halos[i].at(HIDDEN)
        pools[i].at(HIDDEN)
    }

    fun isMarble(entity: Entity?): Boolean {
        var e = entity
        while (e != null) {
            if (e == marble) return true
            e = e.getParent()
        }
        return false
    }

    /** Where the floating note belongs, and the direction (degrees) it should face back from. */
    fun guideSpot(state: MachineState): Pair<Vector3, Float>? {
        val m = machine ?: return null
        val i = state.guideBar
        val bar = m.bars.getOrNull(i) ?: return vector(RoomComposer.point(RoomComposer.START, RoomComposer.RADIUS - 0.2f, m.release.y - 0.24f)) to RoomComposer.START
        val down = state.sag.getOrNull(i) ?: 0f
        val radius = hypot(bar.center.x, bar.center.z)
        return vector(RoomComposer.point(bar.azimuth, radius - 0.2f, bar.center.y - down - 0.15f)) to bar.azimuth
    }

    fun hide() {
        if (!built) return
        calm()
        root.at(HIDDEN)
    }

    private fun add(bar: RoomBar, i: Int) {
        val color = MachineScene.NOTE_COLORS[bar.degree % MachineScene.NOTE_COLORS.size]
        val (yaw, pitch, roll) = RoomComposer.turns(bar)
        val holder = Entity().at(vector(bar.center)).rotated(EulerAngles(0f, yaw, 0f))
        holder.setName("room_bar_$i")
        val lean = Entity().rotated(EulerAngles(pitch, 0f, 0f))
        val slope = Entity().rotated(EulerAngles(0f, 0f, roll))
        slope.addChild(model(MeshResource.createBox(Vector3(bar.length, RoomComposer.THICK, RoomComposer.WIDTH), 0.013f), pbr(color, 0.18f, 0.85f)))
        slope.addChild(model(MeshResource.createBox(Vector3(bar.length * 0.86f, 0.005f, RoomComposer.WIDTH * 0.68f), 0.002f), MachineScene.unlit(color)).at(Vector3(0f, RoomComposer.THICK / 2f, 0f)))
        for (side in listOf(-1f, 1f)) {
            slope.addChild(model(MeshResource.createSphere(0.029f), brass()).at(Vector3(side * (bar.length / 2f + 0.01f), 0f, 0f)))
        }
        lean.addChild(slope)
        holder.addChild(lean)
        // The flash when struck, facing the listener.
        val halo = Entity().at(HIDDEN)
        halo.addChild(sprite(bar.length * 3.4f, 0.62f, color, 1f, flareTex))
        holder.addChild(halo)
        holder.components.set(
            CollisionComponent(
                collisionShape = listOf(ShapeResource.createBox(Vector3(bar.length + 0.08f, 0.16f, RoomComposer.WIDTH + 0.06f))),
                physicsMaterial = PhysicsMaterialResource(0.05f, 0.05f, 0.7f),
                collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
            )
        )
        holder.components.set(InteractableComponent())
        holder.components.set(HoverEffectComponent())
        stage.addChild(holder)
        // A slim brass stand from the floor, so the bar belongs to the room.
        val top = bar.center.y - 0.035f
        stage.addChild(model(MeshResource.createCylinder(top, 0.0065f), brass()).at(Vector3(bar.center.x, top / 2f, bar.center.z)))
        stage.addChild(model(MeshResource.createCylinder(0.016f, 0.075f), pbr(0xFF2A1A12, 0.4f, 0.4f)).at(Vector3(bar.center.x, 0.008f, bar.center.z)))
        // A pool of the note's colour on the floor, lit when struck.
        val pool = Entity().at(HIDDEN).rotated(EulerAngles(-90f, 0f, 0f))
        pool.addChild(sprite(0.9f, 0.9f, color, 0.8f, glowTex))
        stage.addChild(pool)
        // Where the bar belongs while it has slid down: a golden outline copy.
        val ghost = Entity().at(HIDDEN).rotated(EulerAngles(0f, yaw, 0f))
        val ghostLean = Entity().rotated(EulerAngles(pitch, 0f, 0f))
        val ghostSlope = Entity().rotated(EulerAngles(0f, 0f, roll))
        val gold =
            UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                setBaseColor(MachineScene.color(0xFFFFD866))
                setOpacity(0.5f)
            }
        ghostSlope.addChild(model(MeshResource.createBox(Vector3(bar.length + 0.03f, RoomComposer.THICK + 0.02f, RoomComposer.WIDTH + 0.02f), 0.018f), gold))
        ghostLean.addChild(ghostSlope)
        ghost.addChild(ghostLean)
        stage.addChild(ghost)
        bars += holder
        halos += halo
        pools += pool
        ghosts += ghost
        kick += 0f
        lit += false
        sag += 0f
    }

    fun indexOf(entity: Entity?): Int {
        var e = entity
        while (e != null) {
            val i = bars.indexOf(e)
            if (i >= 0) return i
            e = e.getParent()
        }
        return -1
    }

    /** Show how far each bar has slid, with the outline of its home above it. */
    fun apply(state: MachineState) {
        val m = machine ?: return
        for (i in bars.indices) {
            val down = state.sag.getOrNull(i) ?: 0f
            sag[i] = if (down < MachineState.ROOM_SNAP) 0f else down
            val home = vector(m.bars[i].center)
            bars[i].at(home + Vector3(0f, -down, 0f))
            ghosts[i].at(if (sag[i] > 0f) home else HIDDEN)
            if (sag[i] > 0f) douse(i)
        }
    }

    fun ring(i: Int, volume: Float = 1f) {
        val bar = machine?.bars?.getOrNull(i) ?: return
        kick[i] = 1f
        // The chimes hang under the board's root, which stands [MachineScene.LIFT] high.
        chimes.play(bar.degree, vector(bar.center) + Vector3(0f, -MachineScene.LIFT, 0f), volume)
    }

    fun start() {
        if (!built || machine == null) return
        runTime = -0.35f
        running = true
        nextBar = 0
        missedAt = -1
        finale = -1f
        history.clear()
        for (i in lit.indices) douse(i)
    }

    fun tick(dt: Float, state: MachineState) {
        val m = machine ?: return
        if (!built) return
        time += dt
        if (running && !state.playing) calm()
        if (finale >= 0f) {
            finale += dt
            // The whole circle rings once more, bar after bar, so the sound sweeps round the player.
            while (finaleBar < bars.size && finale >= 0.5f + finaleBar * 0.12f) ring(finaleBar++, 0.45f)
            if (finaleBar >= bars.size) finale = -1f
        }
        if (running) {
            runTime += dt
            if (runTime >= 0f) {
                while (missedAt < 0 && nextBar < m.bars.size && runTime >= m.hitTime(nextBar)) {
                    if (state.roomHome(nextBar)) {
                        ring(nextBar)
                        lit[nextBar] = true
                        state.noteHit()
                        nextBar++
                    } else {
                        missedAt = nextBar
                    }
                }
                // After a miss the marble keeps falling on the arc it was on.
                val flight = if (missedAt >= 0) m.flights[missedAt] else m.flights.lastOrNull { it.startTime <= runTime } ?: m.flights.first()
                val local = runTime - flight.startTime
                val point = flight.at(if (missedAt >= 0) local else local.coerceAtMost(flight.duration))
                val pos = vector(point)
                move(pos)
                history.addFirst(pos)
                while (history.size > TRAIL + 1) history.removeLast()
                trail.forEachIndexed { i, dot ->
                    val p = history.getOrNull(i + 1)
                    if (p == null) dot.at(HIDDEN) else face(dot.at(p), p)
                }
                val over = if (missedAt >= 0) point.y < 0.06f else runTime >= m.duration + 0.25f
                if (over) {
                    running = false
                    if (missedAt < 0) {
                        finale = 0f
                        finaleBar = 0
                    }
                    state.finished(missedAt)
                    trail.forEach { it.at(HIDDEN) }
                }
            }
        } else if (!state.playing) {
            move(vector(m.release) + Vector3(0f, 0.012f * sin(time * 2.4f), 0f))
        }
        for (i in bars.indices) {
            val k = kick[i]
            if (k <= 0f) continue
            val next = (k - dt * 1.4f).coerceAtLeast(0f)
            kick[i] = next
            // A flash that settles into a steady glow, so the circle stays lit behind the marble.
            val swell = if (lit[i]) 0.4f + 0.9f * next else 0.9f * next
            val shown = next > 0f || lit[i]
            halos[i].at(if (shown) Vector3(0f, 0f, 0.09f) else HIDDEN).scaled(Vector3(swell, swell, 1f))
            val c = m.bars[i].center
            val spread = 0.55f + 0.8f * next
            pools[i].at(if (shown) Vector3(c.x, 0.012f, c.z) else HIDDEN).scaled(Vector3(spread, spread, 1f))
            bars[i].at(vector(c) + Vector3(0f, -sag[i] - 0.025f * next * sin(next * 22f), 0f))
        }
    }

    private fun move(pos: Vector3) {
        marble.at(pos)
        face(marbleFace, pos)
    }

    /** Turn a flat light so that it faces the listener in the middle. */
    private fun face(e: Entity, at: Vector3) {
        e.rotated(EulerAngles(0f, -Math.toDegrees(atan2(at.x.toDouble(), -at.z.toDouble())).toFloat(), 0f))
    }

    private fun sprite(w: Float, h: Float, tint: Long, opacity: Float, texture: TextureResource): Entity {
        val mat =
            UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColorTextureParameter(MaterialTextureParameter(texture))
                setBaseColor(MachineScene.color(tint))
                setOpacity(opacity)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
            }
        return model(MeshResource.createPlane(w, h), mat)
    }

    private fun vector(p: P3) = Vector3(p.x, p.y, p.z)

    private companion object {
        const val TRAIL = 18
        val HIDDEN = Vector3(0f, -60f, 0f)
    }
}
