package com.haps.app.domain

import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.ExamEntity
import com.haps.app.data.ExamScoreEntity
import com.haps.app.data.TimeEntryEntity

/** One subject's numbers in a window. [tests] = test count of completed "test" blocks. */
data class SubjectRow(val subjectId: String, val actualMinutes: Int, val plannedMinutes: Int, val tests: Int) {
    /** Done / planned, 0..∞; null when nothing was planned. */
    val ratio: Float? get() = if (plannedMinutes <= 0) null else actualMinutes.toFloat() / plannedMinutes
}

data class ExamRecord(val exam: ExamEntity, val scores: List<ExamScoreEntity>)

/** A point of one subject's percent trend (oldest first). */
data class ScorePoint(val dateEpochDay: Long, val percent: Int)

/** Pure per-subject aggregations for the Stats screen (stage 4). */
object SubjectStats {

    /**
     * Minutes per subject in [from]..[to] (epoch days). Same counting rule as [StatsEngine.spans]: timer entries linked
     * to a study block count for that block's subject; a completed block with no linked entry counts as planned time.
     */
    fun rows(
        acts: List<ActivityEntity>, entries: List<TimeEntryEntity>, from: Long, to: Long,
        includeUntrackedCompletion: Boolean = true,
    ): List<SubjectRow> {
        val inRange = acts.filter { it.dateEpochDay in from..to }
        val byId = acts.associateBy { it.id }
        val linked = entries.mapNotNull { it.activityId }.toSet()
        val actual = HashMap<String, Long>()
        entries.filter { it.dateEpochDay in from..to }.forEach { e ->
            val s = e.activityId?.let { byId[it] }?.subject ?: e.subject ?: return@forEach
            actual[s] = (actual[s] ?: 0L) + e.durationMillis
        }
        inRange.filter { includeUntrackedCompletion && it.subject != null && it.status == ActivityStatus.COMPLETED && it.id !in linked }.forEach {
            actual[it.subject!!] = (actual[it.subject] ?: 0L) + (it.endMinute - it.startMinute) * 60_000L
        }
        val planned = inRange.filter { it.subject != null }.groupBy { it.subject!! }
            .mapValues { (_, l) -> l.sumOf { it.endMinute - it.startMinute } }
        val tests = inRange.filter { it.subject != null && it.taskType == "test" && it.status == ActivityStatus.COMPLETED }
            .groupBy { it.subject!! }.mapValues { (_, l) -> l.sumOf { it.quantity ?: 0 } }
        return (actual.keys + planned.keys + tests.keys).map {
            SubjectRow(it, ((actual[it] ?: 0L) / 60_000L).toInt(), planned[it] ?: 0, tests[it] ?: 0)
        }.sortedByDescending { it.actualMinutes }
    }

    /**
     * Subjects the user is neglecting: those of [subjectIds] whose share of studied time is below half of an equal share.
     * Never-touched subjects come first. Empty when nothing was studied at all (no signal yet).
     */
    fun neglected(rows: List<SubjectRow>, subjectIds: List<String>): List<String> {
        if (subjectIds.isEmpty()) return emptyList()
        val mins = rows.associate { it.subjectId to it.actualMinutes }
        val total = subjectIds.sumOf { mins[it] ?: 0 }
        if (total <= 0) return emptyList()
        val floor = total / subjectIds.size / 2
        return subjectIds.filter { (mins[it] ?: 0) < floor.coerceAtLeast(1) }.sortedBy { mins[it] ?: 0 }
    }

    /** Percent trend of one subject across exams, oldest first. */
    fun trend(exams: List<ExamRecord>, subjectId: String): List<ScorePoint> =
        exams.flatMap { r -> r.scores.filter { it.subjectId == subjectId }.map { ScorePoint(r.exam.dateEpochDay, it.percent) } }
            .sortedBy { it.dateEpochDay }

    /** Last percent minus the one before; null with fewer than two points. */
    fun change(points: List<ScorePoint>): Int? =
        if (points.size < 2) null else points.last().percent - points[points.size - 2].percent

    /** Konkoor percents run from -33 (all wrong with negative marking) to 100. */
    fun parsePercent(text: String): Int? {
        val ascii = text.trim().map {
            when (it) {
                in '۰'..'۹' -> '0' + (it - '۰')
                in '٠'..'٩' -> '0' + (it - '٠')
                '−', '–' -> '-'
                else -> it
            }
        }.joinToString("").removeSuffix("%").removeSuffix("٪")
        return ascii.toIntOrNull()?.takeIf { it in -33..100 }
    }
}
