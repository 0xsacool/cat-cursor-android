package com.catcursor.atto3.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.catcursor.atto3.model.CatAnimState
import com.catcursor.atto3.model.CatHomeStyle
import com.catcursor.atto3.model.ParticleKind
import com.catcursor.atto3.model.SimParticle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object AndroidHomeRenderer {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
    }
    private val spritePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val tempRectF = RectF()
    private val dstRectF = RectF()

    fun drawHomeLayer(
        canvas: Canvas,
        style: CatHomeStyle,
        cx: Float,
        cy: Float,
        scale: Float,
        bounce: Float,
        toyAngleRad: Float,
        showDropTarget: Boolean,
        dropReady: Boolean,
        backLayer: Boolean
    ) {
        val sqY = if (bounce > 0f) sin(bounce * PI.toFloat()) * 0.06f else 0f
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(scale * (1f + sqY * 0.7f), scale * (1f - sqY))

        if (backLayer) {
            drawContactShadow(canvas, 55f)
            when (style) {
                CatHomeStyle.CONDO -> drawCondoBack(canvas, toyAngleRad)
                CatHomeStyle.CUSHION -> drawCushionBack(canvas)
                CatHomeStyle.BASKET -> drawBasketBack(canvas)
                CatHomeStyle.BOX -> drawBoxBack(canvas)
                CatHomeStyle.BED -> drawBedBack(canvas)
            }
            if (showDropTarget) {
                drawDropEllipse(canvas, style, dropReady)
            }
        } else {
            when (style) {
                CatHomeStyle.CONDO -> drawCondoFront(canvas)
                CatHomeStyle.CUSHION -> drawCushionFront(canvas)
                CatHomeStyle.BASKET -> drawBasketFront(canvas)
                CatHomeStyle.BOX -> drawBoxFront(canvas)
                CatHomeStyle.BED -> drawBedFront(canvas)
            }
        }
        canvas.restore()
    }

    private fun drawContactShadow(canvas: Canvas, rx: Float) {
        fillPaint.shader = RadialGradient(
            0f, -2f, rx,
            Color.argb(72, 12, 15, 24),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )
        tempRectF.set(-rx, -12.5f, rx, 10.5f)
        canvas.drawOval(tempRectF, fillPaint)
        fillPaint.shader = null
    }

    private fun drawDropEllipse(canvas: Canvas, style: CatHomeStyle, ready: Boolean) {
        fillPaint.color = if (ready) Color.argb(56, 16, 185, 129) else Color.argb(40, 245, 158, 11)
        strokePaint.color = if (ready) Color.rgb(16, 185, 129) else Color.rgb(245, 158, 11)
        strokePaint.strokeWidth = 2.6f
        strokePaint.pathEffect = DashPathEffect(floatArrayOf(6f, 4f), 0f)
        tempRectF.set(
            style.bedDx - style.dropRx,
            style.bedDy - 4f - style.dropRy,
            style.bedDx + style.dropRx,
            style.bedDy - 4f + style.dropRy
        )
        canvas.drawOval(tempRectF, fillPaint)
        canvas.drawOval(tempRectF, strokePaint)
        strokePaint.pathEffect = null
    }

    private fun drawCondoBack(canvas: Canvas, toyAngleRad: Float) {
        // White Soft-Matte Vinyl sticker border
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 7f
        canvas.drawRect(-44f, -40f, 44f, -2f, strokePaint)
        canvas.drawRect(-47f, -43f, 47f, -34f, strokePaint)
        canvas.drawRect(-9f, -73f, 9f, -41f, strokePaint)
        canvas.drawRect(-44f, -75f, 44f, -66f, strokePaint)
        val backContour = Path().apply {
            moveTo(-42f, -73f)
            cubicTo(-42f, -104f, -26f, -110f, -15f, -96f)
            lineTo(15f, -96f)
            cubicTo(26f, -110f, 42f, -104f, 42f, -73f)
            close()
        }
        canvas.drawPath(backContour, strokePaint)

        // Lower wooden cubby
        val inkColor = Color.rgb(34, 37, 48)
        fillPaint.color = Color.rgb(246, 231, 207)
        strokePaint.color = inkColor
        strokePaint.strokeWidth = 2.2f
        tempRectF.set(-44f, -40f, 44f, -2f)
        canvas.drawRoundRect(tempRectF, 9f, 9f, fillPaint)
        canvas.drawRoundRect(tempRectF, 9f, 9f, strokePaint)

        fillPaint.color = Color.rgb(237, 210, 172)
        tempRectF.set(-47f, -43f, 47f, -34f)
        canvas.drawRoundRect(tempRectF, 4.5f, 4.5f, fillPaint)
        canvas.drawRoundRect(tempRectF, 4.5f, 4.5f, strokePaint)

        // Arched cubby doorway
        val door = Path().apply {
            moveTo(-13f, -3f)
            lineTo(-13f, -21f)
            arcTo(-13f, -34f, 13f, -8f, 180f, 180f, false)
            lineTo(13f, -3f)
            close()
        }
        fillPaint.color = Color.rgb(163, 123, 86)
        canvas.drawPath(door, fillPaint)
        canvas.drawPath(door, strokePaint)

        // Sisal post
        fillPaint.color = Color.rgb(229, 190, 130)
        tempRectF.set(-9f, -73f, 9f, -42f)
        canvas.drawRoundRect(tempRectF, 4f, 4f, fillPaint)
        canvas.drawRoundRect(tempRectF, 4f, 4f, strokePaint)

        // Hanging pom-pom toy
        canvas.save()
        canvas.translate(29f, -67f)
        canvas.rotate((toyAngleRad * 180f / PI).toFloat())
        strokePaint.strokeWidth = 1.6f
        canvas.drawLine(0f, 0f, 0f, 14f, strokePaint)
        fillPaint.color = Color.rgb(255, 143, 171)
        canvas.drawCircle(0f, 17f, 5.2f, fillPaint)
        canvas.drawCircle(0f, 17f, 5.2f, strokePaint)
        canvas.restore()

        // Upper tray + cat-ear cushion backrest
        strokePaint.strokeWidth = 2.2f
        fillPaint.color = Color.rgb(237, 210, 172)
        tempRectF.set(-44f, -75f, 44f, -66f)
        canvas.drawRoundRect(tempRectF, 4.5f, 4.5f, fillPaint)
        canvas.drawRoundRect(tempRectF, 4.5f, 4.5f, strokePaint)

        val backrest = Path().apply {
            moveTo(-42f, -73f)
            quadTo(-41f, -98f, -28f, -104f)
            quadTo(-19f, -108f, -14f, -96f)
            quadTo(0f, -98f, 14f, -96f)
            quadTo(19f, -108f, 28f, -104f)
            quadTo(41f, -98f, 42f, -73f)
            close()
        }
        fillPaint.color = Color.rgb(246, 196, 83)
        canvas.drawPath(backrest, fillPaint)
        canvas.drawPath(backrest, strokePaint)

        fillPaint.color = Color.rgb(255, 245, 220)
        tempRectF.set(-36f, -91f, 36f, -61f)
        canvas.drawOval(tempRectF, fillPaint)
    }

    private fun drawCondoFront(canvas: Canvas) {
        val rim = Path().apply {
            moveTo(-42f, -74f)
            quadTo(0f, -64f, 42f, -74f)
            lineTo(42f, -67f)
            quadTo(0f, -56f, -42f, -67f)
            close()
        }
        fillPaint.color = Color.rgb(244, 188, 70)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        canvas.drawPath(rim, fillPaint)
        canvas.drawPath(rim, strokePaint)
    }

    private fun drawCushionBack(canvas: Canvas) {
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 7f
        tempRectF.set(-48f, -38f, 48f, 2f)
        canvas.drawOval(tempRectF, strokePaint)

        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        fillPaint.color = Color.rgb(242, 158, 134)
        canvas.drawCircle(-26f, -32f, 13f, fillPaint)
        canvas.drawCircle(-26f, -32f, 13f, strokePaint)
        canvas.drawCircle(26f, -32f, 13f, fillPaint)
        canvas.drawCircle(26f, -32f, 13f, strokePaint)

        fillPaint.color = Color.rgb(251, 212, 198)
        canvas.drawCircle(-26f, -32f, 7.5f, fillPaint)
        canvas.drawCircle(26f, -32f, 7.5f, fillPaint)

        fillPaint.color = Color.rgb(242, 158, 134)
        tempRectF.set(-48f, -36f, 48f, 2f)
        canvas.drawOval(tempRectF, fillPaint)
        canvas.drawOval(tempRectF, strokePaint)

        fillPaint.color = Color.rgb(255, 245, 228)
        tempRectF.set(-36f, -32f, 36f, -6f)
        canvas.drawOval(tempRectF, fillPaint)
        canvas.drawOval(tempRectF, strokePaint)
    }

    private fun drawCushionFront(canvas: Canvas) {
        val rim = Path().apply {
            moveTo(-47f, -19f)
            quadTo(0f, -6f, 47f, -19f)
            quadTo(49f, -1f, 0f, 1f)
            quadTo(-49f, -1f, -47f, -19f)
            close()
        }
        fillPaint.color = Color.rgb(242, 158, 134)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        canvas.drawPath(rim, fillPaint)
        canvas.drawPath(rim, strokePaint)
    }

    private fun drawBasketBack(canvas: Canvas) {
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 7f
        tempRectF.set(-44f, -44f, 44f, 0f)
        canvas.drawRoundRect(tempRectF, 14f, 14f, strokePaint)

        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        fillPaint.color = Color.rgb(200, 141, 82)
        val body = Path().apply {
            arcTo(-45f, -46f, 45f, -6f, 180f, 180f, true)
            lineTo(43f, -10f)
            lineTo(-43f, -10f)
            close()
        }
        canvas.drawPath(body, fillPaint)
        canvas.drawPath(body, strokePaint)

        fillPaint.color = Color.rgb(219, 234, 254)
        tempRectF.set(-37f, -36f, 37f, -8f)
        canvas.drawOval(tempRectF, fillPaint)
        canvas.drawOval(tempRectF, strokePaint)
    }

    private fun drawBasketFront(canvas: Canvas) {
        val front = Path().apply {
            moveTo(-44f, -22f)
            quadTo(0f, -11f, 44f, -22f)
            lineTo(39f, -4f)
            quadTo(0f, 3f, -39f, -4f)
            close()
        }
        fillPaint.color = Color.rgb(223, 176, 122)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        canvas.drawPath(front, fillPaint)
        canvas.drawPath(front, strokePaint)
    }

    private fun drawBoxBack(canvas: Canvas) {
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 7f
        canvas.drawRect(-42f, -34f, 42f, -2f, strokePaint)

        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        val flap = Path().apply {
            moveTo(-42f, -34f)
            lineTo(-37f, -48f)
            lineTo(37f, -48f)
            lineTo(42f, -34f)
            close()
        }
        fillPaint.color = Color.rgb(223, 181, 131)
        canvas.drawPath(flap, fillPaint)
        canvas.drawPath(flap, strokePaint)

        fillPaint.color = Color.rgb(156, 110, 66)
        canvas.drawRect(-40f, -34f, 40f, -20f, fillPaint)

        fillPaint.color = Color.rgb(238, 248, 241)
        tempRectF.set(-34f, -34f, 34f, -14f)
        canvas.drawOval(tempRectF, fillPaint)
    }

    private fun drawBoxFront(canvas: Canvas) {
        fillPaint.color = Color.rgb(224, 181, 131)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        tempRectF.set(-42f, -26f, 42f, -1f)
        canvas.drawRoundRect(tempRectF, 3f, 3f, fillPaint)
        canvas.drawRoundRect(tempRectF, 3f, 3f, strokePaint)

        fillPaint.color = Color.rgb(124, 78, 36)
        canvas.drawCircle(0f, -9.5f, 2.3f, fillPaint)
        canvas.drawCircle(-3.2f, -12.3f, 1.3f, fillPaint)
        canvas.drawCircle(0f, -13.2f, 1.3f, fillPaint)
        canvas.drawCircle(3.2f, -12.3f, 1.3f, fillPaint)
    }

    private fun drawBedBack(canvas: Canvas) {
        strokePaint.color = Color.WHITE
        strokePaint.strokeWidth = 7f
        canvas.drawRect(-46f, -54f, 46f, -4f, strokePaint)

        val head = Path().apply {
            moveTo(-46f, -12f)
            lineTo(-46f, -46f)
            quadTo(-46f, -56f, -34f, -56f)
            lineTo(34f, -56f)
            quadTo(46f, -56f, 46f, -46f)
            lineTo(46f, -12f)
            close()
        }
        fillPaint.color = Color.rgb(243, 223, 193)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2.2f
        canvas.drawPath(head, fillPaint)
        canvas.drawPath(head, strokePaint)

        fillPaint.color = Color.rgb(255, 250, 240)
        tempRectF.set(-44f, -30f, 44f, -10f)
        canvas.drawRoundRect(tempRectF, 7f, 7f, fillPaint)
        canvas.drawRoundRect(tempRectF, 7f, 7f, strokePaint)

        fillPaint.color = Color.rgb(180, 228, 203)
        tempRectF.set(-39f, -35f, -7f, -19f)
        canvas.drawRoundRect(tempRectF, 7f, 7f, fillPaint)
        canvas.drawRoundRect(tempRectF, 7f, 7f, strokePaint)
    }

    private fun drawBedFront(canvas: Canvas) {
        val blanket = Path().apply {
            moveTo(-6f, -29f)
            quadTo(18f, -32f, 43f, -24f)
            lineTo(43f, -10f)
            lineTo(-6f, -10f)
            close()
        }
        fillPaint.color = Color.rgb(167, 220, 192)
        strokePaint.color = Color.rgb(34, 37, 48)
        strokePaint.strokeWidth = 2f
        canvas.drawPath(blanket, fillPaint)
        canvas.drawPath(blanket, strokePaint)

        fillPaint.color = Color.rgb(237, 210, 172)
        tempRectF.set(-46f, -13f, 46f, -4f)
        canvas.drawRoundRect(tempRectF, 4f, 4f, fillPaint)
        canvas.drawRoundRect(tempRectF, 4f, 4f, strokePaint)
    }

    fun drawCatSprite(
        canvas: Canvas,
        sprites: CatSpritePair,
        animState: CatAnimState,
        inHome: Boolean,
        homeStyle: CatHomeStyle,
        walkFrame: Float,
        facing: Int,
        wallSide: Int,
        elapsed: Float,
        dragTiltRad: Float,
        jumpArcSin: Float,
        jumpT: Float,
        landSquash: Float,
        topDuckAmount: Float = 0f,
        meowBubbleTimer: Float,
        anchorX: Float,
        anchorY: Float,
        drawSizePx: Float,
        homeScale: Float,
        density: Float
    ) {
        val cell = sprites.cellSizePx
        var useWalk = false
        var srcCol = 0
        var srcRow = 0
        var scaleX = 1f
        var scaleY = 1f
        var rotDeg = 0f
        var flipX = if (facing >= 0) -1f else 1f
        var footBaseline = 0.945f

        if (inHome) {
            srcCol = 3; srcRow = 1 // Sleep
            val br = sin(elapsed * 1.9f) * 0.025f
            scaleX = 1f + br
            scaleY = 1f - br
            flipX = 1f
        } else when (animState) {
            CatAnimState.HELD -> {
                srcCol = 2; srcRow = 1 // Dizzy
                scaleX = 0.93f; scaleY = 1.08f
                rotDeg = ((dragTiltRad + sin(elapsed * 8f) * 0.035f) * 180f / PI).toFloat()
            }
            CatAnimState.WALK -> {
                useWalk = true
                srcCol = (walkFrame.toInt() % 8).coerceIn(0, 7)
                srcRow = 0
                footBaseline = 0.975f
            }
            CatAnimState.WALL_CLIMB -> {
                useWalk = true
                srcCol = (walkFrame.toInt() % 8).coerceIn(0, 7)
                srcRow = 0
                footBaseline = 0.975f
                flipX = 1f
                rotDeg = if (wallSide < 0) 90f else -90f
            }
            CatAnimState.JUMP -> {
                useWalk = true
                srcCol = (walkFrame.toInt() % 8).coerceIn(0, 7)
                srcRow = 0
                footBaseline = 0.975f
                rotDeg = (-facing * 16f * cos(jumpT * PI.toFloat()))
                scaleX = 1.06f + jumpArcSin * 0.04f
                scaleY = 0.95f - jumpArcSin * 0.03f
            }
            CatAnimState.CROUCH -> {
                srcCol = 0; srcRow = 0
                scaleX = 1.14f; scaleY = 0.84f
            }
            CatAnimState.CLICK -> {
                srcCol = 0; srcRow = 1
                scaleY = 1.06f
            }
            CatAnimState.BLINK -> {
                srcCol = 1; srcRow = 0
            }
            CatAnimState.SIT, CatAnimState.SLEEP -> {
                srcCol = 0; srcRow = 0
                val br = sin(elapsed * 2.8f) * 0.018f
                scaleX = 1f - br * 0.5f
                scaleY = 1f + br
            }
        }

        if (!inHome && landSquash > 0f) {
            val u = sin((landSquash / 0.16f).coerceIn(0f, 1f) * PI.toFloat())
            scaleX *= 1f + 0.14f * u
            scaleY *= 1f - 0.14f * u
        }

        val duck = topDuckAmount.coerceIn(0f, 1f)
        if (!inHome && duck > 0.01f) {
            // Cute low-profile duck/crouch along top edge so head never clips top frame
            scaleX *= (1f - 0.08f * duck)
            scaleY *= (1f - 0.27f * duck)
        }

        val sz = if (inHome) homeStyle.catSizeDp * homeScale else drawSizePx

        // Subtle soft shadow under free cat
        if (!inHome && wallSide == 0) {
            val shadowY = if (animState == CatAnimState.HELD) anchorY + 14f * density else anchorY + 1f
            fillPaint.color = Color.argb(if (animState == CatAnimState.HELD) 40 else 65, 12, 16, 26)
            tempRectF.set(anchorX - sz * 0.30f, shadowY - 4f * density, anchorX + sz * 0.30f, shadowY + 4f * density)
            canvas.drawOval(tempRectF, fillPaint)
        }

        val bitmap = if (useWalk) sprites.walkSheet else sprites.idleSheet
        val srcRect = Rect(srcCol * cell, srcRow * cell, (srcCol + 1) * cell, (srcRow + 1) * cell)

        canvas.save()
        canvas.translate(anchorX, anchorY)
        canvas.rotate(rotDeg)
        canvas.scale(flipX * scaleX, scaleY)
        dstRectF.set(-sz / 2f, -sz * footBaseline, sz / 2f, sz * (1f - footBaseline))
        canvas.drawBitmap(bitmap, srcRect, dstRectF, spritePaint)
        canvas.restore()

        // MEOW speech bubble (flip beside head when near top edge so bubble stays visible)
        if (meowBubbleTimer > 0f) {
            val alpha = ((meowBubbleTimer / 0.25f).coerceIn(0f, 1f) * 255).toInt()
            val nearTop = duck > 0.35f || anchorY < sz * scaleY + 22f * density
            val bubbleX = if (nearTop) anchorX + (-facing) * sz * 0.48f else anchorX - 18f * density
            val bubbleY = if (nearTop) anchorY - sz * scaleY * 0.42f else anchorY - sz * scaleY - 6f * density
            canvas.save()
            canvas.translate(bubbleX, bubbleY)
            fillPaint.color = Color.argb(alpha, 255, 255, 255)
            strokePaint.color = Color.argb(alpha, 28, 30, 38)
            strokePaint.strokeWidth = 1.8f * density
            val bw = 48f * density
            val bh = 21f * density
            tempRectF.set(-bw / 2f, -bh / 2f, bw / 2f, bh / 2f)
            canvas.drawRoundRect(tempRectF, bh / 2f, bh / 2f, fillPaint)
            canvas.drawRoundRect(tempRectF, bh / 2f, bh / 2f, strokePaint)

            textPaint.color = Color.argb(alpha, 28, 30, 38)
            textPaint.textSize = 11f * density
            textPaint.isFakeBoldText = true
            canvas.drawText("MEOW!", 0f, 4f * density, textPaint)
            canvas.restore()
        }
    }

    fun drawParticles(canvas: Canvas, particles: List<SimParticle>, originX: Float, originY: Float, density: Float) {
        for (p in particles) {
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val alpha = ((1f - t) * 255).toInt().coerceIn(0, 255)
            val px = p.x - originX
            val py = p.y - originY
            when (p.kind) {
                ParticleKind.ZZZ -> {
                    textPaint.textSize = (11f + 3f * t) * density
                    textPaint.isFakeBoldText = true
                    strokePaint.color = Color.argb(alpha, 30, 41, 59)
                    strokePaint.strokeWidth = 2.2f * density
                    fillPaint.color = Color.argb(alpha, 254, 243, 199)
                    canvas.drawText("Z", px, py, strokePaint)
                    canvas.drawText("Z", px, py, fillPaint)
                }
                ParticleKind.SPARKLE -> {
                    fillPaint.color = Color.argb(alpha, 253, 224, 71)
                    canvas.drawCircle(px, py, max(1f, 3.6f * density * (1f - t)), fillPaint)
                }
                ParticleKind.DUST -> {
                    fillPaint.color = Color.argb(min(200, alpha), 255, 255, 255)
                    canvas.drawCircle(px, py, max(1f, 3.2f * density * (1f - t)), fillPaint)
                }
            }
        }
    }
}
