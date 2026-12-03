package com.khozhijon.chimefall.scene

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.pico.spatial.core.ecs.resource.TextureCreateOption
import com.pico.spatial.core.ecs.resource.TextureEncoding
import com.pico.spatial.core.ecs.resource.TextureMipmapMode
import com.pico.spatial.core.ecs.resource.TextureResource
import kotlin.math.sin
import kotlin.random.Random

/** Textures painted at start-up: the walnut board and the soft light sprite. */
object Art {
    fun texture(bitmap: Bitmap, name: String): TextureResource =
        TextureResource.create(
            bitmap,
            TextureCreateOption().apply {
                this.name = name
                textureEncoding = TextureEncoding.SRGB
                mipmapMode = TextureMipmapMode.GENERATE_ALL
            },
        )

    fun glow(): Bitmap {
        val px = 256
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        Canvas(b).drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(px / 2f, px / 2f, px / 2f, intArrayOf(-0x1, 0x99999999.toInt(), 0x2E2E2E2E, 0), floatArrayOf(0f, 0.25f, 0.6f, 1f), Shader.TileMode.CLAMP)
        })
        return b
    }

    /** A broader light for strikes: its centre is hidden behind the bar, so the rim must carry it. */
    fun flare(): Bitmap {
        val px = 256
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        Canvas(b).drawCircle(px / 2f, px / 2f, px / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(px / 2f, px / 2f, px / 2f, intArrayOf(-0x1, 0xF2F2F2F2.toInt(), 0xA8A8A8A8.toInt(), 0x44444444, 0), floatArrayOf(0f, 0.3f, 0.55f, 0.78f, 1f), Shader.TileMode.CLAMP)
        })
        return b
    }

    /** A rounded walnut board with grain, a brass inlay and faint staff lines. */
    fun board(w: Int = 1024, h: Int = 1024): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val shape = RectF(8f, 8f, w - 8f, h - 8f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(0xFF3A2216.toInt(), 0xFF54331F.toInt(), 0xFF2E1A11.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(shape, 70f, 70f, paint)
        c.save()
        c.clipRect(30f, 30f, w - 30f, h - 30f)
        val rnd = Random(4)
        val grain = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        repeat(240) {
            val x = rnd.nextFloat() * w
            grain.color = if (it % 3 == 0) 0x22E2B07A else 0x33150A05
            grain.strokeWidth = 1f + rnd.nextFloat() * 3.5f
            val path = android.graphics.Path()
            path.moveTo(x, 0f)
            var y = 0f
            while (y < h) {
                y += 40f
                path.lineTo(x + 14f * sin(y / (90f + it % 7 * 22f) + it) + (rnd.nextFloat() - 0.5f) * 4f, y)
            }
            c.drawPath(path, grain)
        }
        c.restore()
        val brass = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE9B949.toInt(); strokeWidth = 9f }
        c.drawRoundRect(RectF(26f, 26f, w - 26f, h - 26f), 52f, 52f, brass)
        brass.strokeWidth = 2.5f
        c.drawRoundRect(RectF(44f, 44f, w - 44f, h - 44f), 40f, 40f, brass)
        brass.color = 0x33FFD98A
        for (group in 0 until 4) for (line in 0 until 5) {
            val y = 190f + group * 210f + line * 17f
            c.drawLine(70f, y, w - 70f, y, brass)
        }
        for ((x, y) in listOf(66f to 66f, w - 66f to 66f, 66f to h - 66f, w - 66f to h - 66f)) {
            c.drawCircle(x, y, 13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE9B949.toInt() })
            c.drawCircle(x - 3f, y - 3f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE9B0.toInt() })
        }
        return b
    }
}
