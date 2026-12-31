package com.catcursor.atto3.overlay

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process

class ForegroundAppMonitor(private val context: Context) {

    private val appContext = context.applicationContext
    private val usageStatsManager =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val selfPkg = appContext.packageName

    private val knownHomePackages: Set<String> by lazy {
        discoverHomePackages()
    }

    private var lastDetectedPkg: String? = null

    fun hasUsageAccessPermission(): Boolean {
        val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        @Suppress("DEPRECATION")
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            appContext.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Returns true when foreground appears to be the car/device Home Launcher (safe to use card ledges),
     * false when inside another full-screen app (Google Maps, YouTube, Camera, Settings, etc.).
     */
    fun isOnHomeLauncher(): Boolean? {
        val usm = usageStatsManager
        if (!hasUsageAccessPermission() || usm == null) {
            return null
        }
        val now = System.currentTimeMillis()
        val events = runCatching {
            usm.queryEvents(now - 60_000L, now)
        }.getOrNull() ?: return lastDetectedPkg?.let { it in knownHomePackages }

        val evt = UsageEvents.Event()
        var latestPkg: String? = null
        var latestTime = 0L

        while (events.hasNextEvent()) {
            events.getNextEvent(evt)
            @Suppress("DEPRECATION")
            val isResume = evt.eventType == UsageEvents.Event.ACTIVITY_RESUMED ||
                evt.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
            if (isResume && evt.timeStamp >= latestTime) {
                val pkg = evt.packageName
                if (!pkg.isNullOrBlank() && pkg != "com.android.systemui" && pkg != selfPkg) {
                    latestTime = evt.timeStamp
                    latestPkg = pkg
                }
            }
        }
        if (latestPkg != null) {
            lastDetectedPkg = latestPkg
        }
        val active = lastDetectedPkg ?: return null
        return active in knownHomePackages
    }

    private fun discoverHomePackages(): Set<String> {
        val found = mutableSetOf(
            "com.byd.launcher",
            "com.byd.home",
            "com.android.launcher",
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher"
        )
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        @Suppress("DEPRECATION")
        val list = appContext.packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        for (ri in list) {
            ri.activityInfo?.packageName?.let { found.add(it) }
        }
        return found
    }
}
