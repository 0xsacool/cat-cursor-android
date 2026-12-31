package com.catcursor.atto3.ui.main

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.provider.Settings
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.catcursor.atto3.data.CatPreferences
import com.catcursor.atto3.model.Atto3Presets
import com.catcursor.atto3.model.CatAnimState
import com.catcursor.atto3.model.CatBreed
import com.catcursor.atto3.model.CatHomeStyle
import com.catcursor.atto3.model.CatSettings
import com.catcursor.atto3.model.EdgeMode
import com.catcursor.atto3.overlay.CatOverlayService
import com.catcursor.atto3.overlay.ForegroundAppMonitor
import com.catcursor.atto3.render.AndroidHomeRenderer
import com.catcursor.atto3.render.CatSpriteLoader
import kotlinx.coroutines.delay
import kotlin.math.sin

private val COAT_SWATCHES = listOf(
    0xFFF59E0B.toInt(),
    0xFF64748B.toInt(),
    0xFFFDE68A.toInt(),
    0xFF60A5FA.toInt(),
    0xFFC084FC.toInt(),
    0xFF34D399.toInt(),
    0xFFF472B6.toInt(),
    0xFF374151.toInt()
)

private val EYE_SWATCHES = listOf(
    0xFF34D399.toInt(),
    0xFFFBBF24.toInt(),
    0xFF38BDF8.toInt(),
    0xFFA78BFA.toInt()
)

@Composable
fun MainScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val prefs = remember { CatPreferences(context) }
    val spriteLoader = remember { CatSpriteLoader(context) }
    val appMonitor = remember { ForegroundAppMonitor(context) }

    var settings by remember { mutableStateOf(prefs.load()) }
    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasUsagePerm by remember { mutableStateOf(appMonitor.hasUsageAccessPermission()) }
    var serviceAlive by remember { mutableStateOf(CatOverlayService.isServiceRunning) }

    // Refresh permissions & service status whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = Settings.canDrawOverlays(context)
                hasUsagePerm = appMonitor.hasUsageAccessPermission()
                serviceAlive = CatOverlayService.isServiceRunning
                settings = prefs.load()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(serviceAlive) {
        while (true) {
            delay(800L)
            serviceAlive = CatOverlayService.isServiceRunning
        }
    }

    fun updateSettings(next: CatSettings, syncService: Boolean = true) {
        settings = next
        prefs.save(next)
        if (syncService && (CatOverlayService.isServiceRunning || next.overlayRunning)) {
            if (Settings.canDrawOverlays(context)) {
                CatOverlayService.startOrUpdate(context)
                serviceAlive = true
            }
        }
    }

    fun toggleOverlay() {
        if (!Settings.canDrawOverlays(context)) {
            openOverlaySettings(context)
            return
        }
        if (CatOverlayService.isServiceRunning) {
            CatOverlayService.sendAction(context, CatOverlayService.ACTION_STOP)
            updateSettings(settings.copy(overlayRunning = false), syncService = false)
            serviceAlive = false
        } else {
            val next = settings.copy(overlayRunning = true)
            updateSettings(next, syncService = false)
            CatOverlayService.startOrUpdate(context)
            serviceAlive = true
        }
    }

    fun launchCalibrationOverHome() {
        if (!Settings.canDrawOverlays(context)) {
            openOverlaySettings(context)
            return
        }
        val next = settings.copy(overlayRunning = true)
        updateSettings(next, syncService = false)
        CatOverlayService.startOrUpdate(context)
        serviceAlive = true
        // Bring BYD Home Launcher to foreground, then show interactive calibration bars over real cards
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(homeIntent)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            CatOverlayService.sendAction(context, CatOverlayService.ACTION_START_CALIBRATION)
        }, 450L)
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWide = maxWidth >= 700.dp
            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.42f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HeaderPreviewCard(
                            settings = settings,
                            spriteLoader = spriteLoader,
                            serviceRunning = serviceAlive,
                            hasOverlayPerm = hasOverlayPerm,
                            onToggleOverlay = ::toggleOverlay,
                            onJumpDemo = {
                                if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_JUMP_DEMO)
                            },
                            onRescueCat = {
                                if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_RESCUE_CAT)
                            },
                            onToggleSleep = {
                                if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_TOGGLE_SLEEP)
                            },
                            onCalibrate = ::launchCalibrationOverHome
                        )
                        PermissionReadinessCard(
                            hasOverlayPerm = hasOverlayPerm,
                            hasUsagePerm = hasUsagePerm,
                            onRequestOverlay = { openOverlaySettings(context) },
                            onRequestUsage = { openUsageAccessSettings(context) }
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(0.58f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        BreedSelectorCard(settings, spriteLoader) { updateSettings(it) }
                        HomeSelectorCard(settings) { updateSettings(it) }
                        BehaviorAndSafetyCard(
                            settings = settings,
                            onUpdate = { updateSettings(it) },
                            onResetLedges = {
                                updateSettings(
                                    settings.copy(
                                        bottomSafeYNorm = 0.960f,
                                        homeYNorm = 0.960f,
                                        landscapeLedges = Atto3Presets.defaultLandscapeLedges(),
                                        portraitLedges = Atto3Presets.defaultPortraitLedges()
                                    )
                                )
                            }
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HeaderPreviewCard(
                        settings = settings,
                        spriteLoader = spriteLoader,
                        serviceRunning = serviceAlive,
                        hasOverlayPerm = hasOverlayPerm,
                        onToggleOverlay = ::toggleOverlay,
                        onJumpDemo = {
                            if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_JUMP_DEMO)
                        },
                        onRescueCat = {
                            if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_RESCUE_CAT)
                        },
                        onToggleSleep = {
                            if (serviceAlive) CatOverlayService.sendAction(context, CatOverlayService.ACTION_TOGGLE_SLEEP)
                        },
                        onCalibrate = ::launchCalibrationOverHome
                    )
                    PermissionReadinessCard(
                        hasOverlayPerm = hasOverlayPerm,
                        hasUsagePerm = hasUsagePerm,
                        onRequestOverlay = { openOverlaySettings(context) },
                        onRequestUsage = { openUsageAccessSettings(context) }
                    )
                    BreedSelectorCard(settings, spriteLoader) { updateSettings(it) }
                    HomeSelectorCard(settings) { updateSettings(it) }
                    BehaviorAndSafetyCard(
                        settings = settings,
                        onUpdate = { updateSettings(it) },
                        onResetLedges = {
                            updateSettings(
                                settings.copy(
                                    bottomSafeYNorm = 0.960f,
                                    homeYNorm = 0.960f,
                                    landscapeLedges = Atto3Presets.defaultLandscapeLedges(),
                                    portraitLedges = Atto3Presets.defaultPortraitLedges()
                                )
                            )
                        }
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun HeaderPreviewCard(
    settings: CatSettings,
    spriteLoader: CatSpriteLoader,
    serviceRunning: Boolean,
    hasOverlayPerm: Boolean,
    onToggleOverlay: () -> Unit,
    onJumpDemo: () -> Unit,
    onRescueCat: () -> Unit,
    onToggleSleep: () -> Unit,
    onCalibrate: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cat Cursor · BYD Atto 3",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "${settings.breed.labelTh} · บ้าน${settings.homeStyle.labelTh}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (serviceRunning) Color(0xFFD1FAE5) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (serviceRunning) "กำลังวิ่งบนจอรถ" else "ปิดอยู่",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (serviceRunning) Color(0xFF065F46) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live animated preview canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(144.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF151E32))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                LiveCatPreviewCanvas(settings = settings, spriteLoader = spriteLoader)
            }

            Button(
                onClick = onToggleOverlay,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (serviceRunning) Color(0xFFEF4444) else MaterialTheme.colorScheme.primary
                )
            ) {
                val label = when {
                    !hasOverlayPerm -> "อนุญาตสิทธิ์แสดงทับแอปอื่นก่อน"
                    serviceRunning -> "ซ่อนน้องแมวออกจากจอรถ"
                    else -> "เปิดน้องแมวบนจอรถเลย!"
                }
                Text(label, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onJumpDemo,
                    enabled = serviceRunning,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Text("กระโดดโชว์", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onRescueCat,
                    enabled = serviceRunning,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Text("เรียกขึ้นขอบ", fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onToggleSleep,
                    enabled = serviceRunning,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Text(
                        if (settings.parkedInHome) "ปลุกแมว" else "เข้าบ้านนอน",
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onCalibrate,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text("ปรับตำแหน่งขอบการ์ด (Maps / YT Music) ด้วยนิ้ว", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun LiveCatPreviewCanvas(settings: CatSettings, spriteLoader: CatSpriteLoader) {
    var tick by remember { mutableStateOf(0f) }
    var meowCountdown by remember { mutableStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(33L)
            tick += 0.033f
            if (meowCountdown > 0f) meowCountdown = (meowCountdown - 0.033f).coerceAtLeast(0f)
        }
    }

    AndroidView(
        modifier = Modifier
            .fillMaxSize()
            .clickable { meowCountdown = 1.1f },
        factory = { ctx -> PreviewCanvasView(ctx, spriteLoader) },
        update = { view ->
            view.settings = settings
            view.elapsed = tick
            view.meowTimer = meowCountdown
            view.invalidate()
        }
    )
}

private class PreviewCanvasView(
    context: Context,
    private val spriteLoader: CatSpriteLoader
) : View(context) {
    var settings: CatSettings = CatSettings()
    var elapsed: Float = 0f
    var meowTimer: Float = 0f

    private val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.argb(175, 56, 189, 248)
        strokeWidth = 3f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val floorY = h * 0.86f
        canvas.drawLine(18f * density, floorY, w - 18f * density, floorY, linePaint)

        val homeScale = 0.78f * density
        val homeCx = w * 0.74f
        if (settings.homeEnabled) {
            AndroidHomeRenderer.drawHomeLayer(
                canvas = canvas,
                style = settings.homeStyle,
                cx = homeCx,
                cy = floorY,
                scale = homeScale,
                bounce = 0f,
                toyAngleRad = sin(elapsed * 2.1f) * 0.09f,
                showDropTarget = false,
                dropReady = false,
                backLayer = true
            )
        }

        val sprites = spriteLoader.getSprites(
            settings.breed,
            settings.customCoatArgb,
            settings.customEyeArgb
        )
        if (sprites != null) {
            val useHome = settings.parkedInHome && settings.homeEnabled
            val cx = if (useHome) homeCx + settings.homeStyle.bedDx * homeScale else w * 0.34f
            val cy = if (useHome) floorY + settings.homeStyle.bedDy * homeScale + 9f * homeScale else floorY
            AndroidHomeRenderer.drawCatSprite(
                canvas = canvas,
                sprites = sprites,
                animState = if (useHome) CatAnimState.SLEEP else if (meowTimer > 0f) CatAnimState.CLICK else CatAnimState.SIT,
                inHome = useHome,
                homeStyle = settings.homeStyle,
                walkFrame = 0f,
                facing = -1,
                wallSide = 0,
                elapsed = elapsed,
                dragTiltRad = 0f,
                jumpArcSin = 0f,
                jumpT = 0f,
                landSquash = 0f,
                meowBubbleTimer = meowTimer,
                anchorX = cx,
                anchorY = cy,
                drawSizePx = 76f * density,
                homeScale = homeScale,
                density = density
            )
        }

        if (settings.homeEnabled) {
            AndroidHomeRenderer.drawHomeLayer(
                canvas = canvas,
                style = settings.homeStyle,
                cx = homeCx,
                cy = floorY,
                scale = homeScale,
                bounce = 0f,
                toyAngleRad = sin(elapsed * 2.1f) * 0.09f,
                showDropTarget = false,
                dropReady = false,
                backLayer = false
            )
        }
    }
}

@Composable
private fun PermissionReadinessCard(
    hasOverlayPerm: Boolean,
    hasUsagePerm: Boolean,
    onRequestOverlay: () -> Unit,
    onRequestUsage: () -> Unit
) {
    SectionCard(title = "การเตรียมพร้อมบน BYD Atto 3 (Android 10)") {
        PermissionRow(
            title = "1. แสดงทับแอปอื่น (Overlay) — จำเป็น",
            subtitle = if (hasOverlayPerm) "อนุญาตเรียบร้อยแล้ว" else "กดเพื่ออนุญาตให้น้องแมวลอยเหนือหน้าจอ",
            granted = hasOverlayPerm,
            onClick = onRequestOverlay
        )
        PermissionRow(
            title = "2. ตรวจจับหน้า Home อัตโนมัติ (Usage Access)",
            subtitle = if (hasUsagePerm) {
                "เปิดแล้ว · น้องจะลงขอบล่างทันทีเมื่อเปิด Maps/กล้อง"
            } else {
                "แนะนำให้เปิด เพื่อซ่อนจากกลางจออัตโนมัติตอนขับรถ"
            },
            granted = hasUsagePerm,
            onClick = onRequestUsage
        )
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = "เคล็ดลับ BYD DiLink: หลังติดตั้งให้เข้าไปปิด Disable Autostart สำหรับแอปนี้ในการตั้งค่ารถ เพื่อไม่ให้ระบบปิดน้องแมวเมื่อเปลี่ยนแอปครับ",
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(10.dp)
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (granted) Color(0xFFD1FAE5) else MaterialTheme.colorScheme.primaryContainer
        ) {
            Text(
                text = if (granted) "พร้อม ✓" else "ตั้งค่า",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (granted) Color(0xFF065F46) else MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BreedSelectorCard(
    settings: CatSettings,
    spriteLoader: CatSpriteLoader,
    onUpdate: (CatSettings) -> Unit
) {
    SectionCard(title = "เลือกลายน้องแมว (12 แบบ + ปรับสีเอง)") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (breed in CatBreed.entries) {
                val selected = settings.breed == breed
                val preview: Bitmap? = remember(breed) { spriteLoader.getBreedPreview(breed) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .width(104.dp)
                        .clickable { onUpdate(settings.copy(breed = breed)) }
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (preview != null) {
                            Image(
                                bitmap = preview.asImageBitmap(),
                                contentDescription = breed.labelTh,
                                modifier = Modifier.size(46.dp)
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = breed.labelTh,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (settings.breed == CatBreed.CUSTOM) {
            Spacer(Modifier.height(4.dp))
            Text("สีขน (ปรับสีเอง)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in COAT_SWATCHES) {
                    ColorDot(
                        argb = c,
                        selected = settings.customCoatArgb == c,
                        onClick = { onUpdate(settings.copy(customCoatArgb = c)) }
                    )
                }
            }
            Text("สีตา", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in EYE_SWATCHES) {
                    ColorDot(
                        argb = c,
                        selected = settings.customEyeArgb == c,
                        onClick = { onUpdate(settings.copy(customEyeArgb = c)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorDot(argb: Int, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(Color(argb))
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeSelectorCard(
    settings: CatSettings,
    onUpdate: (CatSettings) -> Unit
) {
    SectionCard(title = "บ้านและที่นอนแมว 5 แบบ (จับแมวลงไปนอนได้)") {
        ToggleRow(
            title = "วางบ้านแมวบนจอรถ",
            subtitle = "ลากย้ายตำแหน่งบ้านบนจอได้ และแตะเพื่อส่งแมวเข้า/ออก",
            checked = settings.homeEnabled,
            onCheckedChange = { onUpdate(settings.copy(homeEnabled = it)) }
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (style in CatHomeStyle.entries) {
                val selected = settings.homeStyle == style
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable {
                        onUpdate(settings.copy(homeEnabled = true, homeStyle = style))
                    }
                ) {
                    Text(
                        text = style.labelTh,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun BehaviorAndSafetyCard(
    settings: CatSettings,
    onUpdate: (CatSettings) -> Unit,
    onResetLedges: () -> Unit
) {
    SectionCard(title = "การเดิน เกาะขอบ & ความปลอดภัยบนรถ") {
        Text("โหมดพื้นที่กระโดด", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (mode in EdgeMode.entries) {
                val selected = settings.edgeMode == mode
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = if (selected) 1.8.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdate(settings.copy(edgeMode = mode)) }
                ) {
                    Text(
                        text = (if (selected) "● " else "○ ") + mode.labelTh,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        ToggleRow(
            title = "ย่อตัวอัตโนมัติเมื่อขึ้นขอบบน",
            subtitle = "น้องแมวจะก้มหมอบให้เตี้ยลงเวลาขึ้นการ์ดบนสุด ไม่ให้หัวหลุดเฟรม",
            checked = settings.autoDuckTopEdge,
            onCheckedChange = { onUpdate(settings.copy(autoDuckTopEdge = it)) }
        )

        ToggleRow(
            title = "เกาะขอบเหนือแถบแอร์ด้านล่าง (กันติดหลัง bar)",
            subtitle = "ให้น้องเดินเกาะขอบเหนือแถบแอร์/Dock ไม่ร่วงลงหลังบาร์จนจับออกไม่ได้",
            checked = settings.avoidBottomBar,
            onCheckedChange = { onUpdate(settings.copy(avoidBottomBar = it)) }
        )

        if (settings.avoidBottomBar) {
            Column {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ระดับความสูงขอบเหนือแถบแอร์", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        String.format("%.1f%%", settings.bottomSafeYNorm * 100f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = settings.bottomSafeYNorm,
                    onValueChange = { nextY ->
                        val prevY = settings.bottomSafeYNorm
                        val moveHomeToo = kotlin.math.abs(settings.homeYNorm - prevY) < 0.045f || settings.homeYNorm > nextY
                        val nextLand = settings.landscapeLedges.map { l ->
                            if (l.id == "floor") l.copy(yNorm = nextY).clamped() else l
                        }
                        val nextPort = settings.portraitLedges.map { l ->
                            if (l.id == "floor") l.copy(yNorm = nextY).clamped() else l
                        }
                        onUpdate(
                            settings.copy(
                                bottomSafeYNorm = nextY,
                                homeYNorm = if (moveHomeToo) nextY else settings.homeYNorm,
                                landscapeLedges = nextLand,
                                portraitLedges = nextPort
                            )
                        )
                    },
                    valueRange = 0.78f..0.995f
                )
                Text(
                    "เลื่อนขวาเพื่อให้แมวและคอนโดลงชิดขอบบนแถบแอร์ของรถคุณ (ขยับตามทันทีบนจอ)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        ToggleRow(
            title = "ปีนขอบซ้าย / ขวาของจอ",
            subtitle = "ให้น้องกระโดดไปไต่ขอบข้างได้บ้างเป็นระยะ",
            checked = settings.allowWallClimb,
            onCheckedChange = { onUpdate(settings.copy(allowWallClimb = it)) }
        )

        ToggleRow(
            title = "โหมดกดทะลุ (Tap-Through)",
            subtitle = "แตะผ่านตัวแมวลงไปโดน Maps/แอปด้านล่างได้ ป้องกันมือเผลอโดนตอนขับรถ",
            checked = settings.tapThrough,
            onCheckedChange = { onUpdate(settings.copy(tapThrough = it)) }
        )

        Column {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ขนาดน้องแมว", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text("${(settings.catScale * 100).toInt()}%", fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = settings.catScale,
                onValueChange = { onUpdate(settings.copy(catScale = it)) },
                valueRange = 0.70f..1.45f
            )
        }

        ToggleRow(
            title = "เสียงเมี้ยวเบาๆ เมื่อแตะตัว",
            subtitle = "ใช้ช่องเสียงแจ้งเตือนเบา ไม่แย่งโฟกัสเพลง Spotify หรือเสียงนำทาง",
            checked = settings.soundEnabled,
            onCheckedChange = { onUpdate(settings.copy(soundEnabled = it)) }
        )

        if (settings.soundEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("ความดัง", fontSize = 12.sp)
                Slider(
                    value = settings.soundVolume,
                    onValueChange = { onUpdate(settings.copy(soundVolume = it)) },
                    valueRange = 0.1f..1.0f,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        ToggleRow(
            title = "เปิดอัตโนมัติเมื่อเปิดเครื่อง / สตาร์ทรถ",
            subtitle = "เปิด Overlay อัตโนมัติเมื่อระบบรถบูตเสร็จ",
            checked = settings.startOnBoot,
            onCheckedChange = { onUpdate(settings.copy(startOnBoot = it)) }
        )

        OutlinedButton(
            onClick = onResetLedges,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("รีเซ็ตตำแหน่งเส้นขอบการ์ดกลับค่าเริ่มต้น Atto 3", fontSize = 12.sp)
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = {
                Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                content()
            }
        )
    }
}

private fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun openUsageAccessSettings(context: Context) {
    val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
