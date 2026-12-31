package com.catcursor.atto3.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.catcursor.atto3.MainActivity
import com.catcursor.atto3.data.CatPreferences
import com.catcursor.atto3.model.Atto3Presets
import com.catcursor.atto3.model.CatSettings
import com.catcursor.atto3.render.CatSpriteLoader
import com.catcursor.atto3.sim.Atto3CatSimulator
import com.catcursor.atto3.sound.CarSafeAudio
import kotlin.math.roundToInt

class CatOverlayService : Service() {

    private lateinit var prefs: CatPreferences
    private lateinit var windowManager: WindowManager
    private lateinit var spriteLoader: CatSpriteLoader
    private lateinit var appMonitor: ForegroundAppMonitor
    private lateinit var audio: CarSafeAudio
    private lateinit var simulator: Atto3CatSimulator

    private var density: Float = 1.5f
    private var usableW: Int = 1280
    private var usableH: Int = 660

    private var catView: CatOverlayView? = null
    private var catParams: WindowManager.LayoutParams? = null
    private var homeView: HomeOverlayView? = null
    private var homeParams: WindowManager.LayoutParams? = null
    private var dragGuideView: DragGuideOverlayView? = null
    private var dragGuideParams: WindowManager.LayoutParams? = null
    private var calibView: LedgeCalibrationOverlayView? = null
    private var calibParams: WindowManager.LayoutParams? = null

    private var catWinW: Int = 200
    private var catWinH: Int = 200
    private var homeWinW: Int = 180
    private var homeWinH: Int = 210

    private val handler = Handler(Looper.getMainLooper())
    private var frameRunning = false
    private var lastFrameNanos = 0L
    private var lastCatWinX = Int.MIN_VALUE
    private var lastCatWinY = Int.MIN_VALUE
    private var lastHomeWinX = Int.MIN_VALUE
    private var lastHomeWinY = Int.MIN_VALUE
    private var lastTapThrough = false
    private var wasDraggingCat = false

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!frameRunning) return
            val dt = if (lastFrameNanos == 0L) 0.016f else ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastFrameNanos = frameTimeNanos

            simulator.step(dt)
            syncOverlayWindowsFrame()

            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    private val usagePollRunnable = object : Runnable {
        override fun run() {
            if (frameRunning) {
                val onHome = appMonitor.isOnHomeLauncher()
                if (onHome != null) {
                    simulator.setDrivingSafeMode(!onHome)
                }
                handler.postDelayed(this, 750L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        prefs = CatPreferences(this)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        spriteLoader = CatSpriteLoader(this)
        appMonitor = ForegroundAppMonitor(this)
        audio = CarSafeAudio()

        measureUsableBounds()
        val loaded = prefs.load()
        simulator = Atto3CatSimulator(usableW.toFloat(), usableH.toFloat(), density).apply {
            applySettings(loaded)
            onMeowRequested = {
                audio.playGentleMeow(settings.soundVolume)
            }
            onHomePositionCommitted = { hx, hy ->
                val updated = prefs.load().copy(homeXNorm = hx, homeYNorm = hy)
                prefs.save(updated)
                applySettings(updated)
            }
            onParkedStateChanged = { parked ->
                val updated = prefs.load().copy(parkedInHome = parked)
                prefs.save(updated)
                updateNotification()
            }
        }

        ensureNotificationChannel()
        val notif = buildNotification(loaded)
        startForeground(NOTIF_ID, notif)

        if (Settings.canDrawOverlays(this)) {
            attachOverlayWindows(loaded)
            startLoops()
        } else {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                val s = prefs.load().copy(overlayRunning = false)
                prefs.save(s)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_RELOAD_SETTINGS -> {
                val next = prefs.load()
                simulator.applySettings(next)
                syncWindowSizesForScale(next)
                updateWindowTouchFlags(next.tapThrough)
                syncOverlayWindowsFrame(force = true)
                updateNotification()
            }

            ACTION_TOGGLE_SLEEP -> {
                if (simulator.inHome) {
                    simulator.wakeFromHome(jumpToFloor = true)
                } else {
                    val s = prefs.load().copy(homeEnabled = true, parkedInHome = true)
                    prefs.save(s)
                    simulator.applySettings(s)
                    simulator.enterHome(notify = true)
                }
                updateNotification()
            }

            ACTION_TOGGLE_TAP_THROUGH -> {
                val cur = prefs.load()
                val next = cur.copy(tapThrough = !cur.tapThrough)
                prefs.save(next)
                simulator.applySettings(next)
                updateWindowTouchFlags(next.tapThrough)
                updateNotification()
            }

            ACTION_JUMP_DEMO -> {
                simulator.jumpToNextLedge()
            }

            ACTION_RESCUE_CAT -> {
                simulator.rescueCat()
                syncOverlayWindowsFrame(force = true)
                updateNotification()
            }

            ACTION_START_CALIBRATION -> {
                openLedgeCalibrationOverlay()
            }
        }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        measureUsableBounds()
        simulator.onViewportResized(usableW.toFloat(), usableH.toFloat())
        syncWindowSizesForScale(simulator.settings)
        dragGuideParams?.let { gp ->
            gp.width = usableW
            gp.height = usableH
            dragGuideView?.let { v -> runCatching { windowManager.updateViewLayout(v, gp) } }
        }
    }

    override fun onDestroy() {
        isServiceRunning = false
        stopLoops()
        detachAllWindows()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun measureUsableBounds() {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getMetrics(dm)
        density = dm.density.coerceAtLeast(1f)
        usableW = dm.widthPixels.coerceAtLeast(320)
        usableH = dm.heightPixels.coerceAtLeast(240)
    }

    private fun attachOverlayWindows(settings: CatSettings) {
        syncWindowSizesForScale(settings)

        // 1. Pass-through guide overlay (invisible unless dragging cat)
        val guideV = DragGuideOverlayView(this, simulator, density)
        val guideP = WindowManager.LayoutParams(
            usableW,
            usableH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        guideV.visibility = View.GONE
        windowManager.addView(guideV, guideP)
        dragGuideView = guideV
        dragGuideParams = guideP

        // 2. Cat Home window (drawn behind free cat)
        val hView = HomeOverlayView(this, simulator, spriteLoader, density) {
            homeView?.invalidate()
            catView?.invalidate()
        }
        val hParams = WindowManager.LayoutParams(
            homeWinW,
            homeWinH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flagsForInteractive(settings.tapThrough),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        windowManager.addView(hView, hParams)
        homeView = hView
        homeParams = hParams

        // 3. Cat sprite floating window
        val cView = CatOverlayView(this, simulator, spriteLoader, density) {
            catView?.invalidate()
            homeView?.invalidate()
            dragGuideView?.invalidate()
        }
        val cParams = WindowManager.LayoutParams(
            catWinW,
            catWinH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flagsForInteractive(settings.tapThrough),
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        windowManager.addView(cView, cParams)
        catView = cView
        catParams = cParams
        lastTapThrough = settings.tapThrough

        syncOverlayWindowsFrame(force = true)
    }

    private fun flagsForInteractive(tapThrough: Boolean): Int {
        var flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
        if (tapThrough) {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        return flags
    }

    private fun syncWindowSizesForScale(settings: CatSettings) {
        val catBox = (116f * density * settings.catScale.coerceIn(0.75f, 1.55f)).roundToInt()
        catWinW = catBox
        catWinH = catBox

        val hScale = simulator.homeScale
        homeWinW = (128f * hScale).roundToInt().coerceAtLeast((88f * density).roundToInt())
        homeWinH = (146f * hScale).roundToInt().coerceAtLeast((100f * density).roundToInt())

        catParams?.let { cp ->
            cp.width = catWinW
            cp.height = catWinH
        }
        homeParams?.let { hp ->
            hp.width = homeWinW
            hp.height = homeWinH
        }
    }

    private fun updateWindowTouchFlags(tapThrough: Boolean) {
        if (lastTapThrough == tapThrough) return
        lastTapThrough = tapThrough
        val nextFlags = flagsForInteractive(tapThrough)
        catParams?.let { p ->
            p.flags = nextFlags
            catView?.let { v -> runCatching { windowManager.updateViewLayout(v, p) } }
        }
        homeParams?.let { p ->
            p.flags = nextFlags
            homeView?.let { v -> runCatching { windowManager.updateViewLayout(v, p) } }
        }
    }

    private fun syncOverlayWindowsFrame(force: Boolean = false) {
        val settings = simulator.settings

        // Sync guide overlay while dragging cat
        val dragging = simulator.isDraggingCat
        if (dragging != wasDraggingCat || force) {
            wasDraggingCat = dragging
            dragGuideView?.visibility = if (dragging) View.VISIBLE else View.GONE
        }
        if (dragging) {
            dragGuideView?.invalidate()
        }

        // Sync Home window
        val hv = homeView
        val hp = homeParams
        if (hv != null && hp != null) {
            val wantedVis = if (settings.homeEnabled) View.VISIBLE else View.GONE
            if (hv.visibility != wantedVis) hv.visibility = wantedVis

            val hx = (simulator.homeX - homeWinW * 0.5f).roundToInt()
            val hy = (simulator.homeY - homeWinH * 0.90f).roundToInt()
            hv.windowOriginX = hx.toFloat()
            hv.windowOriginY = hy.toFloat()
            if (force || hx != lastHomeWinX || hy != lastHomeWinY) {
                lastHomeWinX = hx
                lastHomeWinY = hy
                hp.x = hx
                hp.y = hy
                runCatching { windowManager.updateViewLayout(hv, hp) }
            }
            if (settings.homeEnabled) {
                hv.invalidate()
            }
        }

        // Sync Cat window
        val cv = catView
        val cp = catParams
        if (cv != null && cp != null) {
            val wantedVis = if (simulator.inHome) View.GONE else View.VISIBLE
            if (cv.visibility != wantedVis) cv.visibility = wantedVis

            if (!simulator.inHome) {
                val cx = (simulator.catX - catWinW * 0.5f).roundToInt()
                val cy = (simulator.catY - catWinH * 0.80f).roundToInt()
                cv.windowOriginX = cx.toFloat()
                cv.windowOriginY = cy.toFloat()
                if (force || cx != lastCatWinX || cy != lastCatWinY) {
                    lastCatWinX = cx
                    lastCatWinY = cy
                    cp.x = cx
                    cp.y = cy
                    runCatching { windowManager.updateViewLayout(cv, cp) }
                }
                cv.invalidate()
            }
        }
    }

    private fun openLedgeCalibrationOverlay() {
        if (calibView != null || !Settings.canDrawOverlays(this)) return
        val cur = prefs.load()
        val isLand = simulator.isLandscape
        val initial = cur.ledgesFor(isLand)
        val defaults = if (isLand) Atto3Presets.defaultLandscapeLedges() else Atto3Presets.defaultPortraitLedges()

        val v = LedgeCalibrationOverlayView(
            context = this,
            initialLedges = initial,
            defaultPreset = defaults,
            isLandscape = isLand,
            density = density,
            onSave = { nextLedges ->
                val latest = prefs.load()
                val calibratedFloor = nextLedges.firstOrNull { it.id == "floor" }
                val updated = latest
                    .withLedges(isLand, nextLedges)
                    .let {
                        if (calibratedFloor != null) {
                            it.copy(bottomSafeYNorm = calibratedFloor.yNorm.coerceIn(0.75f, 0.995f))
                        } else {
                            it
                        }
                    }
                prefs.save(updated)
                simulator.applySettings(updated)
                closeLedgeCalibrationOverlay()
            },
            onCancel = {
                closeLedgeCalibrationOverlay()
            }
        )
        val p = WindowManager.LayoutParams(
            usableW,
            usableH,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 0
        }
        windowManager.addView(v, p)
        calibView = v
        calibParams = p
    }

    private fun closeLedgeCalibrationOverlay() {
        calibView?.let { v -> runCatching { windowManager.removeView(v) } }
        calibView = null
        calibParams = null
    }

    private fun detachAllWindows() {
        closeLedgeCalibrationOverlay()
        catView?.let { v -> runCatching { windowManager.removeView(v) } }
        homeView?.let { v -> runCatching { windowManager.removeView(v) } }
        dragGuideView?.let { v -> runCatching { windowManager.removeView(v) } }
        catView = null
        homeView = null
        dragGuideView = null
    }

    private fun startLoops() {
        if (frameRunning) return
        frameRunning = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
        handler.postDelayed(usagePollRunnable, 500L)
    }

    private fun stopLoops() {
        frameRunning = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        handler.removeCallbacks(usagePollRunnable)
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Cat Cursor Atto 3",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                description = "แถบควบคุมน้องแมวบนหน้าจอรถ BYD Atto 3"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(prefs.load()))
    }

    private fun buildNotification(settings: CatSettings): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val sleepIntent = PendingIntent.getService(
            this, 11,
            Intent(this, CatOverlayService::class.java).setAction(ACTION_TOGGLE_SLEEP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val tapIntent = PendingIntent.getService(
            this, 12,
            Intent(this, CatOverlayService::class.java).setAction(ACTION_TOGGLE_TAP_THROUGH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 13,
            Intent(this, CatOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusDesc = buildString {
            append(settings.breed.labelTh)
            if (simulator.inHome) append(" · หลับใน${settings.homeStyle.labelTh}")
            if (settings.tapThrough) append(" · โหมดกดทะลุ")
        }

        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Cat Cursor Atto 3 กำลังทำงาน")
            .setContentText(statusDesc)
            .setSmallIcon(android.R.drawable.star_on)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (simulator.inHome) "ปลุกแมว" else "เข้าบ้าน",
                    sleepIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    null,
                    if (settings.tapThrough) "เปิดแตะแมว" else "กดทะลุ",
                    tapIntent
                ).build()
            )
            .addAction(
                Notification.Action.Builder(null, "ปิดแมว", stopIntent).build()
            )
            .build()
    }

    companion object {
        @Volatile
        var isServiceRunning: Boolean = false
            private set

        private const val CHANNEL_ID = "cat_cursor_overlay"
        private const val NOTIF_ID = 1001

        const val ACTION_STOP = "com.catcursor.atto3.ACTION_STOP"
        const val ACTION_RELOAD_SETTINGS = "com.catcursor.atto3.ACTION_RELOAD_SETTINGS"
        const val ACTION_TOGGLE_SLEEP = "com.catcursor.atto3.ACTION_TOGGLE_SLEEP"
        const val ACTION_TOGGLE_TAP_THROUGH = "com.catcursor.atto3.ACTION_TOGGLE_TAP_THROUGH"
        const val ACTION_JUMP_DEMO = "com.catcursor.atto3.ACTION_JUMP_DEMO"
        const val ACTION_RESCUE_CAT = "com.catcursor.atto3.ACTION_RESCUE_CAT"
        const val ACTION_START_CALIBRATION = "com.catcursor.atto3.ACTION_START_CALIBRATION"

        fun startOrUpdate(context: Context) {
            val intent = Intent(context, CatOverlayService::class.java).apply {
                action = ACTION_RELOAD_SETTINGS
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, CatOverlayService::class.java).setAction(action)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
