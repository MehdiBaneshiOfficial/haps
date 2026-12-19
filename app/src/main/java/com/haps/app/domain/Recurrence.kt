package com.haps.app.domain

import com.haps.app.data.ActivityEntity
import com.haps.app.data.RecurrenceRuleEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/** Weekday sets stored as a bitmask: bit (DayOfWeek.value - 1), so Monday = bit 0 ... Sunday = bit 6. */
object Weekdays {
    const val ALL = 0b1111111

    fun bit(day: DayOfWeek) = 1 shl (day.value - 1)
    fun mask(days: Collection<DayOfWeek>) = days.fold(0) { acc, d -> acc or bit(d) }
    fun contains(mask: Int, day: DayOfWeek) = mask and bit(day) != 0
    fun toggle(mask: Int, day: DayOfWeek) = mask xor bit(day)
    fun days(mask: Int): List<DayOfWeek> = DayOfWeek.entries.filter { contains(mask, it) }

    /** Persian week order: Saturday first. */
    val persianOrder: List<DayOfWeek> = listOf(
        DayOfWeek.SATURDAY, DayOfWeek.SUNDAY, DayOfWeek.MONDAY, DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )
}

object RecurrenceEngine {
    fun skips(rule: RecurrenceRuleEntity): Set<Long> =
        rule.skipDays.split(',').mapNotNull { it.trim().toLongOrNull() }.toSet()

    fun withSkip(rule: RecurrenceRuleEntity, epochDay: Long): RecurrenceRuleEntity {
        val all = (skips(rule) + epochDay).sorted()
        return rule.copy(skipDays = all.joinToString(","))
    }

    fun occursOn(rule: RecurrenceRuleEntity, epochDay: Long): Boolean {
        if (epochDay < rule.fromEpochDay) return false
        if (rule.untilEpochDay != null && epochDay > rule.untilEpochDay) return false
        if (!Weekdays.contains(rule.weekdayMask, LocalDate.ofEpochDay(epochDay).dayOfWeek)) return false
        return epochDay !in skips(rule)
    }

    /** Epoch days in [fromDay]..[toDay] (inclusive) on which [rule] occurs. */
    fun occurrences(rule: RecurrenceRuleEntity, fromDay: Long, toDay: Long): List<Long> {
        val skip = skips(rule)
        val start = maxOf(fromDay, rule.fromEpochDay)
        val end = if (rule.untilEpochDay != null) minOf(toDay, rule.untilEpochDay) else toDay
        if (start > end) return emptyList()
        return (start..end).filter { d ->
            d !in skip && Weekdays.contains(rule.weekdayMask, LocalDate.ofEpochDay(d).dayOfWeek)
        }
    }

    fun toActivity(rule: RecurrenceRuleEntity, epochDay: Long) = ActivityEntity(
        title = rule.title, description = rule.description, dateEpochDay = epochDay,
        startMinute = rule.startMinute, endMinute = rule.endMinute, category = rule.category,
        ruleId = rule.id, subject = rule.subject, taskType = rule.taskType, quantity = rule.quantity, curriculum = rule.curriculum,
    )

    /** Applies a rule's current fields to an already materialized (non-overridden) occurrence. */
    fun applyRule(a: ActivityEntity, rule: RecurrenceRuleEntity) = a.copy(
        title = rule.title, description = rule.description,
        startMinute = rule.startMinute, endMinute = rule.endMinute, category = rule.category,
        subject = rule.subject, taskType = rule.taskType, quantity = rule.quantity, curriculum = rule.curriculum,
    )
}

/** One day's part of a time span. */
data class DaySlice(val epochDay: Long, val startMinute: Int, val endMinute: Int)

data class RecordedSlice(val epochDay: Long, val startMinute: Int, val endMinute: Int, val millis: Long)

object SessionSplitter {
    /** Use elapsed instants and local dates, including midnight and daylight-saving transitions. */
    fun recorded(start: java.time.Instant, end: java.time.Instant, zone: java.time.ZoneId): List<RecordedSlice> {
        val slices = mutableListOf<RecordedSlice>()
        var cursor = start
        while (cursor.isBefore(end)) {
            val local = cursor.atZone(zone)
            val date = local.toLocalDate()
            val midnight = date.plusDays(1).atStartOfDay(zone).toInstant()
            val stop = minOf(end, midnight)
            val from = local.hour * 60 + local.minute
            val stopLocal = stop.atZone(zone)
            val stopMinute = stopLocal.hour * 60 + stopLocal.minute +
                if (stopLocal.second == 0 && stopLocal.nano == 0) 0 else 1
            val to = if (stop == midnight) MINUTES_PER_DAY else stopMinute.coerceIn(from + 1, MINUTES_PER_DAY)
            slices += RecordedSlice(date.toEpochDay(), from, to, java.time.Duration.between(cursor, stop).toMillis())
            cursor = stop
        }
        return slices
    }

    /** Splits [start]..[end] at midnight into per-day minute ranges; slices shorter than one minute are dropped. */
    fun split(start: LocalDateTime, end: LocalDateTime): List<DaySlice> {
        if (!end.isAfter(start)) return emptyList()
        val first = start.toLocalDate()
        val last = end.toLocalDate()
        val out = mutableListOf<DaySlice>()
        var d = first
        while (!d.isAfter(last)) {
            val s = if (d == first) start.hour * 60 + start.minute else 0
            val e = if (d == last) end.hour * 60 + end.minute else MINUTES_PER_DAY
            if (e > s) out += DaySlice(d.toEpochDay(), s, e)
            d = d.plusDays(1)
        }
        return out
    }
}
