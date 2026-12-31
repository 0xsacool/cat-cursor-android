package com.catcursor.atto3.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import com.catcursor.atto3.model.CatBreed
import kotlin.math.abs

data class CatSpritePair(
    val idleSheet: Bitmap,
    val walkSheet: Bitmap,
    val cellSizePx: Int
)

class CatSpriteLoader(context: Context) {

    private val assets = context.applicationContext.assets
    private var activeKey: String? = null
    private var activePair: CatSpritePair? = null
    private val previewCache = mutableMapOf<String, Bitmap>()

    @Synchronized
    fun getSprites(
        breed: CatBreed,
        customCoatArgb: Int,
        customEyeArgb: Int
    ): CatSpritePair? {
        val cacheKey = if (breed.isCustom) {
            "custom_${customCoatArgb}_${customEyeArgb}"
        } else {
            breed.spriteKey
        }
        if (activeKey == cacheKey && activePair != null) {
            return activePair
        }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = 2 // 256px cells -> 128px cells (~500 KB RAM total for active breed)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val idlePath = "sprites/${breed.spriteKey}.png"
        val walkPath = "sprites/walk/${breed.spriteKey}.png"

        val baseIdle = runCatching {
            assets.open(idlePath).use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return activePair
        val baseWalk = runCatching {
            assets.open(walkPath).use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return activePair

        val finalIdle = if (breed.isCustom) tintTuxedoBitmap(baseIdle, customCoatArgb, customEyeArgb) else baseIdle
        val finalWalk = if (breed.isCustom) tintTuxedoBitmap(baseWalk, customCoatArgb, customEyeArgb) else baseWalk

        val prev = activePair
        val cell = finalIdle.width / 4
        val next = CatSpritePair(finalIdle, finalWalk, cell)
        activePair = next
        activeKey = cacheKey

        if (prev != null && prev !== next) {
            if (!prev.idleSheet.isRecycled) prev.idleSheet.recycle()
            if (!prev.walkSheet.isRecycled) prev.walkSheet.recycle()
        }
        return next
    }

    @Synchronized
    fun getBreedPreview(breed: CatBreed): Bitmap? {
        val key = breed.id
        previewCache[key]?.let { if (!it.isRecycled) return it }

        val opts = BitmapFactory.Options().apply {
            inSampleSize = 4 // 256 -> 64px cell thumbnail
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val full = runCatching {
            assets.open("sprites/${breed.spriteKey}.png").use { BitmapFactory.decodeStream(it, null, opts) }
        }.getOrNull() ?: return null
        val cell = full.width / 4
        val cropped = Bitmap.createBitmap(full, 0, 0, cell, cell)
        full.recycle()
        previewCache[key] = cropped
        return cropped
    }

    private fun tintTuxedoBitmap(src: Bitmap, coatArgb: Int, eyeArgb: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        src.recycle()

        val cr = Color.red(coatArgb) / 255f
        val cg = Color.green(coatArgb) / 255f
        val cb = Color.blue(coatArgb) / 255f

        val er = Color.red(eyeArgb) / 255f
        val eg = Color.green(eyeArgb) / 255f
        val eb = Color.blue(eyeArgb) / 255f

        for (i in pixels.indices) {
            val px = pixels[i]
            val a = Color.alpha(px)
            if (a < 16) continue
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)

            // Recolor dark charcoal coat areas of tuxedo template while keeping white paws/chest/sticker edge
            val lum = 0.299f * r + 0.587f * g + 0.114f * b
            val chroma = maxOf(r, g, b) - minOf(r, g, b)
            if (g > r + 14 && g > b + 6 && lum > 70f) {
                // Green eye highlights -> user's eye tint
                val intensity = (lum / 210f).coerceIn(0.4f, 1.15f)
                pixels[i] = Color.argb(
                    a,
                    (er * 255f * intensity).toInt().coerceIn(0, 255),
                    (eg * 255f * intensity).toInt().coerceIn(0, 255),
                    (eb * 255f * intensity).toInt().coerceIn(0, 255)
                )
            } else if (lum in 42f..128f && chroma < 26) {
                // Mid-dark charcoal fur -> target custom coat color preserving matte shading
                val shade = (lum / 96f).coerceIn(0.45f, 1.18f)
                pixels[i] = Color.argb(
                    a,
                    (cr * 255f * shade).toInt().coerceIn(0, 255),
                    (cg * 255f * shade).toInt().coerceIn(0, 255),
                    (cb * 255f * shade).toInt().coerceIn(0, 255)
                )
            } else if (r > g + 35 && r > b + 35 && lum in 90f..210f && abs(g - b) < 25) {
                // Inner ear/nose subtle warmth preserved
                continue
            }
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    fun sourceRectForPose(cell: Int, col: Int, row: Int): Rect =
        Rect(col * cell, row * cell, (col + 1) * cell, (row + 1) * cell)
}
