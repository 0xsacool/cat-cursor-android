package com.catcursor.atto3.data

import android.content.Context
import android.content.SharedPreferences
import com.catcursor.atto3.model.Atto3Presets
import com.catcursor.atto3.model.CatBreed
import com.catcursor.atto3.model.CatHomeStyle
import com.catcursor.atto3.model.CatSettings
import com.catcursor.atto3.model.EdgeMode
import com.catcursor.atto3.model.Ledge
import com.catcursor.atto3.model.LedgeScope
import org.json.JSONArray
import org.json.JSONObject

class CatPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): CatSettings {
        val landDef = Atto3Presets.defaultLandscapeLedges()
        val portDef = Atto3Presets.defaultPortraitLedges()
        val schemaVer = prefs.getInt(KEY_SCHEMA_VER, 1)

        var homeY = prefs.getFloat(KEY_HOME_Y, 0.960f).coerceIn(0.15f, 0.995f)
        var bottomSafe = prefs.getFloat(KEY_BOTTOM_SAFE_Y, 0.960f).coerceIn(0.75f, 0.995f)
        var rawLand = decodeLedges(prefs.getString(KEY_LAND_LEDGES, null))
        var rawPort = decodeLedges(prefs.getString(KEY_PORT_LEDGES, null))

        if (schemaVer < CURRENT_SCHEMA_VER) {
            if (homeY > 0.985f || kotlin.math.abs(homeY - 0.892f) < 0.005f) homeY = 0.960f
            if (kotlin.math.abs(bottomSafe - 0.895f) < 0.005f || kotlin.math.abs(bottomSafe - 0.940f) < 0.005f) {
                bottomSafe = 0.960f
            }
            rawLand = migrateLedgesToV3(rawLand, landDef, bottomSafe)
            rawPort = migrateLedgesToV3(rawPort, portDef, bottomSafe)
        }

        val loaded = CatSettings(
            overlayRunning = prefs.getBoolean(KEY_OVERLAY_RUNNING, false),
            breed = CatBreed.fromId(prefs.getString(KEY_BREED, CatBreed.MINE_TABBY.id)),
            customCoatArgb = prefs.getInt(KEY_CUSTOM_COAT, 0xFFF59E0B.toInt()),
            customEyeArgb = prefs.getInt(KEY_CUSTOM_EYE, 0xFF34D399.toInt()),
            catScale = prefs.getFloat(KEY_CAT_SCALE, 1.0f).coerceIn(0.65f, 1.6f),
            edgeMode = EdgeMode.fromId(prefs.getString(KEY_EDGE_MODE, EdgeMode.AUTO.id)),
            allowWallClimb = prefs.getBoolean(KEY_ALLOW_WALL, true),
            autoDuckTopEdge = prefs.getBoolean(KEY_AUTO_DUCK_TOP, true),
            avoidBottomBar = prefs.getBoolean(KEY_AVOID_BOTTOM_BAR, true),
            bottomSafeYNorm = bottomSafe,
            homeEnabled = prefs.getBoolean(KEY_HOME_ENABLED, true),
            homeStyle = CatHomeStyle.fromId(prefs.getString(KEY_HOME_STYLE, CatHomeStyle.CONDO.id)),
            homeXNorm = prefs.getFloat(KEY_HOME_X, 0.349f).coerceIn(0.05f, 0.95f),
            homeYNorm = homeY,
            parkedInHome = prefs.getBoolean(KEY_PARKED, false),
            tapThrough = prefs.getBoolean(KEY_TAP_THROUGH, false),
            soundEnabled = prefs.getBoolean(KEY_SOUND_ENABLED, false),
            soundVolume = prefs.getFloat(KEY_SOUND_VOL, 0.45f).coerceIn(0f, 1f),
            startOnBoot = prefs.getBoolean(KEY_START_BOOT, false),
            landscapeLedges = Atto3Presets.mergeWithDefaults(rawLand, landDef),
            portraitLedges = Atto3Presets.mergeWithDefaults(rawPort, portDef)
        )
        if (schemaVer < CURRENT_SCHEMA_VER) {
            save(loaded)
        }
        return loaded
    }

    private fun migrateLedgesToV3(saved: List<Ledge>, defaults: List<Ledge>, bottomSafe: Float): List<Ledge> {
        if (saved.isEmpty()) return defaults
        val defById = defaults.associateBy { it.id }
        return saved.map { l ->
            val def = defById[l.id] ?: return@map l
            when {
                l.id == "floor" && (l.yNorm > 0.985f || kotlin.math.abs(l.yNorm - 0.895f) < 0.005f) ->
                    def.copy(yNorm = bottomSafe, enabled = l.enabled)
                (l.id == "maps-top" || l.id == "cards-top" || l.id == "p-top-card") && l.yNorm < 0.08f ->
                    def.copy(enabled = l.enabled)
                l.id == "maps-bottom" && kotlin.math.abs(l.yNorm - 0.840f) < 0.015f ->
                    def.copy(enabled = l.enabled)
                else -> l
            }
        }
    }

    fun save(settings: CatSettings) {
        prefs.edit()
            .putInt(KEY_SCHEMA_VER, CURRENT_SCHEMA_VER)
            .putBoolean(KEY_OVERLAY_RUNNING, settings.overlayRunning)
            .putString(KEY_BREED, settings.breed.id)
            .putInt(KEY_CUSTOM_COAT, settings.customCoatArgb)
            .putInt(KEY_CUSTOM_EYE, settings.customEyeArgb)
            .putFloat(KEY_CAT_SCALE, settings.catScale)
            .putString(KEY_EDGE_MODE, settings.edgeMode.id)
            .putBoolean(KEY_ALLOW_WALL, settings.allowWallClimb)
            .putBoolean(KEY_AUTO_DUCK_TOP, settings.autoDuckTopEdge)
            .putBoolean(KEY_AVOID_BOTTOM_BAR, settings.avoidBottomBar)
            .putFloat(KEY_BOTTOM_SAFE_Y, settings.bottomSafeYNorm)
            .putBoolean(KEY_HOME_ENABLED, settings.homeEnabled)
            .putString(KEY_HOME_STYLE, settings.homeStyle.id)
            .putFloat(KEY_HOME_X, settings.homeXNorm)
            .putFloat(KEY_HOME_Y, settings.homeYNorm)
            .putBoolean(KEY_PARKED, settings.parkedInHome)
            .putBoolean(KEY_TAP_THROUGH, settings.tapThrough)
            .putBoolean(KEY_SOUND_ENABLED, settings.soundEnabled)
            .putFloat(KEY_SOUND_VOL, settings.soundVolume)
            .putBoolean(KEY_START_BOOT, settings.startOnBoot)
            .putString(KEY_LAND_LEDGES, encodeLedges(settings.landscapeLedges))
            .putString(KEY_PORT_LEDGES, encodeLedges(settings.portraitLedges))
            .apply()
    }

    private fun encodeLedges(list: List<Ledge>): String {
        val arr = JSONArray()
        for (l in list) {
            arr.put(
                JSONObject().apply {
                    put("id", l.id)
                    put("nameTh", l.nameTh)
                    put("x1", l.x1Norm.toDouble())
                    put("x2", l.x2Norm.toDouble())
                    put("y", l.yNorm.toDouble())
                    put("scope", l.scope.name)
                    put("enabled", l.enabled)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeLedges(raw: String?): List<Ledge> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val scope = runCatching {
                        LedgeScope.valueOf(o.optString("scope", LedgeScope.HOME_ONLY.name))
                    }.getOrDefault(LedgeScope.HOME_ONLY)
                    add(
                        Ledge(
                            id = o.getString("id"),
                            nameTh = o.optString("nameTh", "ขอบการ์ด"),
                            x1Norm = o.getDouble("x1").toFloat(),
                            x2Norm = o.getDouble("x2").toFloat(),
                            yNorm = o.getDouble("y").toFloat(),
                            scope = scope,
                            enabled = o.optBoolean("enabled", true)
                        ).clamped()
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val PREFS_NAME = "cat_cursor_atto3_prefs"
        private const val CURRENT_SCHEMA_VER = 3
        private const val KEY_SCHEMA_VER = "prefs_schema_ver"
        private const val KEY_OVERLAY_RUNNING = "overlay_running"
        private const val KEY_BREED = "breed"
        private const val KEY_CUSTOM_COAT = "custom_coat"
        private const val KEY_CUSTOM_EYE = "custom_eye"
        private const val KEY_CAT_SCALE = "cat_scale"
        private const val KEY_EDGE_MODE = "edge_mode"
        private const val KEY_ALLOW_WALL = "allow_wall"
        private const val KEY_AUTO_DUCK_TOP = "auto_duck_top"
        private const val KEY_AVOID_BOTTOM_BAR = "avoid_bottom_bar"
        private const val KEY_BOTTOM_SAFE_Y = "bottom_safe_y"
        private const val KEY_HOME_ENABLED = "home_enabled"
        private const val KEY_HOME_STYLE = "home_style"
        private const val KEY_HOME_X = "home_x"
        private const val KEY_HOME_Y = "home_y"
        private const val KEY_PARKED = "parked_in_home"
        private const val KEY_TAP_THROUGH = "tap_through"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val KEY_SOUND_VOL = "sound_vol"
        private const val KEY_START_BOOT = "start_on_boot"
        private const val KEY_LAND_LEDGES = "landscape_ledges"
        private const val KEY_PORT_LEDGES = "portrait_ledges"
    }
}
