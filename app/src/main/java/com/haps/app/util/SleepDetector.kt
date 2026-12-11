package com.haps.app.util

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings

/** Reads when the phone was used, for [com.haps.app.domain.SleepGuess]. Needs "Usage access" (user grants it in Settings). */
object SleepDetector {
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        else @Suppress("DEPRECATION") ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun settingsIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Timestamps of screen on/off, unlock/lock and app switches in [fromMs]..[toMs]. Empty without access. */
    fun usageMoments(context: Context, fromMs: Long, toMs: Long): List<Long> {
        if (!hasAccess(context)) return emptyList()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val wanted = setOf(
            1, 2,        // MOVE_TO_FOREGROUND / MOVE_TO_BACKGROUND (ACTIVITY_RESUMED / PAUSED)
            15, 16,      // SCREEN_INTERACTIVE / SCREEN_NON_INTERACTIVE (API 28+)
            17, 18,      // KEYGUARD_SHOWN / KEYGUARD_HIDDEN (API 28+)
        )
        val out = ArrayList<Long>()
        runCatching {
            val events = usm.queryEvents(fromMs, toMs)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType in wanted) out += e.timeStamp
            }
        }
        return out
    }
}
