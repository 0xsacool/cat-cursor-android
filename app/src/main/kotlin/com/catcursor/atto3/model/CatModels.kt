package com.catcursor.atto3.model

import kotlin.math.abs

enum class CatBreed(
    val id: String,
    val labelTh: String,
    val badgeTh: String,
    val isMine: Boolean = false,
    val isCustom: Boolean = false
) {
    MINE_TABBY("mine-tabby", "สลิด (แมวคุณ)", "ลายจริงจากรูป", isMine = true),
    MINE_CALICO("mine-calico", "สามสี (แมวคุณ)", "ลายจริงจากรูป", isMine = true),
    MINE_BLACK("mine-black", "ดำปลอกคอ (แมวคุณ)", "ลายจริงจากรูป", isMine = true),
    MINE_TORTIE("mine-tortie", "กระดองเต่า (แมวคุณ)", "ลายจริงจากรูป", isMine = true),
    ORANGE("orange", "ส้ม", "Soft-Matte Vinyl"),
    BLACK("black", "ดำล้วน", "Soft-Matte Vinyl"),
    CALICO("calico", "สามสี", "Soft-Matte Vinyl"),
    TUXEDO("tuxedo", "ทักซิโด้", "Soft-Matte Vinyl"),
    SIAMESE("siamese", "วิเชียรมาศ", "Soft-Matte Vinyl"),
    KHAOMANEE("khaomanee", "ขาวมณี", "Soft-Matte Vinyl"),
    BLUE("blue", "เทาบริติช", "Soft-Matte Vinyl"),
    SAKURA("sakura", "ชมพูซากุระ", "Soft-Matte Vinyl"),
    CUSTOM("custom", "ปรับสีเอง", "Custom Tint", isCustom = true);

    val spriteKey: String
        get() = if (this == CUSTOM) "tuxedo" else id

    companion object {
        fun fromId(id: String?): CatBreed =
            entries.firstOrNull { it.id == id } ?: MINE_TABBY
    }
}

enum class CatHomeStyle(
    val id: String,
    val labelTh: String,
    val bedDx: Float,
    val bedDy: Float,
    val dropRx: Float,
    val dropRy: Float,
    val catSizeDp: Float
) {
    CONDO("condo", "คอนโด", 0f, -75f, 52f, 30f, 60f),
    CUSHION("cushion", "เบาะ", 0f, -22f, 54f, 26f, 64f),
    BASKET("basket", "ตะกร้า", 0f, -25f, 52f, 26f, 60f),
    BOX("box", "กล่องลัง", 0f, -33f, 52f, 27f, 62f),
    BED("bed", "เตียงนอน", -4f, -24f, 56f, 28f, 62f);

    companion object {
        fun fromId(id: String?): CatHomeStyle =
            entries.firstOrNull { it.id == id } ?: CONDO
    }
}

enum class EdgeMode(val id: String, val labelTh: String) {
    AUTO("auto", "สลับอัตโนมัติ (Home↔ขับรถ)"),
    HOME_LEDGES("home", "เกาะขอบการ์ดหน้า Home"),
    EDGES_ONLY("edges", "เดินเฉพาะขอบบน/ล่าง");

    companion object {
        fun fromId(id: String?): EdgeMode =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class LedgeScope {
    ALWAYS,     // Active in both Home and Driving modes (e.g. bottom edge above AC)
    HOME_ONLY,  // Active on Home dashboard cards (Maps card, YT Music, Car hood)
    DRIVE_ONLY  // Active when in fullscreen app/Maps so top edge doesn't clash with top cards
}

data class Ledge(
    val id: String,
    val nameTh: String,
    val x1Norm: Float,
    val x2Norm: Float,
    val yNorm: Float,
    val scope: LedgeScope = LedgeScope.HOME_ONLY,
    val enabled: Boolean = true
) {
    fun clamped(): Ledge {
        val a = minOf(x1Norm, x2Norm).coerceIn(0.01f, 0.96f)
        val b = maxOf(x1Norm, x2Norm).coerceIn(a + 0.04f, 0.99f)
        return copy(
            x1Norm = a,
            x2Norm = b,
            yNorm = yNorm.coerceIn(0.06f, 0.995f)
        )
    }

    fun x1Px(w: Float): Float = x1Norm * w
    fun x2Px(w: Float): Float = x2Norm * w
    fun yPx(h: Float): Float = yNorm * h
}

object Atto3Presets {
    fun defaultLandscapeLedges(): List<Ledge> = listOf(
        Ledge("maps-top", "ขอบบน Google Maps", 0.360f, 0.970f, 0.112f, LedgeScope.HOME_ONLY),
        Ledge("cards-top", "ขอบบนนาฬิกา/ลมยาง", 0.030f, 0.335f, 0.112f, LedgeScope.HOME_ONLY),
        Ledge("car-hood", "ฝากระโปรง Atto 3", 0.165f, 0.335f, 0.340f, LedgeScope.HOME_ONLY),
        Ledge("ytmusic-top", "ขอบบน YT Music", 0.030f, 0.335f, 0.475f, LedgeScope.HOME_ONLY),
        Ledge("maps-bottom", "เกาะขอบล่าง Maps / เหนือ Dock", 0.355f, 0.970f, 0.798f, LedgeScope.HOME_ONLY),
        Ledge("screen-top", "ขอบบนจอ (เต็มจอ·ย่อตัว)", 0.040f, 0.960f, 0.112f, LedgeScope.DRIVE_ONLY),
        Ledge("floor", "เกาะขอบเหนือแถบแอร์", 0.030f, 0.970f, 0.960f, LedgeScope.ALWAYS)
    )

    fun defaultPortraitLedges(): List<Ledge> = listOf(
        Ledge("p-top-card", "ขอบบนการ์ด (ย่อตัว)", 0.040f, 0.960f, 0.110f, LedgeScope.HOME_ONLY),
        Ledge("p-mid-card", "ขอบกลางจอ (วิดเจ็ต)", 0.040f, 0.960f, 0.480f, LedgeScope.HOME_ONLY),
        Ledge("p-dock-top", "เกาะขอบเหนือ Dock", 0.040f, 0.960f, 0.805f, LedgeScope.HOME_ONLY),
        Ledge("p-screen-top", "ขอบบนจอ (เต็มจอ·ย่อตัว)", 0.040f, 0.960f, 0.110f, LedgeScope.DRIVE_ONLY),
        Ledge("floor", "เกาะขอบเหนือแถบแอร์", 0.030f, 0.970f, 0.960f, LedgeScope.ALWAYS)
    )

    fun mergeWithDefaults(saved: List<Ledge>, defaults: List<Ledge>): List<Ledge> {
        if (saved.isEmpty()) return defaults
        val byId = saved.associateBy { it.id }
        return defaults.map { def ->
            val found = byId[def.id]
            if (found != null) found.clamped() else def
        }
    }
}

data class CatSettings(
    val overlayRunning: Boolean = false,
    val breed: CatBreed = CatBreed.MINE_TABBY,
    val customCoatArgb: Int = 0xFFF59E0B.toInt(),
    val customEyeArgb: Int = 0xFF34D399.toInt(),
    val catScale: Float = 1.0f,
    val edgeMode: EdgeMode = EdgeMode.AUTO,
    val allowWallClimb: Boolean = true,
    val autoDuckTopEdge: Boolean = true,
    val avoidBottomBar: Boolean = true,
    val bottomSafeYNorm: Float = 0.960f,
    val homeEnabled: Boolean = true,
    val homeStyle: CatHomeStyle = CatHomeStyle.CONDO,
    val homeXNorm: Float = 0.349f,
    val homeYNorm: Float = 0.960f,
    val parkedInHome: Boolean = false,
    val tapThrough: Boolean = false,
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.45f,
    val startOnBoot: Boolean = false,
    val landscapeLedges: List<Ledge> = Atto3Presets.defaultLandscapeLedges(),
    val portraitLedges: List<Ledge> = Atto3Presets.defaultPortraitLedges()
) {
    fun ledgesFor(isLandscape: Boolean): List<Ledge> =
        if (isLandscape) landscapeLedges else portraitLedges

    fun withLedges(isLandscape: Boolean, next: List<Ledge>): CatSettings =
        if (isLandscape) copy(landscapeLedges = next) else copy(portraitLedges = next)

    fun validateOrientationChange(screenW: Float, screenH: Float): Boolean =
        abs(screenW) >= abs(screenH)
}

enum class CatAnimState {
    SIT,
    BLINK,
    WALK,
    CROUCH,
    JUMP,
    WALL_CLIMB,
    HELD,
    SLEEP,
    CLICK
}

enum class ParticleKind {
    DUST,
    SPARKLE,
    ZZZ
}

data class SimParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    var life: Float,
    val maxLife: Float,
    val kind: ParticleKind
)

data class DropTargetMatch(
    val ledge: Ledge,
    val snapX: Float,
    val snapY: Float
)
