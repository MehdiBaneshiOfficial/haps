package com.haps.app.guard

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import com.haps.app.domain.PhoneBudget
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal object PhoneControl {
    enum class Mode(val label: String) { AUTO("خودکار"), MANUAL("دستی") }

    data class App(val pkg: String, val name: String, val defaultLimited: Boolean)
    data class Day(val date: LocalDate, val leisure: Int, val education: Int)
    data class Snapshot(val days: List<Day>, val budget: Int, val learning: Boolean) {
        val used get() = days.lastOrNull()?.leisure ?: 0
    }

    const val EDUCATION_VISITS = 3
    const val EDUCATION_MINUTES = 45
    private const val REMOVE_DELAY = 30 * 60_000L
    private const val MINUTE = 60_000L
    private val defaults = setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
        "org.telegram.plus", "ir.ilmili.telegraph", "com.instagram.android", "com.google.android.youtube")
    private fun prefs(c: Context) = c.getSharedPreferences("phone_control", Context.MODE_PRIVATE)

    fun catalog(c: Context): List<App> {
        val pm = c.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val essential = pm.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet() +
            setOf(c.packageName, "com.android.settings",
                c.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage)
        return pm.queryIntentActivities(launcher, 0).mapNotNull { item ->
            val info = item.activityInfo.applicationInfo
            if (info.packageName in essential) return@mapNotNull null
            @Suppress("DEPRECATION")
            val game = info.category == ApplicationInfo.CATEGORY_GAME || (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0
            App(info.packageName, item.loadLabel(pm).toString(), game || info.packageName in defaults)
        }.distinctBy { it.pkg }.sortedBy { it.name.lowercase() }
    }

    fun mode(c: Context) = if (prefs(c).getBoolean("manual", false)) Mode.MANUAL else Mode.AUTO
    fun manualBudget(c: Context) = prefs(c).getInt("manual_budget", 120)
    fun manualVisit(c: Context) = prefs(c).getInt("manual_visit", 15)
    fun setMode(c: Context, mode: Mode, budget: Int) {
        val p = prefs(c)
        val edit = p.edit().putBoolean("manual", mode == Mode.MANUAL)
        if (mode == Mode.MANUAL && !p.contains("manual_budget")) edit.putInt("manual_budget", budget)
        edit.apply()
    }
    fun setManualBudget(c: Context, minutes: Int) = prefs(c).edit().putInt("manual_budget", minutes.coerceIn(15, 720)).apply()
    fun setManualVisit(c: Context, minutes: Int) = prefs(c).edit().putInt("manual_visit", minutes.coerceIn(5, 30)).apply()

    fun pendingRemoval(c: Context, pkg: String) =
        prefs(c).getLong("remove:$pkg", 0).takeIf { it > System.currentTimeMillis() }

    fun limited(c: Context, app: App): Boolean {
        val p = prefs(c)
        val removal = p.getLong("remove:" + app.pkg, 0)
        if (removal != 0L && removal <= System.currentTimeMillis()) return false
        return p.getBoolean("limit:" + app.pkg, app.defaultLimited)
    }

    fun changeLimit(c: Context, app: App, limit: Boolean) {
        val p = prefs(c)
        val key = "remove:" + app.pkg
        val edit = p.edit()
        if (limit) {
            edit.putBoolean("limit:" + app.pkg, true).remove(key)
        } else if (pendingRemoval(c, app.pkg) == null) {
            if (GuardStatus.on(c)) edit.putLong(key, System.currentTimeMillis() + REMOVE_DELAY)
            else edit.putBoolean("limit:" + app.pkg, false).remove(key)
        }
        edit.apply()
    }

    fun educationAllowed(c: Context, pkg: String) = prefs(c).getBoolean("education:$pkg", false)
    fun setEducation(c: Context, pkg: String, allowed: Boolean) =
        prefs(c).edit().putBoolean("education:$pkg", allowed).apply()

    fun educationLeft(c: Context): Int =
        (EDUCATION_VISITS - prefs(c).getInt("visits:" + LocalDate.now().toEpochDay(), 0)).coerceAtLeast(0)

    fun educationRemaining(c: Context, pkg: String): Long {
        if (!educationAllowed(c, pkg)) return 0
        val p = prefs(c)
        return minOf(
            p.getLong("education_wall:$pkg", 0) - System.currentTimeMillis(),
            p.getLong("education_elapsed:$pkg", 0) - SystemClock.elapsedRealtime(),
        ).coerceIn(0, EDUCATION_MINUTES * MINUTE)
    }

    fun reserveEducation(c: Context, pkg: String): Long {
        val existing = educationRemaining(c, pkg)
        if (existing > 0) return existing
        if (!educationAllowed(c, pkg) || educationLeft(c) == 0) return 0
        val key = "visits:" + LocalDate.now().toEpochDay()
        val p = prefs(c)
        val duration = EDUCATION_MINUTES * MINUTE
        p.edit().putInt(key, p.getInt(key, 0) + 1)
            .putLong("education_wall:$pkg", System.currentTimeMillis() + duration)
            .putLong("education_elapsed:$pkg", SystemClock.elapsedRealtime() + duration)
            .apply()
        return duration
    }

    @Synchronized
    fun recordEducation(c: Context, pkg: String, startedAt: Long, millis: Long) {
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(startedAt).atZone(zone).toLocalDate()
        val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val firstDay = millis.coerceIn(0, (midnight - startedAt).coerceAtLeast(0))
        val p = prefs(c)
        val edit = p.edit()
        val firstKey = "edu:" + day.toEpochDay() + ":" + pkg
        edit.putLong(firstKey, p.getLong(firstKey, 0) + firstDay)
        if (millis > firstDay) {
            val nextKey = "edu:" + day.plusDays(1).toEpochDay() + ":" + pkg
            edit.putLong(nextKey, p.getLong(nextKey, 0) + millis - firstDay)
        }
        edit.apply()
    }

    private data class Cache(val day: LocalDate, val packages: Set<String>, val measured: Long, val usage: Map<Long, Long>)
    private var cache: Cache? = null

    @Synchronized
    fun snapshot(c: Context, packages: Set<String>): Snapshot {
        val today = LocalDate.now()
        val elapsed = SystemClock.elapsedRealtime()
        val usage = if (GuardStatus.usage(c) && packages.isNotEmpty()) {
            val cached = cache?.takeIf { it.day == today && it.packages == packages && elapsed - it.measured < 10_000 }
            cached?.usage ?: measure(c, packages, today).also { cache = Cache(today, packages, elapsed, it) }
        } else emptyMap()
        val p = prefs(c)
        val days = (6L downTo 0L).map { ago ->
            val date = today.minusDays(ago)
            val epoch = date.toEpochDay()
            val education = packages.sumOf { p.getLong("edu:$epoch:$it", 0).coerceAtLeast(0) }
            val leisure = (usage[epoch].orZero() - education).coerceAtLeast(0) / MINUTE
            Day(date, leisure.toInt(), (education / MINUTE).toInt())
        }
        if (mode(c) == Mode.MANUAL) return Snapshot(days, manualBudget(c), false)
        val identity = packages.sorted().joinToString(",")
        val previous = if (p.getString("budget_apps", null) == identity) {
            PhoneBudget.Plan(p.getLong("budget_day", 0), p.getInt("baseline", 0), p.getInt("budget", 720))
        } else null
        val history = days.filter { usage.containsKey(it.date.toEpochDay()) }
            .associate { it.date.toEpochDay() to it.leisure }
        val plan = PhoneBudget.next(today.toEpochDay(), history, previous)
        if (packages.isNotEmpty() && plan != previous) {
            p.edit().putString("budget_apps", identity).putLong("budget_day", plan.day)
                .putInt("baseline", plan.baseline).putInt("budget", plan.budget).apply()
        }
        return Snapshot(days, plan.budget, plan.baseline == 0)
    }

    private fun Long?.orZero() = this ?: 0L

    private fun measure(c: Context, packages: Set<String>, today: LocalDate): Map<Long, Long> {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val from = today.minusDays(6).atStartOfDay(zone).toInstant().toEpochMilli()
        val manager = c.getSystemService(UsageStatsManager::class.java)
        val events = manager.queryEvents(from, now) ?: return emptyMap()
        val totals = mutableMapOf<Long, Long>()
        val event = UsageEvents.Event()
        var foreground: String? = null
        var activity: String? = null
        var interactive = true
        var unlocked = true
        var start = from

        fun countUntil(end: Long) {
            var cursor = start
            while (cursor < end) {
                val date = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
                val epoch = date.toEpochDay()
                val midnight = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val stop = minOf(end, midnight)
                val used = if (interactive && unlocked && foreground in packages) stop - cursor else 0
                totals[epoch] = totals[epoch].orZero() + used
                cursor = stop
            }
        }

        var firstObserved: Long? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = event.eventType
            if (type != UsageEvents.Event.ACTIVITY_RESUMED && type != UsageEvents.Event.ACTIVITY_PAUSED &&
                type != UsageEvents.Event.SCREEN_INTERACTIVE && type != UsageEvents.Event.SCREEN_NON_INTERACTIVE &&
                type != UsageEvents.Event.KEYGUARD_SHOWN && type != UsageEvents.Event.KEYGUARD_HIDDEN &&
                type != UsageEvents.Event.DEVICE_SHUTDOWN && type != UsageEvents.Event.DEVICE_STARTUP) continue
            if (firstObserved != null) countUntil(event.timeStamp) else firstObserved = event.timeStamp
            start = event.timeStamp
            when (type) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    foreground = event.packageName
                    activity = event.className
                    interactive = true
                    unlocked = true
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> if (foreground == event.packageName && activity == event.className) {
                    foreground = null
                    activity = null
                }
                UsageEvents.Event.SCREEN_INTERACTIVE -> interactive = true
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> interactive = false
                UsageEvents.Event.KEYGUARD_SHOWN -> unlocked = false
                UsageEvents.Event.KEYGUARD_HIDDEN -> unlocked = true
                else -> { foreground = null; activity = null }
            }
        }
        if (firstObserved != null) countUntil(now)

        // Android retains detailed events for only a few days. Use local daily aggregates where
        // there are no complete event records, and keep today's result based on actual events.
        val todayId = today.toEpochDay()
        val firstDetailed = firstObserved?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate().toEpochDay() }
        val summaries = manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, from, now).orEmpty()
        val older = summaries.groupBy { Instant.ofEpochMilli(it.firstTimeStamp).atZone(zone).toLocalDate().toEpochDay() }
        for ((day, rows) in older) {
            if (day in (todayId - 6) until todayId && (firstDetailed == null || day <= firstDetailed)) {
                totals[day] = rows.filter { it.packageName in packages }.sumOf { it.totalTimeInForeground }
                    .coerceIn(0L, 24 * 60 * MINUTE)
            }
        }
        return totals
    }
}