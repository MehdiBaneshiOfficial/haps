package com.haps.app.domain

import java.time.Instant
import java.time.ZoneId

/** A guessed night: [sleepMs] = last phone use + 15 min, [wakeMs] = first use after the long gap. */
data class SleepWindow(val sleepMs: Long, val wakeMs: Long) {
    val minutes: Int get() = ((wakeMs - sleepMs) / 60_000).toInt()
}

/**
 * Guesses last night's sleep from moments the phone was used (screen on/off, unlock, app switches).
 * Pure: the Android side only supplies timestamps.
 *
 * 1. Events closer than [BURST_GAP] form one "use".
 * 2. A tiny use (≤ [GLANCE]) with long silence on both sides is a night-time glance at the clock, and is ignored.
 * 3. The longest silence of 3–16 h whose middle falls between 22:00 and 10:00, that ended in the last 20 h, is the night.
 */
object SleepGuess {
    private const val MIN = 60_000L
    const val FALL_ASLEEP_MIN = 15
    private const val BURST_GAP = 10 * MIN
    private const val GLANCE = 3 * MIN
    private const val GLANCE_QUIET = 45 * MIN

    fun guess(events: List<Long>, nowMs: Long, zone: ZoneId): SleepWindow? {
        val ev = events.filter { it <= nowMs }.sorted()
        if (ev.size < 2) return null
        // 1. uses
        val uses = ArrayList<LongArray>()
        ev.forEach { t ->
            val last = uses.lastOrNull()
            if (last != null && t - last[1] <= BURST_GAP) last[1] = t else uses += longArrayOf(t, t)
        }
        // 2. drop night glances
        val kept = uses.filterIndexed { i, u ->
            if (i == 0 || i == uses.lastIndex) return@filterIndexed true
            val glance = u[1] - u[0] <= GLANCE
            val quiet = u[0] - uses[i - 1][1] >= GLANCE_QUIET && uses[i + 1][0] - u[1] >= GLANCE_QUIET
            !(glance && quiet)
        }
        // 3. pick the night
        return kept.zipWithNext().map { (a, b) -> a[1] to b[0] }
            .filter { (s, e) ->
                val len = e - s
                val midHour = Instant.ofEpochMilli(s + len / 2).atZone(zone).hour
                len in (3 * 60 * MIN)..(16 * 60 * MIN) && nowMs - e <= 20 * 60 * MIN && (midHour >= 22 || midHour < 10)
            }
            .maxByOrNull { it.second - it.first }
            ?.let { (s, e) -> SleepWindow(s + FALL_ASLEEP_MIN * MIN, e) }
            ?.takeIf { it.sleepMs < it.wakeMs }
    }

    /** Splits a night into (epochDay, startMinute, endMinute) pieces at midnight. */
    fun pieces(w: SleepWindow, zone: ZoneId): List<Triple<Long, Int, Int>> {
        val a = Instant.ofEpochMilli(w.sleepMs).atZone(zone)
        val b = Instant.ofEpochMilli(w.wakeMs).atZone(zone)
        val am = a.hour * 60 + a.minute
        val bm = b.hour * 60 + b.minute
        val ad = a.toLocalDate().toEpochDay(); val bd = b.toLocalDate().toEpochDay()
        return if (ad == bd) listOf(Triple(ad, am, bm)).filter { it.third > it.second }
        else listOf(Triple(ad, am, 1440), Triple(bd, 0, bm)).filter { it.third > it.second }
    }
}
