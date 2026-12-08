package com.khozhijon.chimefall.scene

import android.util.Log
import com.khozhijon.chimefall.model.Bar
import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Mode
import com.khozhijon.chimefall.model.MachineState
import com.khozhijon.chimefall.model.P
import com.khozhijon.chimefall.sound.Chimes
import com.pico.spatial.core.ecs.CollisionComponent
import com.pico.spatial.core.ecs.Entity
import com.pico.spatial.core.ecs.HoverEffectComponent
import com.pico.spatial.core.ecs.InteractableComponent
import com.pico.spatial.core.ecs.ModelComponent
import com.pico.spatial.core.ecs.PhysicsWorldComponent
import com.pico.spatial.core.ecs.RigidBodyComponent
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.resource.BlendingMode
import com.pico.spatial.core.ecs.resource.Material
import com.pico.spatial.core.ecs.resource.MaterialCullingMode
import com.pico.spatial.core.ecs.resource.MaterialTextureParameter
import com.pico.spatial.core.ecs.resource.MeshResource
import com.pico.spatial.core.ecs.resource.PhysicallyBasedMaterial
import com.pico.spatial.core.ecs.resource.PhysicsMaterialResource
import com.pico.spatial.core.ecs.resource.ShapeResource
import com.pico.spatial.core.ecs.resource.TextureResource
import com.pico.spatial.core.ecs.resource.UnlitMaterial
import com.pico.spatial.core.ecs.simulation.CollisionDetectionMode
import com.pico.spatial.core.ecs.simulation.CollisionFilter
import com.pico.spatial.core.ecs.simulation.CollisionInfoDetailLevel
import com.pico.spatial.core.ecs.simulation.CollisionResponseMode
import com.pico.spatial.core.ecs.simulation.RigidBodyMode
import com.pico.spatial.core.ecs.simulation.SimulationClock
import com.pico.spatial.core.math.Color4
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import kotlin.math.sin
import kotlin.random.Random

/**
 * The machine in the room: a walnut board, one metal chime bar per note, a funnel, a catching bowl
 * and the marble.
 *
 * The song marble follows the composer's ballistic flights exactly, so the tune is played on the
 * beat. Loose marbles are ordinary dynamic rigid bodies in the SDK's physics world and bounce off
 * the same bars.
 */
class MachineScene(private val chimes: Chimes, private val timeScale: Float) {
    val root = Entity()

    private val barRoot = Entity()
    private val ghostRoot = Entity()
    private val bars = mutableListOf<Entity>()
    private val glows = mutableListOf<Entity>()
    private val ghosts = mutableListOf<UnlitMaterial>()
    private val ghostEntities = mutableListOf<Entity>()
    private val kick = mutableListOf<Float>()
    private val marble = Entity()
    private val trail = mutableListOf<Entity>()
    private val history = ArrayDeque<Vector3>()
    private var sampled = -1f
    private val funnel = Entity()
    private val loose = mutableListOf<Pair<Entity, Float>>()
    private val lastRing = HashMap<Int, Float>()

    private lateinit var glowTex: TextureResource
    private lateinit var flareTex: TextureResource
    private var structureShown = -1
    private val selection = Entity()
    private var time = 0f
    private var runTime = 0f
    private var running = false
    private var nextBar = 0
    private var missedAt = -1
    private var looseCounter = 0

    var built = false
        private set

    fun build(parts: Parts = Parts.NONE) {
        if (built) return
        glowTex = Art.texture(Art.glow(), "glow")
        flareTex = Art.texture(Art.flare(), "flare")
        root.setName("machine")
        root.at(Vector3(0f, LIFT, 0f))
        root.components.set(PhysicsWorldComponent(gravity = Vector3(0f, -Composer.GRAVITY, 0f), simulationClock = SimulationClock(timeSpeed = timeScale)))

        val cabinet = parts.cabinet
        if (cabinet != null) root.addChild(cabinet.at(Vector3(0f, BOARD_Y, Z - 0.1f))) else plainCabinet()

        // Invisible panes keep loose marbles in the plane of the machine.
        for (dz in listOf(-0.085f, 0.085f)) root.addChild(wall(Vector3(0f, 1.5f, Z + dz), Vector3(2.4f, 2.4f, 0.05f)))
        for (x in listOf(-0.9f, 0.9f)) root.addChild(wall(Vector3(x, 1.5f, Z), Vector3(0.05f, 2.4f, 0.2f)))
        root.addChild(wall(Vector3(0f, 0.53f, Z), Vector3(1.85f, 0.04f, 0.2f)))


        // Funnel above the first bar.
        val horn = parts.funnel
        if (horn != null) {
            funnel.addChild(horn)
        } else {
            funnel.addChild(model(MeshResource.createTorus(0.085f, 0.062f), brass()).at(Vector3(0f, 0.07f, 0f)))
            funnel.addChild(model(MeshResource.createTorus(0.055f, 0.036f), brass()).at(Vector3(0f, 0.025f, 0f)))
        }
        root.addChild(funnel)

        // Bowl that catches the marble at the end.
        val bowl = Entity().at(Vector3(0f, Composer.BOTTOM - 0.27f, Z))
        val cup = parts.bowl
        if (cup != null) {
            bowl.addChild(cup)
        } else {
            bowl.addChild(model(MeshResource.createTorus(0.13f, 0.1f), brass()))
            bowl.addChild(model(MeshResource.createCylinder(0.025f, 0.1f), pbr(0xFF2A1A12, 0.5f, 0.2f)).at(Vector3(0f, -0.025f, 0f)))
        }
        bowl.addChild(sprite(0.42f, 0.2f, 0xFFFFB347, 0.35f).first.at(Vector3(0f, 0.02f, -0.02f)))
        root.addChild(bowl)

        // The golden light behind the selected bar in free build.
        selection.addChild(sprite(0.34f, 0.17f, 0xFFFFD166, 0.9f, flareTex).first)
        selection.at(HIDDEN)
        root.addChild(selection)
        root.addChild(ghostRoot)
        root.addChild(barRoot)

        // The song marble: a glass bead with a light inside and a short comet trail.
        marble.addChild(model(MeshResource.createSphere(Composer.MARBLE), pbr(0xFFD7F1FF, 0.04f, 0.65f, emissive = 0xFF2C6C99)))
        marble.addChild(sprite(0.19f, 0.19f, 0xFF6FC4FF, 0.85f, flareTex).first.at(Vector3(0f, 0f, 0.045f)))
        root.addChild(marble)
        repeat(TRAIL) { i ->
            val s = 0.15f * (1f - i / TRAIL.toFloat()) + 0.03f
            val dot = sprite(s, s, 0xFF6EC8FF, 0.85f * (1f - i / TRAIL.toFloat())).first.at(HIDDEN)
            trail += dot
            root.addChild(dot)
        }
        built = true
        Log.i("Chimefall", "scene built")
    }

    /** The board and posts from primitives, if the Blender cabinet cannot be loaded. */
    private fun plainCabinet() {
        // Cut out, not blended: a blended board would be sorted against the lights and hide them.
        val boardMat =
            UnlitMaterial.create(BlendingMode.MASKED).apply {
                setBaseColorTextureParameter(MaterialTextureParameter(Art.texture(Art.board(), "board")))
                setBaseColor(Color4(1f, 1f, 1f, 1f))
                setOpacityThreshold(0.5f)
            }
        root.addChild(model(MeshResource.createPlane(BOARD_W, BOARD_H), boardMat).at(Vector3(0f, BOARD_Y, Z - 0.1f)))

        // Brass posts and a plinth, so the board stands in the room.
        for (x in listOf(-BOARD_W / 2 - 0.03f, BOARD_W / 2 + 0.03f)) {
            root.addChild(model(MeshResource.createCylinder(BOARD_Y + BOARD_H / 2 + LIFT, 0.022f), brass()).at(Vector3(x, (BOARD_Y + BOARD_H / 2 - LIFT) / 2, Z - 0.1f)))
            root.addChild(model(MeshResource.createSphere(0.04f), brass()).at(Vector3(x, BOARD_Y + BOARD_H / 2 + 0.02f, Z - 0.1f)))
            root.addChild(model(MeshResource.createCylinder(0.04f, 0.13f), brass()).at(Vector3(x, 0.02f - LIFT, Z - 0.1f)))
        }

        root.addChild(model(MeshResource.createBox(Vector3(1.8f, 0.016f, 0.14f), 0.006f), brass()).at(Vector3(0f, 0.542f, Z - 0.03f)))
    }

    /** (Re)create the bar entities when bars are added, removed or replaced. */
    private fun rebuild(state: MachineState) {
        bars.forEach { it.destroy() }
        bars.clear()
        glows.clear()
        ghosts.clear()
        kick.clear()
        ghostEntities.clear()
        ghostRoot.getChildren().toList().forEach { it.destroy() }
        running = false
        trail.forEach { it.at(HIDDEN) }
        state.bars.forEachIndexed { i, bar ->
            val e = barEntity(bar, "bar_$i")
            bars += e
            kick += 0f
            barRoot.addChild(e)
        }
        state.tuned.forEach { home ->
            // Where a slipped bar belongs: a translucent golden copy.
            val ghostMat =
                UnlitMaterial.create(BlendingMode.TRANSPARENT).apply {
                    setBaseColor(color(0xFFFFE08A))
                    setOpacity(0f)
                }
            val ghost = Entity().at(HIDDEN).rotated(EulerAngles(0f, 0f, home.angle))
            ghost.addChild(model(MeshResource.createBox(Vector3(home.length + 0.012f, Composer.THICK + 0.012f, 0.03f), 0.012f), ghostMat))
            ghosts += ghostMat
            ghostEntities += ghost
            ghostRoot.addChild(ghost)
        }
        if (state.hasSong) {
            funnel.at(place(state.machine.release))
            marble.at(place(state.machine.release))
        } else {
            funnel.at(HIDDEN)
            marble.at(HIDDEN)
        }
        structureShown = state.structureVersion
    }

    private fun barEntity(bar: Bar, name: String): Entity {
        val color = NOTE_COLORS[bar.degree % NOTE_COLORS.size]
        val e = Entity()
        e.setName(name)
        e.addChild(model(MeshResource.createBox(Vector3(bar.length, Composer.THICK, 0.09f), 0.011f), pbr(color, 0.18f, 0.85f)))
        e.addChild(model(MeshResource.createBox(Vector3(bar.length * 0.86f, 0.004f, 0.062f), 0.002f), unlit(lighten(color))).at(Vector3(0f, Composer.THICK / 2f, 0f)))
        for (side in listOf(-1f, 1f)) {
            e.addChild(model(MeshResource.createSphere(0.017f), brass()).at(Vector3(side * (bar.length / 2f + 0.006f), 0f, 0f)))
            e.addChild(model(MeshResource.createSphere(0.007f), brass()).at(Vector3(side * bar.length * 0.3f, 0f, 0.047f)))
        }
        // Peg into the board.
        e.addChild(model(MeshResource.createCylinder(0.1f, 0.009f), brass()).at(Vector3(0f, 0f, -0.075f)).rotated(EulerAngles(90f, 0f, 0f)))
        // The flash when struck: parked out of sight and brought in at full strength. Child 0 of the
        // holder so [tick] can find it without another list.
        val (halo, _) = sprite(bar.length * 2.2f, 0.24f, color, 1f, flareTex)
        halo.at(HIDDEN)
        e.addChild(halo)
        glows += halo
        e.components.set(
            CollisionComponent(
                collisionShape = listOf(ShapeResource.createBox(Vector3(bar.length + 0.02f, Composer.THICK, 0.1f))),
                physicsMaterial = PhysicsMaterialResource(0.05f, 0.05f, 0.72f),
                collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
            )
        )
        e.components.set(InteractableComponent())
        e.components.set(HoverEffectComponent())
        return e
    }

    /** Bring the board in line with the state: rebuild if needed, then move and turn the bars. */
    fun apply(state: MachineState) {
        if (!built) return
        if (structureShown != state.structureVersion) rebuild(state)
        for (i in bars.indices) {
            if (i >= state.bars.size) break
            val bar = state.shown(i)
            bars[i].at(place(bar.center)).rotated(EulerAngles(0f, 0f, bar.angle))
        }
        ghosts.forEachIndexed { i, mat ->
            val home = state.tuned.getOrNull(i) ?: return@forEachIndexed
            val lost = !state.inPlace(i)
            mat.setOpacity(if (lost) 0.55f else 0f)
            ghostEntities[i].at(if (lost) place(home.center) + Vector3(0f, 0f, -0.03f) else HIDDEN)
        }
        val chosen = if (state.mode == Mode.BUILD) state.selected else -1
        val bar = state.bars.getOrNull(chosen)
        if (bar == null) selection.at(HIDDEN)
        else selection.at(place(bar.center) + Vector3(0f, 0f, -0.05f)).rotated(EulerAngles(0f, 0f, bar.angle))
    }

    fun tap(state: MachineState, index: Int) {
        state.select(index)
        ring(state, index, 0.8f)
    }

    /** Sound a note on its own, from the middle of the board. */
    fun preview(degree: Int) = chimes.play(degree, place(P(0f, 1.4f)), 0.9f)

    fun indexOf(entity: Entity?): Int {
        var e = entity
        while (e != null) {
            val i = bars.indexOf(e)
            if (i >= 0) return i
            e = e.getParent()
        }
        return -1
    }

    fun start(state: MachineState) {
        if (!built || !state.hasSong) return
        apply(state)
        runTime = -0.35f
        running = true
        nextBar = 0
        missedAt = -1
        history.clear()
    }

    /** Drop a handful of loose marbles into the physics world. */
    fun pour(count: Int = 6) {
        if (!built) return
        repeat(count) { k ->
            val e = Entity()
            e.setName("loose_${looseCounter++}")
            val color = NOTE_COLORS[Random.nextInt(NOTE_COLORS.size)]
            e.addChild(model(MeshResource.createSphere(Composer.MARBLE), pbr(color, 0.05f, 0.7f, emissive = dim(color))))
            e.at(Vector3(-0.55f + 1.1f * (k + 0.5f) / count + (Random.nextFloat() - 0.5f) * 0.08f, 2.28f + Random.nextFloat() * 0.18f, Z))
            e.components.set(
                CollisionComponent(
                    collisionShape = listOf(ShapeResource.createSphere(Composer.MARBLE)),
                    physicsMaterial = PhysicsMaterialResource(0.05f, 0.05f, 0.72f),
                    collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                    collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                    collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
                )
            )
            e.components.set(
                RigidBodyComponent().apply {
                    rigidBodyMode = RigidBodyMode.DYNAMIC
                    isAffectedByGravity = true
                    collisionDetectionMode = CollisionDetectionMode.CONTINUOUS
                }
            )
            loose += e to time
            root.addChild(e)
        }
    }

    /** A physics contact was reported: ring the bar if a loose marble touched one. */
    fun contact(state: MachineState, a: Entity?, b: Entity?) {
        val bar = indexOf(a).let { if (it >= 0) it else indexOf(b) }
        if (bar < 0) return
        if (time - (lastRing[bar] ?: -9f) < 0.14f) return
        lastRing[bar] = time
        ring(state, bar, 0.7f)
    }

    private fun ring(state: MachineState, i: Int, volume: Float) {
        if (i !in kick.indices || i >= state.bars.size) return
        val bar = state.shown(i)
        kick[i] = 1f
        chimes.play(bar.degree, place(bar.center), volume)
    }

    fun tick(dt: Float, state: MachineState) {
        if (!built) return
        time += dt

        if (running && !state.hasSong) running = false
        if (running) {
            runTime += dt
            val m = state.machine
            if (runTime >= 0f) {
                while (missedAt < 0 && nextBar < m.bars.size && runTime >= m.hitTime(nextBar)) {
                    if (state.inPlace(nextBar)) {
                        ring(state, nextBar, 1f)
                        state.noteHit()
                        nextBar++
                    } else {
                        missedAt = nextBar
                    }
                }
                // After a miss the marble simply keeps falling on the arc it was on.
                val flight =
                    if (missedAt >= 0) m.flights[missedAt]
                    else m.flights.lastOrNull { it.startTime <= runTime } ?: m.flights.first()
                val local = runTime - flight.startTime
                val p = flight.at(if (missedAt >= 0) local else local.coerceAtMost(flight.duration))
                val pos = place(p)
                marble.at(pos)
                follow(pos)
                val over = if (missedAt >= 0) p.y < 0.46f || kotlin.math.abs(p.x) > 1.1f else runTime >= m.duration + 0.25f
                if (over) {
                    running = false
                    state.finished(missedAt)
                    trail.forEach { it.at(HIDDEN) }
                }
            } else {
                marble.at(place(m.release) + Vector3(0f, 0.004f * sin(time * 30f), 0f))
            }
        } else if (state.hasSong && !state.playing) {
            marble.at(place(state.machine.release) + Vector3(0f, 0.012f * sin(time * 2.4f), 0f))
        }

        // Struck bars glow and dip, then settle.
        for (i in bars.indices) {
            val k = kick[i]
            if (k <= 0f) continue
            val next = (k - dt * 1.8f).coerceAtLeast(0f)
            kick[i] = next
            val swell = if (next > 0f) 0.45f + 0.75f * next else 1f
            glows[i].at(if (next > 0f) Vector3(0f, 0f, -0.035f) else HIDDEN).scaled(Vector3(swell, swell, 1f))
            val dip = 0.016f * next * sin(next * 22f)
            if (i < state.bars.size) bars[i].at(place(state.shown(i).center) + Vector3(0f, -dip, 0f))
        }

        // Loose marbles are removed after a while.
        val old = loose.filter { time - it.second > LOOSE_LIFE }
        if (old.isNotEmpty()) {
            old.forEach { it.first.destroy() }
            loose.removeAll(old)
        }
    }

    private fun follow(pos: Vector3) {
        if (time - sampled < 0.014f) return
        sampled = time
        history.addFirst(pos)
        while (history.size > TRAIL * 2) history.removeLast()
        trail.forEachIndexed { i, dot -> dot.at(history.getOrNull((i + 1) * 2 - 1) ?: HIDDEN) }
    }

    fun destroy() = root.destroy()

    private fun place(p: P) = Vector3(p.x, p.y, Z)

    private fun wall(at: Vector3, size: Vector3): Entity {
        val e = Entity().at(at)
        e.components.set(
            CollisionComponent(
                collisionShape = listOf(ShapeResource.createBox(size)),
                physicsMaterial = PhysicsMaterialResource(0.1f, 0.1f, 0.4f),
                collisionResponseMode = CollisionResponseMode.COLLIDER_FULL,
                collisionFilter = CollisionFilter.COLLISION_FILTER_DEFAULT,
                collisionInfoDetailLevel = CollisionInfoDetailLevel.BRIEF,
            )
        )
        return e
    }

    private fun sprite(w: Float, h: Float, tint: Long, opacity: Float, texture: TextureResource = glowTex): Pair<Entity, UnlitMaterial> {
        val mat =
            UnlitMaterial.create(BlendingMode.ADD).apply {
                setBaseColorTextureParameter(MaterialTextureParameter(texture))
                setBaseColor(color(tint))
                setOpacity(opacity)
                setCullingMode(MaterialCullingMode.NONE)
                setDepthWrite(false)
            }
        return model(MeshResource.createPlane(w, h), mat) to mat
    }

    companion object {
        /** Depth of the machine plane in front of the user. */
        const val Z = -1.75f
        /** The whole machine stands this much higher than the composer's coordinates. */
        const val LIFT = 0.17f
        const val BOARD_W = 1.9f
        const val BOARD_H = 1.95f
        const val BOARD_Y = 1.45f
        private const val TRAIL = 9
        private const val LOOSE_LIFE = 9f
        private val HIDDEN = Vector3(0f, -50f, 0f)

        /** One colour per step of the scale. */
        val NOTE_COLORS = longArrayOf(0xFFE5484D, 0xFFF76B15, 0xFFF5B83D, 0xFF3DBE6A, 0xFF2EC4B6, 0xFF3E8BFF, 0xFF9B6BFF)

        fun color(hex: Long) = Color4(((hex shr 16) and 0xFF) / 255f, ((hex shr 8) and 0xFF) / 255f, (hex and 0xFF) / 255f, ((hex shr 24) and 0xFF) / 255f)

        private fun lighten(hex: Long): Long {
            fun up(v: Long) = v + (255 - v) / 2
            return 0xFF000000 or (up((hex shr 16) and 0xFF) shl 16) or (up((hex shr 8) and 0xFF) shl 8) or up(hex and 0xFF)
        }

        private fun dim(hex: Long): Long = 0xFF000000 or ((((hex shr 16) and 0xFF) / 4) shl 16) or ((((hex shr 8) and 0xFF) / 4) shl 8) or ((hex and 0xFF) / 4)

        fun pbr(hex: Long, rough: Float, metal: Float, emissive: Long = 0L): Material =
            PhysicallyBasedMaterial.create().apply {
                setBaseColor(color(hex))
                setRoughness(rough)
                setMetallic(metal)
                if (emissive != 0L) setEmissiveColor(color(emissive))
            }

        fun brass(): Material = pbr(0xFFE9B949, 0.26f, 1f)

        fun unlit(hex: Long): Material = UnlitMaterial.create().apply { setBaseColor(color(hex)) }

        fun model(mesh: MeshResource, material: Material): Entity = Entity().apply { components.set(ModelComponent(mesh, material)) }
    }
}

fun Entity.at(position: Vector3): Entity = apply { components[TransformComponent::class.java]?.position = position }

fun Entity.scaled(scale: Vector3): Entity = apply { components[TransformComponent::class.java]?.scaleVector = scale }

fun Entity.rotated(angles: EulerAngles): Entity = apply { components[TransformComponent::class.java]?.eulerAngles = angles }

operator fun Vector3.plus(o: Vector3) = Vector3(x + o.x, y + o.y, z + o.z)
