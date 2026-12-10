package com.haps.app.domain

import com.haps.app.data.ActivityCategory
import com.haps.app.data.ActivityEntity
import com.haps.app.data.ActivityStatus
import com.haps.app.data.TimeEntryEntity
import kotlin.math.max
import kotlin.math.roundToInt

/** What the user is about to plan. */
data class TaskSpec(
    val category: ActivityCategory = ActivityCategory.OTHER,
    val subject: String? = null,
    val taskType: String? = null,
    val quantity: Int? = null,
    /** Minutes the plan gives the task without personal data (the typed length or a rule's length). */
    val plannedMinutes: Int = 0,
    /** Larger = more important. */
    val priority: Int = 0,
    val deadlineEpochDay: Long? = null,
)

enum class EstimateBias { INSUFFICIENT, ACCURATE, UNDER_PLANNED, OVER_PLANNED }

/** How the user's speed changed lately. */
enum class Trend { UNKNOWN, FASTER, STABLE, SLOWER }

data class Recommendation(
    val minutes: Int,
    /** Estimate before personal data (quantity prior or the planned length). */
    val baselineMinutes: Int,
    /** Personal multiplier: > 1 means the user consistently needs more than planned. */
    val factor: Double,
    val samples: Int,
    val bias: EstimateBias,
    val trend: Trend,
    /** Completed ÷ decided blocks for this kind of task; null with too little data. */
    val completionRate: Float?,
) {
    /** True once enough personal observations back the estimate. */
    val personal: Boolean get() = samples >= RecommendationEngine.MIN_PERSONAL
}

/** Everything the engine may learn from. Rows are read-only here; nothing is ever written back. */
data class History(val activities: List<ActivityEntity>, val entries: List<TimeEntryEntity>, val todayEpochDay: Long) {
    /** Finished (or nearly finished) blocks with their real timer minutes. */
    val observations: List<Observation> by lazy { RecommendationEngine.observe(activities, entries, todayEpochDay) }
}

/** One usable "planned vs. actual" measurement of a past block. */
data class Observation(
    val category: ActivityCategory,
    val subject: String?,
    val taskType: String?,
    val quantity: Int?,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val dateEpochDay: Long,
) {
    /** Minutes a new user would have been given for this block. */
    val baselineMinutes: Double
        get() = if (subject != null && taskType != null && quantity != null && quantity > 0) {
            max(SpeedEstimator.prior(subject, taskType) * quantity, 5.0)
        } else plannedMinutes.toDouble()

    val ratio: Double get() = (actualMinutes / baselineMinutes).coerceIn(0.25, 4.0)
}

data class PlanTask(val spec: TaskSpec, val fixed: Boolean = false, val id: Long = 0)

data class PlannedTask(val task: PlanTask, val minutes: Int)

data class DayPlan(
    val scheduled: List<PlannedTask>,
    val deferred: List<PlanTask>,
    /** Share of [availableMinutes] the user realistically gets through. */
    val budgetMinutes: Int,
    val usedMinutes: Int,
    val availableMinutes: Int,
) {
    /** Deferred tasks whose deadline is [todayEpochDay] or earlier. */
    fun missedDeadlines(todayEpochDay: Long) =
        deferred.filter { it.spec.deadlineEpochDay?.let { d -> d <= todayEpochDay } == true }
}

/**
 * Personalized duration estimates from the user's own history. Pure and deterministic like the rest of domain/.
 *
 * Every estimate is `baseline × factor`. The baseline is what a new user gets (a quantity prior for structured
 * study blocks, otherwise the planned length); the factor is the user's measured "actual ÷ baseline", averaged over
 * nested groups (exact task, same subject/type, same category, everything) so a new task type still benefits from
 * what is known about the user. The most specific group with data counts fully and wider groups add less. Each group pulls toward 1.0 (no bias) with a prior weight, is faded by age and
 * discounted when the user is inconsistent, so a few odd sessions never swing the estimate.
 */
object RecommendationEngine {
    /** Observations needed before the estimate counts as personal. */
    const val MIN_PERSONAL = 3
    /** Weight of the "no bias" prior, in observation units. */
    private const val PRIOR_WEIGHT = 3.0
    /** Observations per group that still count. */
    private const val GROUP_CAP = 10.0
    /** Share of the catch-all group (all timed blocks) when it is the only one with data. */
    private const val GLOBAL_WEIGHT = 0.35
    /** Shares of the specific groups, most specific first. */
    private val LEVEL_WEIGHTS = doubleArrayOf(1.0, 0.5, 0.3)
    /** A sample weighs half as much after this many days. */
    private const val HALF_LIFE_DAYS = 21.0
    private const val RECENT_WINDOW_DAYS = 14L
    private const val MIN_PLANNED = 5

    private val FALLBACK_MINUTES = mapOf(
        ActivityCategory.SLEEP to 480, ActivityCategory.EXERCISE to 60, ActivityCategory.STUDY to 60,
        ActivityCategory.REST to 30,
    )

    private data class Group(val mean: Double, val n: Int, val trust: Double)

    /** Past blocks with real timer minutes, dropping the ones that would teach the wrong thing. */
    fun observe(activities: List<ActivityEntity>, entries: List<TimeEntryEntity>, todayEpochDay: Long): List<Observation> {
        val actual = entries.asSequence()
            .filter { it.activityId != null && it.endMinute > it.startMinute }
            .groupBy { it.activityId!! }
        return activities.asSequence()
            .filter { it.id != 0L && it.dateEpochDay < todayEpochDay && it.status != ActivityStatus.SKIPPED }
            .mapNotNull { a ->
                val planned = a.endMinute - a.startMinute
                val minutes = actual[a.id]?.sumOf { it.endMinute - it.startMinute } ?: return@mapNotNull null
                if (planned < MIN_PLANNED || minutes <= 0) return@mapNotNull null
                // Abandoned or barely started pending blocks say nothing about the task's length.
                val finished = a.status == ActivityStatus.COMPLETED || minutes >= planned * 0.9
                if (!finished) return@mapNotNull null
                // "Done" after a timer session that covered only a fragment: the timer was off for most of the work.
                if (a.status == ActivityStatus.COMPLETED && minutes < planned * 0.25) return@mapNotNull null
                Observation(a.category, a.subject, a.taskType, a.quantity, planned, minutes, a.dateEpochDay)
            }
            .sortedBy { it.dateEpochDay }
            .toList()
    }

    fun recommend(spec: TaskSpec, history: History): Recommendation {
        val obs = history.observations
        val exact = obs.filter { spec.subject != null && spec.taskType != null && it.subject == spec.subject && it.taskType == spec.taskType }
        val sameKind = when {
            spec.subject != null -> obs.filter { it.subject == spec.subject }
            spec.taskType != null -> obs.filter { it.taskType == spec.taskType }
            else -> emptyList()
        }
        val sameCategory = obs.filter { it.category == spec.category }

        // [level] is 0 exact task, 1 same subject/type, 2 same category, 3 everything timed.
        val groups = listOf(group(exact), group(sameKind), group(sameCategory), group(obs))
            .mapIndexedNotNull { level, g -> g?.let { level to it } }

        // The most specific group that has data counts fully and each wider one adds a share; "everything the
        // user timed" is only a weak hint, and a group needs a few samples before it counts at all.
        var weightSum = 0.0; var valueSum = 0.0; var rank = 0
        for ((level, g) in groups) {
            val share = if (level == 3) GLOBAL_WEIGHT else LEVEL_WEIGHTS.getOrElse(rank) { 0.3 }
            if (level != 3) rank++
            val w = minOf(g.n.toDouble(), GROUP_CAP) * minOf(g.n, MIN_PERSONAL) / MIN_PERSONAL * share * g.trust
            weightSum += w; valueSum += w * g.mean
        }
        val factor = (valueSum + PRIOR_WEIGHT) / (weightSum + PRIOR_WEIGHT)

        val baseline = baselineMinutes(spec)
        val samples = groups.firstOrNull()?.second?.n ?: 0
        return Recommendation(
            minutes = (baseline * factor).roundToInt().coerceIn(MIN_PLANNED, 1440),
            baselineMinutes = baseline,
            factor = factor,
            samples = samples,
            bias = when {
                samples < MIN_PERSONAL -> EstimateBias.INSUFFICIENT
                factor >= 1.15 -> EstimateBias.UNDER_PLANNED
                factor <= 0.85 -> EstimateBias.OVER_PLANNED
                else -> EstimateBias.ACCURATE
            },
            trend = trend(if (sameCategory.size >= MIN_PERSONAL) sameCategory else obs),
            completionRate = completionRate(spec, history),
        )
    }

    /** What a new user gets: quantity prior, else the planned length, else a plain default. */
    fun baselineMinutes(spec: TaskSpec): Int = when {
        spec.subject != null && spec.taskType != null && (spec.quantity ?: 0) > 0 ->
            (SpeedEstimator.prior(spec.subject, spec.taskType) * spec.quantity!!).roundToInt().coerceAtLeast(MIN_PLANNED)
        spec.plannedMinutes > 0 -> spec.plannedMinutes
        else -> FALLBACK_MINUTES[spec.category] ?: 60
    }

    /** Mean ratio with outliers clipped, the number of samples, and how consistent the user is. */
    private fun group(list: List<Observation>): Group? {
        if (list.isEmpty()) return null
        val ratios = list.map { it.ratio }
        val median = ratios.sorted()[ratios.size / 2]
        val spread = medianDeviation(ratios, median)
        // A forgotten timer or an abandoned session moves the mean far less than the median. In a consistent
        // history such a lone extreme value is cut back harder, because it is clearly not the user's real speed.
        val reach = if (ratios.size >= MIN_PERSONAL + 1 && spread <= 0.15) 2.0 else 3.0
        val clipped = ratios.map { it.coerceIn(median / reach, median * reach) }
        val latest = list.last().dateEpochDay
        var wSum = 0.0; var sum = 0.0
        for (o in list.zip(clipped)) {
            val w = Math.pow(0.5, (latest - o.first.dateEpochDay) / HALF_LIFE_DAYS)
            wSum += w; sum += w * o.second
        }
        return Group(sum / wSum, list.size, 1.0 / (1.0 + 2.0 * spread))
    }

    /** Typical distance from the median, relative to it: 0 = perfectly consistent, 0.5 = usually half or double. */
    private fun medianDeviation(ratios: List<Double>, median: Double): Double =
        ratios.map { kotlin.math.abs(it - median) }.sorted()[ratios.size / 2] / median

    /** Compares the last two weeks of samples with everything before them. */
    private fun trend(pool: List<Observation>): Trend {
        val latest = pool.lastOrNull()?.dateEpochDay ?: return Trend.UNKNOWN
        val recent = pool.filter { it.dateEpochDay > latest - RECENT_WINDOW_DAYS }
        val older = pool.filter { it.dateEpochDay <= latest - RECENT_WINDOW_DAYS }
        if (recent.size < 2 || older.size < 2) return Trend.UNKNOWN
        fun mean(l: List<Observation>): Double {
            val r = l.map { it.ratio }.sorted()
            val m = r[r.size / 2]
            return r.map { it.coerceIn(m / 3, m * 3) }.average()
        }
        val change = mean(recent) / mean(older)
        return when {
            change < 0.85 -> Trend.FASTER
            change > 1.15 -> Trend.SLOWER
            else -> Trend.STABLE
        }
    }

    /** Completed ÷ decided blocks, from the most specific group that has at least a few. */
    private fun completionRate(spec: TaskSpec, history: History): Float? {
        val past = history.activities.filter { it.dateEpochDay < history.todayEpochDay && it.id != 0L }
        val exact = if (spec.subject != null && spec.taskType != null) {
            past.filter { it.subject == spec.subject && it.taskType == spec.taskType }
        } else emptyList()
        val decided = listOf(exact, past.filter { it.category == spec.category }, past)
            .map { l -> l.filter { it.status != ActivityStatus.PENDING } }
            .firstOrNull { it.size >= MIN_PERSONAL }
            ?: return null
        return decided.count { it.status == ActivityStatus.COMPLETED }.toFloat() / decided.size
    }

    /** Overall completion rate of the user's recent plans; null with too little data. */
    private fun planCompletionRate(history: History): Float? {
        val firstDay = history.todayEpochDay - 60
        val decided = history.activities.filter {
            it.dateEpochDay in firstDay until history.todayEpochDay && it.status != ActivityStatus.PENDING
        }
        if (decided.size < 5) return null
        return decided.count { it.status == ActivityStatus.COMPLETED }.toFloat() / decided.size
    }

    /**
     * Fits a day's tasks into the time the user really has. Fixed blocks are always kept; the rest are taken in
     * deadline order (most important first among equals) until the budget is used, so a user who regularly leaves
     * much of the plan undone gets a lighter, realistic plan instead of a longer one.
     */
    fun planDay(tasks: List<PlanTask>, availableMinutes: Int, history: History): DayPlan {
        val estimates = tasks.associateWith { recommend(it.spec, history) }
        // 100% completion -> full time; 50% -> 80% of it.
        val budget = (availableMinutes * (0.6 + 0.4 * (planCompletionRate(history) ?: 1f))).roundToInt().coerceAtLeast(0)

        val scheduled = mutableListOf<PlannedTask>()
        val deferred = mutableListOf<PlanTask>()
        var used = 0
        tasks.filter { it.fixed }.forEach { scheduled += PlannedTask(it, estimates.getValue(it).minutes); used += estimates.getValue(it).minutes }

        tasks.withIndex().filter { !it.value.fixed }
            .sortedWith(compareBy({ it.value.spec.deadlineEpochDay ?: Long.MAX_VALUE }, { -it.value.spec.priority }, { it.index }))
            .forEach { t ->
                val m = estimates.getValue(t.value).minutes
                if (used + m <= budget) { scheduled += PlannedTask(t.value, m); used += m } else deferred += t.value
            }
        return DayPlan(scheduled, deferred, budget, used, availableMinutes)
    }
}
