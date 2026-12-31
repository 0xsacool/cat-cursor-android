package com.catcursor.atto3.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.catcursor.atto3.model.Ledge
import com.catcursor.atto3.render.AndroidHomeRenderer
import com.catcursor.atto3.render.CatSpriteLoader
import com.catcursor.atto3.sim.Atto3CatSimulator
import kotlin.math.abs
import kotlin.math.max

@SuppressLint("ViewConstructor")
class CatOverlayView(
    context: Context,
    private val sim: Atto3CatSimulator,
    private val spriteLoader: CatSpriteLoader,
    private val density: Float,
    private val onTapStateInvalidate: () -> Unit
) : View(context) {

    var windowOriginX: Float = 0f
    var windowOriginY: Float = 0f

    private var downRawX = 0f
    private var downRawY = 0f
    private var startCatX = 0f
    private var startCatY = 0f
    private var lastRawX = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (sim.inHome) return

        val sprites = spriteLoader.getSprites(
            sim.settings.breed,
            sim.settings.customCoatArgb,
            sim.settings.customEyeArgb
        ) ?: return

        val localX = sim.catX - windowOriginX
        val localY = sim.catY - windowOriginY

        AndroidHomeRenderer.drawParticles(canvas, sim.particles, windowOriginX, windowOriginY, density)
        AndroidHomeRenderer.drawCatSprite(
            canvas = canvas,
            sprites = sprites,
            animState = sim.animState,
            inHome = false,
            homeStyle = sim.settings.homeStyle,
            walkFrame = sim.walkFrameFloat,
            facing = sim.facing,
            wallSide = sim.wallSide,
            elapsed = sim.elapsed,
            dragTiltRad = sim.dragTiltRad,
            jumpArcSin = sim.jumpSinProgress(),
            jumpT = sim.jumpNormalizedT(),
            landSquash = sim.landSquashTimer,
            topDuckAmount = sim.topDuckAmount,
            meowBubbleTimer = sim.meowBubbleTimer,
            anchorX = localX,
            anchorY = localY,
            drawSizePx = sim.catDrawSizePx,
            homeScale = sim.homeScale,
            density = density
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sim.settings.tapThrough || sim.inHome) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                startCatX = sim.catX
                startCatY = sim.catY
                sim.onCatDragStart()
                onTapStateInvalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxTotal = event.rawX - downRawX
                val dyTotal = event.rawY - downRawY
                if (abs(dxTotal) > touchSlop || abs(dyTotal) > touchSlop || sim.isDraggingCat) {
                    val deltaX = event.rawX - lastRawX
                    lastRawX = event.rawX
                    sim.onCatDragMove(startCatX + dxTotal, startCatY + dyTotal, deltaX)
                    onTapStateInvalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                sim.onCatDragEnd()
                onTapStateInvalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

@SuppressLint("ViewConstructor")
class HomeOverlayView(
    context: Context,
    private val sim: Atto3CatSimulator,
    private val spriteLoader: CatSpriteLoader,
    private val density: Float,
    private val onHomeAction: () -> Unit
) : View(context) {

    var windowOriginX: Float = 0f
    var windowOriginY: Float = 0f

    private var downRawX = 0f
    private var downRawY = 0f
    private var startHomeX = 0f
    private var startHomeY = 0f
    private var dragging = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!sim.settings.homeEnabled) return

        val localHomeX = sim.homeX - windowOriginX
        val localHomeY = sim.homeY - windowOriginY

        AndroidHomeRenderer.drawHomeLayer(
            canvas = canvas,
            style = sim.settings.homeStyle,
            cx = localHomeX,
            cy = localHomeY,
            scale = sim.homeScale,
            bounce = sim.homeBounce,
            toyAngleRad = sim.toyAngle,
            showDropTarget = sim.isDraggingCat,
            dropReady = sim.homeDropReady,
            backLayer = true
        )

        if (sim.inHome) {
            val sprites = spriteLoader.getSprites(
                sim.settings.breed,
                sim.settings.customCoatArgb,
                sim.settings.customEyeArgb
            )
            if (sprites != null) {
                val (bx, by) = sim.homeBedCenterPx()
                AndroidHomeRenderer.drawCatSprite(
                    canvas = canvas,
                    sprites = sprites,
                    animState = sim.animState,
                    inHome = true,
                    homeStyle = sim.settings.homeStyle,
                    walkFrame = 0f,
                    facing = -1,
                    wallSide = 0,
                    elapsed = sim.elapsed,
                    dragTiltRad = 0f,
                    jumpArcSin = 0f,
                    jumpT = 0f,
                    landSquash = 0f,
                    meowBubbleTimer = sim.meowBubbleTimer,
                    anchorX = bx - windowOriginX,
                    anchorY = (by - windowOriginY) + 9f * sim.homeScale,
                    drawSizePx = sim.catDrawSizePx,
                    homeScale = sim.homeScale,
                    density = density
                )
            }
            AndroidHomeRenderer.drawParticles(canvas, sim.particles, windowOriginX, windowOriginY, density)
        }

        AndroidHomeRenderer.drawHomeLayer(
            canvas = canvas,
            style = sim.settings.homeStyle,
            cx = localHomeX,
            cy = localHomeY,
            scale = sim.homeScale,
            bounce = sim.homeBounce,
            toyAngleRad = sim.toyAngle,
            showDropTarget = false,
            dropReady = false,
            backLayer = false
        )
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (sim.settings.tapThrough || !sim.settings.homeEnabled) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                startHomeX = sim.homeX
                startHomeY = sim.homeY
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                    dragging = true
                }
                if (dragging) {
                    sim.onHomeDragMove(startHomeX + dx, startHomeY + dy)
                    onHomeAction()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    sim.onHomeDragEnd()
                } else if (sim.inHome) {
                    sim.wakeFromHome(jumpToFloor = true)
                } else {
                    sim.enterHome(notify = true)
                }
                dragging = false
                onHomeAction()
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}

/**
 * Pass-through overlay shown only while dragging the cat so user can see exact snap ledges cleanly.
 */
@SuppressLint("ViewConstructor")
class DragGuideOverlayView(
    context: Context,
    private val sim: Atto3CatSimulator,
    private val density: Float
) : View(context) {

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val pillRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!sim.isDraggingCat) return

        val snapId = sim.ledgeDropSnap?.ledge?.id
        for (l in sim.activeLedges()) {
            val isSnap = l.id == snapId
            val x1 = l.x1Px(sim.screenW)
            val x2 = l.x2Px(sim.screenW)
            val y = sim.effectiveLedgeY(l)

            linePaint.color = if (isSnap) Color.rgb(16, 185, 129) else Color.argb(190, 56, 189, 248)
            linePaint.strokeWidth = (if (isSnap) 4f else 2.4f) * density
            linePaint.pathEffect = if (isSnap) null else DashPathEffect(floatArrayOf(10f * density, 6f * density), 0f)
            canvas.drawLine(x1, y, x2, y, linePaint)

            dotPaint.color = linePaint.color
            canvas.drawCircle(x1, y, 4.5f * density, dotPaint)
            canvas.drawCircle(x2, y, 4.5f * density, dotPaint)

            textPaint.textSize = 11.5f * density
            val label = if (isSnap) "✓ ปล่อยเกาะ${l.nameTh}" else l.nameTh
            val tw = textPaint.measureText(label) + 16f * density
            val cx = ((x1 + x2) * 0.5f).coerceIn(tw * 0.5f + 8f * density, sim.screenW - tw * 0.5f - 8f * density)
            val py = if (y < 44f * density) y + 18f * density else y - 16f * density
            pillPaint.color = if (isSnap) Color.argb(235, 6, 95, 70) else Color.argb(195, 15, 23, 42)
            pillRect.set(cx - tw * 0.5f, py - 11f * density, cx + tw * 0.5f, py + 11f * density)
            canvas.drawRoundRect(pillRect, 999f, 999f, pillPaint)
            canvas.drawText(label, cx, py + 4f * density, textPaint)
        }
    }
}

/**
 * Interactive full-screen Ledge Calibration overlay shown right over the user's real BYD Atto 3 Home screen
 * so they can drag any glowing card line directly onto Google Maps / YouTube Music / Atto 3 hood and Save.
 */
@SuppressLint("ViewConstructor")
class LedgeCalibrationOverlayView(
    context: Context,
    initialLedges: List<Ledge>,
    private val defaultPreset: List<Ledge>,
    private val isLandscape: Boolean,
    private val density: Float,
    private val onSave: (List<Ledge>) -> Unit,
    private val onCancel: () -> Unit
) : View(context) {

    private var working: MutableList<Ledge> = initialLedges.map { it.clamped() }.toMutableList()
    private var selectedIdx: Int = 0
    private var panelAtTopHalf: Boolean = true
    private var activeHandle: HandleMode = HandleMode.NONE
    private var startX = 0f
    private var startY = 0f
    private var origLedge: Ledge? = null

    private enum class HandleMode { NONE, MOVE_Y, DRAG_X1, DRAG_X2 }

    private val dimPaint = Paint().apply { color = Color.argb(72, 10, 15, 28) }
    private val safeZonePaint = Paint().apply { color = Color.argb(105, 239, 68, 68) }
    private val topZonePaint = Paint().apply { color = Color.argb(75, 245, 158, 11) }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val saveBtnRect = RectF()
    private val resetBtnRect = RectF()
    private val cancelBtnRect = RectF()
    private val toggleEnableRect = RectF()
    private val movePanelRect = RectF()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        canvas.drawRect(0f, 0f, w, h, dimPaint)

        // Visualize top status zone (auto-duck) and bottom AC bar danger zone (below floor line)
        val topBandBottom = h * 0.095f
        canvas.drawRect(0f, 0f, w, topBandBottom, topZonePaint)
        textPaint.color = Color.argb(230, 254, 243, 199)
        textPaint.textSize = 10.5f * density
        canvas.drawText("โซนบาร์บน (น้องแมวจะย่อตัวอัตโนมัติไม่ให้หัวหลุดเฟรม)", w * 0.5f, topBandBottom - 6f * density, textPaint)

        val floorY = (working.firstOrNull { it.id == "floor" }?.yNorm ?: 0.895f) * h
        if (floorY < h - 4f) {
            canvas.drawRect(0f, floorY, w, h, safeZonePaint)
            textPaint.color = Color.argb(240, 254, 226, 226)
            textPaint.textSize = 11f * density
            canvas.drawText("โซนแถบแอร์ / Bar ด้านล่าง — น้องจะเกาะขอบบนเส้นนี้ ไม่จมลงไปติดหลัง bar", w * 0.5f, minOf(h - 10f * density, floorY + 20f * density), textPaint)
        }

        for ((idx, l) in working.withIndex()) {
            val selected = idx == selectedIdx
            val x1 = l.x1Px(w)
            val x2 = l.x2Px(w)
            val y = l.yPx(h)

            linePaint.color = when {
                !l.enabled -> Color.argb(120, 148, 163, 184)
                selected -> Color.rgb(245, 158, 11)
                l.id == "floor" -> Color.rgb(16, 185, 129)
                else -> Color.argb(215, 56, 189, 248)
            }
            linePaint.strokeWidth = (if (selected) 4.2f else 2.8f) * density
            linePaint.pathEffect = if (l.enabled) null else DashPathEffect(floatArrayOf(8f * density, 6f * density), 0f)
            canvas.drawLine(x1, y, x2, y, linePaint)
            linePaint.pathEffect = null

            // Left & right resize handles
            val r = (if (selected) 11f else 7.5f) * density
            fillPaint.color = if (selected) Color.rgb(245, 158, 11) else if (l.id == "floor") Color.rgb(16, 185, 129) else Color.rgb(56, 189, 248)
            canvas.drawCircle(x1, y, r, fillPaint)
            canvas.drawCircle(x2, y, r, fillPaint)
            borderPaint.color = Color.WHITE
            borderPaint.strokeWidth = 2f * density
            canvas.drawCircle(x1, y, r, borderPaint)
            canvas.drawCircle(x2, y, r, borderPaint)

            // Center label pill
            textPaint.textSize = 12f * density
            val label = if (l.enabled) l.nameTh else "${l.nameTh} (ปิดอยู่)"
            val tw = textPaint.measureText(label) + 18f * density
            val lx = ((x1 + x2) * 0.5f).coerceIn(tw * 0.5f + 8f * density, w - tw * 0.5f - 8f * density)
            val ly = if (y < 52f * density) y + 18f * density else y - 18f * density
            fillPaint.color = if (selected) Color.argb(235, 120, 53, 15) else Color.argb(200, 15, 23, 42)
            val pill = RectF(lx - tw * 0.5f, ly - 12f * density, lx + tw * 0.5f, ly + 12f * density)
            canvas.drawRoundRect(pill, 999f, 999f, fillPaint)
            textPaint.color = Color.WHITE
            canvas.drawText(label, lx, ly + 4f * density, textPaint)
        }

        // Movable floating control bar (keeps out of the middle card edges)
        val barW = minOf(w - 24f * density, 580f * density)
        val barH = 96f * density
        val bx = (w - barW) * 0.5f
        val by = if (panelAtTopHalf) h * 0.27f - barH * 0.5f else h * 0.65f - barH * 0.5f
        val panel = RectF(bx, by, bx + barW, by + barH)
        fillPaint.color = Color.argb(238, 17, 24, 39)
        canvas.drawRoundRect(panel, 18f * density, 18f * density, fillPaint)
        borderPaint.color = Color.argb(140, 245, 158, 11)
        borderPaint.strokeWidth = 1.6f * density
        canvas.drawRoundRect(panel, 18f * density, 18f * density, borderPaint)

        val orientText = if (isLandscape) "แนวนอน" else "แนวตั้ง"
        val selName = working.getOrNull(selectedIdx)?.nameTh ?: ""
        textPaint.color = Color.WHITE
        textPaint.textSize = 13f * density
        canvas.drawText("ปรับขอบ $orientText · เลือก: $selName", w * 0.5f, by + 23f * density, textPaint)

        textPaint.textSize = 11.5f * density
        textPaint.color = Color.rgb(203, 213, 225)
        canvas.drawText("ลากเส้นเขียวเหนือแถบแอร์ให้พอดีขอบบนของ Bar เพื่อกันน้องติดหลังบาร์", w * 0.5f, by + 41f * density, textPaint)

        val btnY1 = by + 53f * density
        val btnY2 = by + barH - 10f * density
        val pad = 10f * density
        val gap = 7f * density
        val availW = barW - pad * 2f - gap * 4f
        val bw = availW / 5f
        var cx = bx + pad

        movePanelRect.set(cx, btnY1, cx + bw, btnY2)
        drawActionBtn(canvas, movePanelRect, if (panelAtTopHalf) "ย้ายลงล่าง" else "ย้ายขึ้นบน", Color.rgb(30, 58, 138), Color.WHITE)
        cx += bw + gap

        val selectedEnabled = working.getOrNull(selectedIdx)?.enabled ?: true
        toggleEnableRect.set(cx, btnY1, cx + bw, btnY2)
        drawActionBtn(canvas, toggleEnableRect, if (selectedEnabled) "ซ่อนเส้นนี้" else "เปิดเส้นนี้", Color.rgb(51, 65, 85), Color.WHITE)
        cx += bw + gap

        resetBtnRect.set(cx, btnY1, cx + bw, btnY2)
        drawActionBtn(canvas, resetBtnRect, "ค่าเดิม", Color.rgb(51, 65, 85), Color.WHITE)
        cx += bw + gap

        cancelBtnRect.set(cx, btnY1, cx + bw, btnY2)
        drawActionBtn(canvas, cancelBtnRect, "ยกเลิก", Color.rgb(71, 85, 105), Color.WHITE)
        cx += bw + gap

        saveBtnRect.set(cx, btnY1, cx + bw, btnY2)
        drawActionBtn(canvas, saveBtnRect, "บันทึก ✓", Color.rgb(245, 158, 11), Color.rgb(24, 24, 27))
    }

    private fun drawActionBtn(canvas: Canvas, rect: RectF, title: String, bg: Int, fg: Int) {
        fillPaint.color = bg
        canvas.drawRoundRect(rect, 999f, 999f, fillPaint)
        textPaint.color = fg
        textPaint.textSize = 11.5f * density
        canvas.drawText(title, rect.centerX(), rect.centerY() + 4f * density, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (movePanelRect.contains(x, y)) {
                    panelAtTopHalf = !panelAtTopHalf
                    invalidate()
                    return true
                }
                if (saveBtnRect.contains(x, y)) {
                    onSave(working.map { it.clamped() })
                    return true
                }
                if (cancelBtnRect.contains(x, y)) {
                    onCancel()
                    return true
                }
                if (resetBtnRect.contains(x, y)) {
                    working = defaultPreset.toMutableList()
                    selectedIdx = 0
                    invalidate()
                    return true
                }
                if (toggleEnableRect.contains(x, y)) {
                    val cur = working.getOrNull(selectedIdx)
                    if (cur != null && cur.id != "floor") {
                        working[selectedIdx] = cur.copy(enabled = !cur.enabled)
                        invalidate()
                    }
                    return true
                }

                // Hit test endpoints or line bodies
                val hitR = 26f * density
                var bestIdx = -1
                var bestMode = HandleMode.NONE
                var bestDist = hitR

                for ((idx, l) in working.withIndex()) {
                    val x1 = l.x1Px(w)
                    val x2 = l.x2Px(w)
                    val ly = l.yPx(h)
                    val d1 = kotlin.math.hypot(x - x1, y - ly)
                    val d2 = kotlin.math.hypot(x - x2, y - ly)
                    if (d1 < bestDist) {
                        bestDist = d1; bestIdx = idx; bestMode = HandleMode.DRAG_X1
                    }
                    if (d2 < bestDist) {
                        bestDist = d2; bestIdx = idx; bestMode = HandleMode.DRAG_X2
                    }
                }
                if (bestIdx == -1) {
                    var lineDist = 28f * density
                    for ((idx, l) in working.withIndex()) {
                        val x1 = l.x1Px(w)
                        val x2 = l.x2Px(w)
                        val ly = l.yPx(h)
                        if (x >= x1 - 18f * density && x <= x2 + 18f * density && abs(y - ly) < lineDist) {
                            lineDist = abs(y - ly)
                            bestIdx = idx
                            bestMode = HandleMode.MOVE_Y
                        }
                    }
                }
                if (bestIdx >= 0) {
                    selectedIdx = bestIdx
                    activeHandle = bestMode
                    startX = x
                    startY = y
                    origLedge = working[bestIdx]
                    invalidate()
                    return true
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val orig = origLedge ?: return true
                val dxNorm = (x - startX) / w
                val dyNorm = (y - startY) / h
                val updated = when (activeHandle) {
                    HandleMode.DRAG_X1 -> orig.copy(x1Norm = (orig.x1Norm + dxNorm).coerceIn(0.01f, orig.x2Norm - 0.06f))
                    HandleMode.DRAG_X2 -> orig.copy(x2Norm = (orig.x2Norm + dxNorm).coerceIn(orig.x1Norm + 0.06f, 0.99f))
                    HandleMode.MOVE_Y -> orig.copy(yNorm = (orig.yNorm + dyNorm).coerceIn(0.06f, 0.995f))
                    HandleMode.NONE -> orig
                }
                working[selectedIdx] = updated.clamped()
                invalidate()
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                activeHandle = HandleMode.NONE
                origLedge = null
                return true
            }
        }
        return true
    }
}
