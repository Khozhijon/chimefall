package com.khozhijon.chimefall.scene

import android.util.Log
import com.pico.spatial.core.ecs.Entity

/**
 * The cabinet, funnel and bowl, authored in Blender by `blender/make_machine.py` and shipped as GLB
 * files in assets/models. If one cannot be loaded, the scene builds that part from SDK primitives.
 */
class Parts(val cabinet: Entity?, val funnel: Entity?, val bowl: Entity?) {
    companion object {
        val NONE = Parts(null, null, null)

        private suspend fun entity(name: String): Entity? =
            try {
                Entity.loadSuspend("asset://models/$name.glb")
            } catch (e: Exception) {
                Log.w("Chimefall", "model $name unavailable: $e")
                null
            }

        suspend fun load(): Parts {
            val started = System.currentTimeMillis()
            val parts = Parts(entity("cabinet"), entity("funnel"), entity("bowl"))
            Log.i("Chimefall", "models: ${listOfNotNull(parts.cabinet, parts.funnel, parts.bowl).size} of 3 in ${System.currentTimeMillis() - started} ms")
            return parts
        }
    }
}
