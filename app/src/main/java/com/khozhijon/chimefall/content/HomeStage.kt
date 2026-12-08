package com.khozhijon.chimefall.content

import kotlinx.coroutines.delay
import android.util.Log
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.khozhijon.chimefall.model.Composer
import com.khozhijon.chimefall.model.Studio
import com.khozhijon.chimefall.model.MachineFile
import com.khozhijon.chimefall.model.MachineState
import com.khozhijon.chimefall.model.Tunes
import com.khozhijon.chimefall.scene.MachineScene
import com.khozhijon.chimefall.scene.Parts
import com.khozhijon.chimefall.model.RoomComposer
import com.khozhijon.chimefall.scene.RoomScene
import com.pico.spatial.core.ecs.Entity
import com.khozhijon.chimefall.scene.at
import com.khozhijon.chimefall.scene.rotated
import com.khozhijon.chimefall.sound.Chimes
import com.khozhijon.chimefall.model.Mode
import com.pico.spatial.core.ecs.TransformComponent
import com.pico.spatial.core.ecs.event.CollisionEvents
import com.pico.spatial.core.math.EulerAngles
import com.pico.spatial.core.math.Vector3
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialDragGesture
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.platform.LengthUnit
import com.pico.spatial.ui.platform.LocalPhysicalLengthConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "Chimefall"
private const val PANEL = "panel"
private const val GUIDE = "guide"

/**
 * Capture aid: `adb shell setprop debug.chime.timescale 0.25` slows the song marble and the physics
 * world together, so a slow emulator can be recorded in slow motion. Defaults to 1.
 */
private fun captureTimeScale(): Float =
    try {
        val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java, String::class.java)
        ((get.invoke(null, "debug.chime.timescale", "1") as String).toFloatOrNull() ?: 1f).coerceIn(0.1f, 1f)
    } catch (e: Exception) {
        1f
    }

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val timeScale = remember { captureTimeScale() }
    val chimes = remember { Chimes(context.applicationContext) }
    val scene = remember { MachineScene(chimes, timeScale) }
    val room = remember { RoomScene(chimes) }
    val speakers = remember { Entity() }
    var state by remember { mutableStateOf<MachineState?>(null) }
    var sceneReady by remember { mutableStateOf(false) }
    var guide by remember { mutableStateOf<Entity?>(null) }
    var roomShown by remember { mutableIntStateOf(0) }

    DisposableEffect(Unit) {
        onDispose {
            scene.destroy()
            room.root.destroy()
            speakers.destroy()
            chimes.release()
        }
    }

    // Composing the machines is a search; keep it off the main thread.
    LaunchedEffect(Unit) {
        val started = System.currentTimeMillis()
        val mine = MachineState.savedTune(context.applicationContext)
        val machines =
            withContext(Dispatchers.Default) {
                val bundled =
                    runCatching { context.assets.open(MachineFile.NAME).bufferedReader().use { it.readText() } }
                        .getOrNull()
                        ?.let { MachineFile.decode(it, Tunes.all) }
                        ?: Tunes.all.map { Composer.build(it) }
                bundled + listOfNotNull(mine?.let { Studio.build(it) })
            }
        Log.i(TAG, "composed ${machines.size} machines in ${System.currentTimeMillis() - started} ms")
        state = MachineState(context.applicationContext, machines)
    }

    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.structureVersion to s.layoutVersion }.collect { scene.apply(s) }
    }
    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.run }.collect { if (it > 0) if (s.inRoom) room.start() else scene.start(s) }
    }
    // Swap the board for the surrounding machine and back.
    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { Triple(s.inRoom, s.mode, s.machine.tune) }.collect { (inRoom, _, tune) ->
            if (inRoom) {
                scene.root.at(Vector3(0f, -50f, 0f))
                val hung = withContext(Dispatchers.Default) { RoomComposer.build(tune) }
                room.show(hung)
                room.apply(s)
                roomShown++
            } else {
                room.hide()
                scene.root.at(Vector3(0f, MachineScene.LIFT, 0f))
            }
        }
    }

    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.roomVersion }.collect { room.apply(s) }
    }

    // By ear: sound a trade, or the song as it should be.
    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.trades }.drop(1).collect { room.traded(s.lastTrade.first, s.lastTrade.second) }
    }
    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.songs }.drop(1).collect { room.hum() }
    }

    // Move the floating note to whatever needs doing next.
    LaunchedEffect(state, sceneReady, guide) {
        val s = state ?: return@LaunchedEffect
        val note = guide ?: return@LaunchedEffect
        snapshotFlow { listOf(s.guide != null, s.guideBar, s.roomVersion, roomShown) }.collect {
            val spot = if (s.guide != null) room.guideSpot(s) else null
            if (spot == null) {
                note.at(Vector3(0f, -60f, 0f))
            } else {
                note.at(spot.first).rotated(EulerAngles(0f, -spot.second, 0f))
            }
        }
    }

    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.pours }.collect { if (it > 0) scene.pour() }
    }

    LaunchedEffect(state, sceneReady) {
        val s = state ?: return@LaunchedEffect
        if (!sceneReady) return@LaunchedEffect
        snapshotFlow { s.previews }.collect { if (it > 0) scene.preview(s.previewDegree) }
    }

    val scope = rememberCoroutineScope()
    val build: () -> Unit = {
        state?.let { s ->
            s.startBuilding()?.let { tune ->
                scope.launch {
                    val t = System.currentTimeMillis()
                    val machine = withContext(Dispatchers.Default) { Studio.build(tune) }
                    Log.i(TAG, "built user tune, ${tune.notes.size} notes: ${machine != null} in ${System.currentTimeMillis() - t} ms")
                    s.built(machine)
                }
            }
        }
    }

    // The tune keeps its own clock. Tied to the render loop it stumbled over the beat, and dragged,
    // whenever the headset or the emulator dropped frames. Frames still say whether the stage is shown.
    val frameAt = remember { longArrayOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { frameAt[0] = System.nanoTime() }
    }
    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        while (true) {
            delay(8)
            val now = System.nanoTime()
            val dt = ((now - last) / 1e9f).coerceAtMost(0.25f)
            last = now
            if (now - frameAt[0] > 1_000_000_000L) continue
            state?.let {
                scene.tick(dt * timeScale, it)
                if (it.inRoom) room.tick(dt * timeScale, it)
            }
        }
    }

    val converter = LocalPhysicalLengthConverter.current
    val density = LocalDensity.current

    SpatialView(
        modifier =
            Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { tap ->
                        val s = state ?: return@detectSpatialTapGesture
                        if (s.inRoom) {
                            val n = room.indexOf(tap.targetEntity)
                            if (room.isMarble(tap.targetEntity)) s.play() else if (n >= 0 && s.tapBar(n)) room.ring(n, 0.8f)
                        } else {
                            val i = scene.indexOf(tap.targetEntity)
                            if (i >= 0) scene.tap(s, i)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectSpatialDragGesture(
                        context,
                        targetedToEntity = TargetEntity.any(),
                        onDragEnd = { end ->
                            val s = state ?: return@detectSpatialDragGesture
                            if (s.inRoom) s.settle(room.indexOf(end.targetEntity)) else s.release(scene.indexOf(end.targetEntity))
                        },
                    ) { drag ->
                        val s = state ?: return@detectSpatialDragGesture
                        if (s.mode == Mode.COMPOSE) return@detectSpatialDragGesture
                        if (s.inRoom) {
                            val bar = room.indexOf(drag.targetEntity)
                            if (bar >= 0) {
                                val down = with(density) { converter.dpToLength(drag.dragAmount.y.toDp(), LengthUnit.Meters) }
                                s.lift(bar, -down)
                            }
                            return@detectSpatialDragGesture
                        }
                        val i = scene.indexOf(drag.targetEntity)
                        if (i < 0) return@detectSpatialDragGesture
                        val dx = with(density) { converter.dpToLength(drag.dragAmount.x.toDp(), LengthUnit.Meters) }
                        val dy = with(density) { converter.dpToLength(drag.dragAmount.y.toDp(), LengthUnit.Meters) }
                        s.drag(i, dx, -dy)
                    }
                },
        attachments = {
            AttachmentPanel(PANEL) { ControlPanel(state, build) }
            AttachmentPanel(GUIDE) { GuideNote(state) }
        },
        initial = { content, attachments ->
            scene.build(Parts.load())
            content.addEntity(scene.root)
            room.build(Parts.load())
            content.addEntity(room.root)
            speakers.at(Vector3(0f, MachineScene.LIFT, 0f))
            content.addEntity(speakers)
            chimes.attach(speakers)
            content.subscribe(CollisionEvents.Enter::class.java) { event -> state?.let { scene.contact(it, event.entityA, event.entityB) } }
            attachments.entity(PANEL)?.let { panel ->
                panel.at(Vector3(0f, 1.11f, -1.2f)).rotated(EulerAngles(-24f, 0f, 0f))
                panel.components[TransformComponent::class.java]?.scaleVector = Vector3(0.74f, 0.74f, 0.74f)
                content.addEntity(panel)
            }
            attachments.entity(GUIDE)?.let { note ->
                note.at(Vector3(0f, -60f, 0f))
                content.addEntity(note)
                guide = note
            }
            sceneReady = true
        },
    )
}
