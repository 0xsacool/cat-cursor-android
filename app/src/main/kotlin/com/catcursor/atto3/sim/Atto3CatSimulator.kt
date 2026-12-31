package com.catcursor.atto3.sim

import com.catcursor.atto3.model.Atto3Presets
import com.catcursor.atto3.model.CatAnimState
import com.catcursor.atto3.model.CatSettings
import com.catcursor.atto3.model.DropTargetMatch
import com.catcursor.atto3.model.EdgeMode
import com.catcursor.atto3.model.Ledge
import com.catcursor.atto3.model.LedgeScope
import com.catcursor.atto3.model.ParticleKind
import com.catcursor.atto3.model.SimParticle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pure Kotlin cat physics, edge-jumping, wall-climbing, and Cat Home state machine.
 * All coordinates are expressed in device pixels (px) scaled cleanly by `density`.
 */
class Atto3CatSimulator(
    initialWidthPx: Float = 1280f,
    initialHeightPx: Float = 660f,
    private val density: Float = 1.5f,
    private val random: Random = Random.Default
) {
    var screenW: Float = max(320f, initialWidthPx)
        private set
    var screenH: Float = max(240f, initialHeightPx)
        private set
    val isLandscape: Boolean
        get() = screenW >= screenH

    var settings: CatSettings = CatSettings()
        private set

    // True when UsageStats (or manual EDGES_ONLY) puts the cat in driving-safe edge mode
    var inDrivingSafeMode: Boolean = false
        private set

    // Cat foot anchor position in screen pixels
    var catX: Float = screenW * 0.58f
        private set
    var catY: Float = screenH * 0.992f
        private set
    var facing: Int = -1 // -1 = left, +1 = right

    var animState: CatAnimState = CatAnimState.SIT
        private set
    var currentLedgeId: String = "floor"
        private set
    var walkFrameFloat: Float = 0f
        private set

    // Home position (base bottom-center in pixels)
    var homeX: Float = screenW * 0.349f
        private set
    var homeY: Float = screenH * 0.992f
        private set
    var inHome: Boolean = false
        private set
    var homeBounce: Float = 0f
        private set
    var toyAngle: Float = 0f
        private set

    // Timers & expressive feedback
    var elapsed: Float = 0f
        private set
    var meowBubbleTimer: Float = 0f
        private set
    var landSquashTimer: Float = 0f
        private set
    var homeDropReady: Boolean = false
        private set
    var ledgeDropSnap: DropTargetMatch? = null
        private set
    var isDraggingCat: Boolean = false
        private set
    var isDraggingHome: Boolean = false
        private set
    var dragTiltRad: Float = 0f
        private set

    // Wall climb tracking (-1 left wall, +1 right wall, 0 none)
    var wallSide: Int = 0
        private set
    private var wallTargetY: Float = 0f

    // Jump kinematics
    private var jumpStartX: Float = catX
    private var jumpStartY: Float = catY
    private var jumpEndX: Float = catX
    private var jumpEndY: Float = catY
    private var jumpTargetLedgeId: String = "floor"
    private var jumpTargetWallSide: Int = 0
    private var jumpDur: Float = 0.6f
    private var jumpT: Float = 0f
    private var jumpArcPx: Float = 90f

    private var patrolTargetX: Float = catX
    private var actionCooldown: Float = 1.6f
    private var blinkTimer: Float = 2.4f
    private var crouchTimer: Float = 0f
    private var clickTimer: Float = 0f
    private var dragMoved: Boolean = false
    private var zzzTimer: Float = 0f

    val particles: MutableList<SimParticle> = mutableListOf()

    var onMeowRequested: (() -> Unit)? = null
    var onHomePositionCommitted: ((Float, Float) -> Unit)? = null
    var onParkedStateChanged: ((Boolean) -> Unit)? = null

    val catDrawSizePx: Float
        get() = 62f * density * settings.catScale

    val homeScale: Float
        get() = 0.66f * density * settings.catScale.coerceIn(0.8f, 1.3f)

    init {
        snapHomeFromSettings()
        if (settings.parkedInHome && settings.homeEnabled) {
            enterHome(notify = false)
        } else {
            val floor = activeLedges().lastOrNull() ?: Atto3Presets.defaultLandscapeLedges().last()
            currentLedgeId = floor.id
            catX = clampXOnLedge(floor, screenW * 0.56f)
            catY = floor.yPx(screenH)
        }
    }

    fun applySettings(next: CatSettings) {
        val prevScale = settings.catScale
        settings = next
        snapHomeFromSettings()
        if (!next.homeEnabled && inHome) {
            wakeFromHome(jumpToFloor = true)
        } else if (next.parkedInHome && next.homeEnabled && !inHome && !isDraggingCat) {
            enterHome(notify = false)
        } else if (!next.parkedInHome && inHome && !isDraggingCat) {
            wakeFromHome(jumpToFloor = true)
        }
        val effectiveDrive = computeEffectiveDriveMode()
        if (effectiveDrive != inDrivingSafeMode) {
            setDrivingSafeMode(effectiveDrive)
        } else if (abs(prevScale - next.catScale) > 0.01f && !inHome && animState != CatAnimState.JUMP) {
            reclampCatToActiveLedge()
        }
    }

    fun onViewportResized(newW: Float, newH: Float) {
        val cleanW = max(320f, newW)
        val cleanH = max(240f, newH)
        if (abs(cleanW - screenW) < 1f && abs(cleanH - screenH) < 1f) return
        val xRatio = (catX / screenW).coerceIn(0.05f, 0.95f)
        screenW = cleanW
        screenH = cleanH
        snapHomeFromSettings()
        if (inHome) {
            val (bx, by) = homeBedCenterPx()
            catX = bx
            catY = by + 10f * density
        } else {
            val cur = activeLedges().firstOrNull { it.id == currentLedgeId } ?: safeFloorLedge()
            currentLedgeId = cur.id
            catX = clampXOnLedge(cur, xRatio * screenW)
            catY = cur.yPx(screenH)
            animState = CatAnimState.SIT
            wallSide = 0
        }
    }

    fun setDrivingSafeMode(driving: Boolean) {
        val effective = when (settings.edgeMode) {
            EdgeMode.HOME_LEDGES -> false
            EdgeMode.EDGES_ONLY -> true
            EdgeMode.AUTO -> driving
        }
        if (inDrivingSafeMode == effective) return
        inDrivingSafeMode = effective
        if (inHome || isDraggingCat) return

        val currentLedge = settings.ledgesFor(isLandscape).firstOrNull { it.id == currentLedgeId }
        val active = activeLedges()
        val stillAllowed = active.any { it.id == currentLedgeId }
        if (!stillAllowed || (effective && currentLedge?.scope == LedgeScope.HOME_ONLY)) {
            val floor = safeFloorLedge()
            val safeX = clampXOnLedge(floor, catX)
            startJumpTo(safeX, floor.yPx(screenH), floor.id)
        }
    }

    private fun computeEffectiveDriveMode(): Boolean = when (settings.edgeMode) {
        EdgeMode.HOME_LEDGES -> false
        EdgeMode.EDGES_ONLY -> true
        EdgeMode.AUTO -> inDrivingSafeMode
    }

    fun activeLedges(): List<Ledge> {
        val effectiveDrive = computeEffectiveDriveMode()
        val list = settings.ledgesFor(isLandscape).filter { l ->
            if (!l.enabled) return@filter false
            when (l.scope) {
                LedgeScope.ALWAYS -> true
                LedgeScope.HOME_ONLY -> !effectiveDrive
                LedgeScope.DRIVE_ONLY -> effectiveDrive
            }
        }
        return if (list.isNotEmpty()) list else listOf(safeFloorLedge())
    }

    private fun safeFloorLedge(): Ledge {
        val ledges = settings.ledgesFor(isLandscape)
        return ledges.firstOrNull { it.id == "floor" }
            ?: ledges.lastOrNull()
            ?: Ledge("floor", "ขอบล่าง", 0.03f, 0.97f, 0.992f, LedgeScope.ALWAYS)
    }

    private fun snapHomeFromSettings() {
        val marginX = 48f * density
        homeX = (settings.homeXNorm * screenW).coerceIn(marginX, screenW - marginX)
        homeY = (settings.homeYNorm * screenH).coerceIn(90f * density, screenH * 0.995f)
    }

    fun homeBedCenterPx(): Pair<Float, Float> {
        val m = settings.homeStyle
        return Pair(homeX + m.bedDx * homeScale, homeY + m.bedDy * homeScale)
    }

    private fun clampXOnLedge(ledge: Ledge, targetPx: Float): Float {
        val pad = 26f * density
        val minX = ledge.x1Px(screenW) + pad
        val maxX = max(minX, ledge.x2Px(screenW) - pad)
        return targetPx.coerceIn(minX, maxX)
    }

    private fun reclampCatToActiveLedge() {
        val ledge = activeLedges().firstOrNull { it.id == currentLedgeId } ?: safeFloorLedge()
        currentLedgeId = ledge.id
        catX = clampXOnLedge(ledge, catX)
        catY = ledge.yPx(screenH)
    }

    fun jumpToNextLedge() {
        if (isDraggingCat) return
        if (inHome) wakeFromHome(jumpToFloor = false)

        val ledges = activeLedges()
        val others = ledges.filter { it.id != currentLedgeId }
        val pool = if (others.isNotEmpty()) others else ledges

        // Occasionally wall-climb if enabled and no climb currently active
        if (settings.allowWallClimb && wallSide == 0 && random.nextFloat() < 0.22f) {
            val side = if (catX < screenW * 0.5f) -1 else 1
            val targetX = if (side < 0) 24f * density else screenW - 24f * density
            val targetY = (screenH * (0.25f + random.nextFloat() * 0.45f))
            startJumpToWall(targetX, targetY, side)
            return
        }

        val next = pool[random.nextInt(pool.size)]
        val minX = next.x1Px(screenW) + 30f * density
        val maxX = max(minX + 4f, next.x2Px(screenW) - 30f * density)
        val tx = minX + random.nextFloat() * (maxX - minX)
        startJumpTo(tx, next.yPx(screenH), next.id)
    }

    fun startJumpTo(tx: Float, ty: Float, ledgeId: String) {
        inHome = false
        wallSide = 0
        val dx = tx - catX
        val dy = ty - catY
        if (abs(dx) > 4f) facing = if (dx >= 0f) 1 else -1
        jumpStartX = catX
        jumpStartY = catY
        jumpEndX = tx
        jumpEndY = ty
        jumpTargetLedgeId = ledgeId
        jumpTargetWallSide = 0
        val dist = hypot(dx, dy)
        jumpDur = (0.38f + dist / (560f * density)).coerceIn(0.45f, 0.90f)
        val verticalBoost = if (jumpStartY > jumpEndY) 46f * density else 28f * density
        jumpArcPx = (dist * 0.23f + verticalBoost).coerceIn(48f * density, 145f * density)
        jumpT = 0f
        crouchTimer = 0.14f
        animState = CatAnimState.CROUCH
    }

    private fun startJumpToWall(tx: Float, ty: Float, side: Int) {
        inHome = false
        wallSide = 0
        val dx = tx - catX
        val dy = ty - catY
        if (abs(dx) > 4f) facing = if (dx >= 0f) 1 else -1
        jumpStartX = catX
        jumpStartY = catY
        jumpEndX = tx
        jumpEndY = ty
        jumpTargetLedgeId = currentLedgeId
        jumpTargetWallSide = side
        val dist = hypot(dx, dy)
        jumpDur = (0.38f + dist / (560f * density)).coerceIn(0.45f, 0.85f)
        jumpArcPx = (dist * 0.20f + 30f * density).coerceIn(42f * density, 120f * density)
        jumpT = 0f
        crouchTimer = 0.14f
        animState = CatAnimState.CROUCH
    }

    fun enterHome(notify: Boolean = true) {
        if (!settings.homeEnabled) return
        inHome = true
        wallSide = 0
        animState = CatAnimState.SLEEP
        homeBounce = 1.0f
        val (bx, by) = homeBedCenterPx()
        catX = bx
        catY = by + 10f * density
        spawnParticles(bx, by - 18f * density, ParticleKind.ZZZ, 2)
        if (notify) {
            onParkedStateChanged?.invoke(true)
        }
    }

    fun wakeFromHome(jumpToFloor: Boolean = true) {
        if (!inHome) return
        inHome = false
        homeBounce = 0.7f
        onParkedStateChanged?.invoke(false)
        if (jumpToFloor) {
            val floor = safeFloorLedge()
            val offset = if (homeX > screenW * 0.5f) -64f * density else 64f * density
            val tx = clampXOnLedge(floor, homeX + offset)
            startJumpTo(tx, floor.yPx(screenH), floor.id)
        } else {
            animState = CatAnimState.SIT
        }
    }

    fun triggerMeow() {
        meowBubbleTimer = 1.3f
        if (!inHome && animState != CatAnimState.JUMP) {
            animState = CatAnimState.CLICK
            clickTimer = 0.40f
        }
        spawnParticles(catX, catY - 32f * density, ParticleKind.SPARKLE, 5)
        if (settings.soundEnabled) {
            onMeowRequested?.invoke()
        }
    }

    // ===== POINTER DRAG INTERACTIONS =====

    fun onCatDragStart() {
        isDraggingCat = true
        dragMoved = false
        dragTiltRad = 0f
    }

    fun onCatDragMove(rawCenterX: Float, rawFootY: Float, deltaX: Float) {
        if (!isDraggingCat) return
        if (abs(deltaX) > 2f || !dragMoved) {
            dragMoved = true
            if (inHome) {
                inHome = false
                onParkedStateChanged?.invoke(false)
            }
            wallSide = 0
            animState = CatAnimState.HELD
        }
        val padX = 28f * density
        catX = rawCenterX.coerceIn(padX, screenW - padX)
        catY = rawFootY.coerceIn(40f * density, screenH - 12f * density)
        dragTiltRad = (dragTiltRad * 0.74f + (deltaX / density) * 0.014f).coerceIn(-0.36f, 0.36f)
        homeDropReady = isNearHomeDrop(catX, catY)
        ledgeDropSnap = if (homeDropReady) null else findNearestDropLedge(catX, catY, 54f * density)
    }

    fun onCatDragEnd() {
        if (!isDraggingCat) return
        isDraggingCat = false
        if (!dragMoved) {
            if (inHome) {
                wakeFromHome(jumpToFloor = true)
            } else {
                triggerMeow()
            }
        } else if (homeDropReady && settings.homeEnabled) {
            enterHome(notify = true)
        } else if (ledgeDropSnap != null) {
            val match = ledgeDropSnap!!
            currentLedgeId = match.ledge.id
            catX = match.snapX
            catY = match.snapY
            animState = CatAnimState.SIT
            landSquashTimer = 0.16f
            actionCooldown = 1.8f
            spawnParticles(catX, catY, ParticleKind.DUST, 4)
        } else {
            // Fall gracefully onto the nearest ledge below or safe floor
            val candidate = activeLedges()
                .filter { l ->
                    val ly = l.yPx(screenH)
                    ly >= catY - 12f * density &&
                        catX >= l.x1Px(screenW) - 24f * density &&
                        catX <= l.x2Px(screenW) + 24f * density
                }
                .minByOrNull { it.yPx(screenH) }
                ?: safeFloorLedge()
            startJumpTo(clampXOnLedge(candidate, catX), candidate.yPx(screenH), candidate.id)
        }
        homeDropReady = false
        ledgeDropSnap = null
        dragTiltRad = 0f
    }

    fun onHomeDragMove(newHomeX: Float, newHomeY: Float) {
        isDraggingHome = true
        val marginX = 48f * density
        homeX = newHomeX.coerceIn(marginX, screenW - marginX)
        homeY = newHomeY.coerceIn(90f * density, screenH * 0.995f)
        if (inHome) {
            val (bx, by) = homeBedCenterPx()
            catX = bx
            catY = by + 10f * density
        }
    }

    fun onHomeDragEnd() {
        if (!isDraggingHome) return
        isDraggingHome = false
        homeBounce = 0.65f
        val xNorm = (homeX / screenW).coerceIn(0.05f, 0.95f)
        val yNorm = (homeY / screenH).coerceIn(0.15f, 0.995f)
        settings = settings.copy(homeXNorm = xNorm, homeYNorm = yNorm)
        onHomePositionCommitted?.invoke(xNorm, yNorm)
    }

    fun isNearHomeDrop(xPx: Float, footYPx: Float): Boolean {
        if (!settings.homeEnabled) return false
        val m = settings.homeStyle
        val (bx, by) = homeBedCenterPx()
        val rx = m.dropRx * homeScale + 18f * density
        val ry = m.dropRy * homeScale + 24f * density
        val dx = (xPx - bx) / rx
        val dy = (footYPx - 16f * density - by) / ry
        return (dx * dx + dy * dy) <= 1.3f
    }

    fun findNearestDropLedge(xPx: Float, footYPx: Float, maxDistPx: Float): DropTargetMatch? {
        var best: DropTargetMatch? = null
        var bestDist = maxDistPx
        for (l in activeLedges()) {
            val sx = clampXOnLedge(l, xPx)
            val sy = l.yPx(screenH)
            val d = hypot(xPx - sx, footYPx - sy)
            if (d < bestDist) {
                bestDist = d
                best = DropTargetMatch(l, sx, sy)
            }
        }
        return best
    }

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        elapsed += dt
        if (homeBounce > 0f) homeBounce = max(0f, homeBounce - dt * 2.4f)
        if (landSquashTimer > 0f) landSquashTimer = max(0f, landSquashTimer - dt)
        if (meowBubbleTimer > 0f) meowBubbleTimer = max(0f, meowBubbleTimer - dt)
        toyAngle = sin(elapsed * 2.2f) * 0.09f

        // Update particles
        var i = particles.size - 1
        while (i >= 0) {
            val p = particles[i]
            p.life += dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            if (p.life >= p.maxLife) {
                particles.removeAt(i)
            }
            i--
        }

        if (isDraggingCat) return

        if (inHome) {
            zzzTimer -= dt
            if (zzzTimer <= 0f) {
                zzzTimer = 1.4f + random.nextFloat() * 0.9f
                val (bx, by) = homeBedCenterPx()
                spawnParticles(bx + 10f * density, by - 22f * density, ParticleKind.ZZZ, 1)
            }
            return
        }

        when (animState) {
            CatAnimState.CROUCH -> {
                crouchTimer -= dt
                if (crouchTimer <= 0f) {
                    animState = CatAnimState.JUMP
                    jumpT = 0f
                    spawnParticles(jumpStartX, jumpStartY, ParticleKind.DUST, 4)
                }
            }

            CatAnimState.JUMP -> {
                jumpT += dt / jumpDur
                if (jumpT >= 1f) {
                    catX = jumpEndX
                    catY = jumpEndY
                    if (jumpTargetWallSide != 0) {
                        wallSide = jumpTargetWallSide
                        animState = CatAnimState.WALL_CLIMB
                        wallTargetY = (catY - 90f * density).coerceIn(72f * density, screenH - 72f * density)
                        actionCooldown = 1.4f + random.nextFloat()
                        landSquashTimer = 0.14f
                    } else {
                        currentLedgeId = jumpTargetLedgeId
                        animState = CatAnimState.SIT
                        landSquashTimer = 0.16f
                        actionCooldown = 1.8f + random.nextFloat() * 2.2f
                        spawnParticles(catX, catY, ParticleKind.DUST, 4)
                    }
                } else {
                    val u = jumpT
                    catX = jumpStartX + (jumpEndX - jumpStartX) * u
                    catY = jumpStartY + (jumpEndY - jumpStartY) * u - sin(u * PI.toFloat()) * jumpArcPx
                    walkFrameFloat = (walkFrameFloat + dt * 10f) % 8f
                }
            }

            CatAnimState.WALL_CLIMB -> {
                val dy = wallTargetY - catY
                if (abs(dy) > 4f) {
                    val step = min(abs(dy), 65f * density * dt)
                    catY += if (dy > 0f) step else -step
                    walkFrameFloat = (walkFrameFloat + dt * 10f) % 8f
                } else {
                    actionCooldown -= dt
                    if (actionCooldown <= 0f) {
                        val ledges = activeLedges()
                        val target = ledges[random.nextInt(ledges.size)]
                        val tx = clampXOnLedge(target, if (wallSide < 0) screenW * 0.22f else screenW * 0.78f)
                        startJumpTo(tx, target.yPx(screenH), target.id)
                    }
                }
            }

            CatAnimState.CLICK -> {
                clickTimer -= dt
                if (clickTimer <= 0f) {
                    animState = CatAnimState.SIT
                }
            }

            CatAnimState.WALK -> {
                val ledge = activeLedges().firstOrNull { it.id == currentLedgeId } ?: safeFloorLedge()
                val diff = patrolTargetX - catX
                if (abs(diff) <= 5f * density) {
                    catX = patrolTargetX
                    animState = CatAnimState.SIT
                    actionCooldown = 1.3f + random.nextFloat() * 2.0f
                } else {
                    facing = if (diff >= 0f) 1 else -1
                    val nextX = catX + facing * (92f * density * dt)
                    catX = clampXOnLedge(ledge, nextX)
                    catY = ledge.yPx(screenH)
                    walkFrameFloat = (walkFrameFloat + dt * 11.5f) % 8f
                }
            }

            CatAnimState.SIT, CatAnimState.BLINK -> {
                blinkTimer -= dt
                if (blinkTimer <= 0f) {
                    animState = if (animState == CatAnimState.BLINK) CatAnimState.SIT else CatAnimState.BLINK
                    blinkTimer = if (animState == CatAnimState.BLINK) 0.16f else 2.2f + random.nextFloat() * 2.4f
                }

                actionCooldown -= dt
                if (actionCooldown <= 0f) {
                    val roll = random.nextFloat()
                    if (roll < 0.56f) {
                        jumpToNextLedge()
                    } else {
                        val ledge = activeLedges().firstOrNull { it.id == currentLedgeId } ?: safeFloorLedge()
                        val minX = ledge.x1Px(screenW) + 28f * density
                        val maxX = max(minX + 4f, ledge.x2Px(screenW) - 28f * density)
                        patrolTargetX = minX + random.nextFloat() * (maxX - minX)
                        animState = CatAnimState.WALK
                    }
                }
            }

            CatAnimState.HELD, CatAnimState.SLEEP -> Unit
        }
    }

    fun jumpSinProgress(): Float = if (animState == CatAnimState.JUMP) sin(jumpT * PI.toFloat()) else 0f
    fun jumpNormalizedT(): Float = if (animState == CatAnimState.JUMP) jumpT else 0f

    private fun spawnParticles(x: Float, y: Float, kind: ParticleKind, count: Int) {
        repeat(count) {
            val a = random.nextFloat() * (PI.toFloat() * 2f)
            val sp = if (kind == ParticleKind.ZZZ) 14f * density else (28f + random.nextFloat() * 34f) * density
            particles.add(
                SimParticle(
                    x = x + (random.nextFloat() - 0.5f) * 14f * density,
                    y = y + (random.nextFloat() - 0.5f) * 6f * density,
                    vx = if (kind == ParticleKind.ZZZ) (random.nextFloat() - 0.3f) * 10f * density else cos(a) * sp,
                    vy = if (kind == ParticleKind.ZZZ) (-18f - random.nextFloat() * 10f) * density else -abs(sin(a)) * sp - 10f * density,
                    life = 0f,
                    maxLife = if (kind == ParticleKind.ZZZ) 1.55f else 0.48f,
                    kind = kind
                )
            )
        }
    }
}
