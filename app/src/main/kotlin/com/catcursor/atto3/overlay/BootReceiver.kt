package com.catcursor.atto3.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.catcursor.atto3.data.CatPreferences

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val prefs = CatPreferences(context)
            val s = prefs.load()
            if (s.startOnBoot && Settings.canDrawOverlays(context)) {
                prefs.save(s.copy(overlayRunning = true))
                CatOverlayService.startOrUpdate(context)
            }
        }
    }
}
