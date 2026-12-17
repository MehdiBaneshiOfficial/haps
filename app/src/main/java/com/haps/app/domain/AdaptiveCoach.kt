package com.haps.app.domain

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

enum class CoachTone(val label: String) {
    DEFAULT("پیش‌فرض"), SUPPORTIVE("همدلانه"), DIRECT("مستقیم");
}

enum class CoachFeedback { APPLIED, LATER, HELPFUL, UNHELPFUL }

data class CoachExperience(
    val day: Long,
    val key: String,
    val period: Int,
    val feedback: CoachFeedback? = null,
    val activityId: Long? = null,
    val completed: Boolean? = null,
) {
    val positive: Boolean?
        get() = when (feedback) {
            CoachFeedback.HELPFUL -> true
            CoachFeedback.UNHELPFUL, CoachFeedback.LATER -> false
            CoachFeedback.APPLIED -> completed
            null -> null
        }
}

object AdaptiveCoach {
    fun order(messages: List<CoachMessage>, history: List<CoachExperience>, day: Long, period: Int): List<CoachMessage> {
        val recent = history.filter { it.day in (day - 56) until day && it.period == period && it.positive != null }
        if (recent.size < 5) return messages
        return messages.groupBy { if (it.priority in 35..65) 35 else it.priority }.toSortedMap(reverseOrder()).values.flatMap { group ->
            if (group.size < 2) group else group.sortedByDescending { message ->
                val arm = arm(message.key)
                val records = recent.filter { arm(it.key) == arm }
                val wins = records.count { it.positive == true }
                val random = Random(day xor (31L * period + arm.hashCode()))
                // Beta(a, b) is the a-th order statistic of a+b-1 uniform samples.
                List(records.size + 3) { random.nextDouble() }.sorted()[wins + 1]
            }.map { message ->
                val records = recent.filter { arm(it.key) == arm(message.key) }
                if (records.size < 3) message else {
                    val wins = records.count { it.positive == true }
                    message.copy(why = message.why + "\nدر سابقهٔ همین بازهٔ روز، نتیجهٔ ${wins} مورد از ${records.size} پیشنهاد مشابه مثبت بوده.")
                }
            }
        }
    }

    private fun arm(key: String) = listOf("late_", "soon_", "peak_", "neglect_", "skip_", "exam_drop_")
        .firstOrNull { key.startsWith(it) && key != "late_night" } ?: key

    /** Smoothed local estimate. An insufficient sample leaves the baseline in control. */
    fun completion(completed: Int, observed: Int): Double? =
        if (observed >= 5 && completed in 0..observed) (completed + 2.0) / (observed + 4.0) else null

    /** Compare two complete weeks. Silent when there is too little observed study. */
    fun slowing(older: List<Int>, recent: List<Int>): Boolean {
        if (older.size != 7 || recent.size != 7 || older.count { it > 0 } < 4) return false
        val baseline = older.average()
        val spread = sqrt(older.sumOf { (it - baseline) * (it - baseline) } / older.size)
        return baseline - recent.average() >= maxOf(15.0, spread, baseline * 0.30)
    }
}

object TopicMastery {
    fun update(prior: Double?, correct: Boolean): Double {
        val p = prior ?: 0.25
        val likelihoodIfKnown = if (correct) 0.9 else 0.1
        val likelihoodIfUnknown = if (correct) 0.2 else 0.8
        val posterior = p * likelihoodIfKnown / (p * likelihoodIfKnown + (1 - p) * likelihoodIfUnknown)
        return posterior + (1 - posterior) * 0.12
    }
}

enum class RecallGrade(val label: String) {
    AGAIN("فراموش کردم"), HARD("سخت بود"), GOOD("خوب بود"), EASY("آسان بود");
}

data class RecallState(val day: Long, val difficulty: Double, val stability: Double, val due: Long)

/** FSRS 4.5 equations with published default weights and target retention of 90%. */
object AdaptiveReview {
    private val w = doubleArrayOf(0.4872, 1.4003, 3.7145, 13.8206, 5.1618, 1.2298, 0.8975,
        0.031, 1.6474, 0.1367, 1.0461, 2.1072, 0.0793, 0.3246, 1.587, 0.2272, 2.8755)

    fun rate(previous: RecallState?, grade: RecallGrade, day: Long): RecallState {
        val g = grade.ordinal + 1
        val initialDifficulty = (w[4] - w[5] * (g - 3)).coerceIn(1.0, 10.0)
        if (previous == null) return state(day, initialDifficulty, w[g - 1])
        val s = previous.stability
        val d = previous.difficulty
        val adjusted = (d - w[6] * (g - 3)).coerceIn(1.0, 10.0)
        val difficulty = (w[7] * w[4] + (1 - w[7]) * adjusted).coerceIn(1.0, 10.0)
        val retention = 1.0 / sqrt(1.0 + (19.0 / 81.0) * (day - previous.day).coerceAtLeast(0) / s)
        val stability = if (grade == RecallGrade.AGAIN) {
            minOf(s, w[11] * exp(-w[12] * ln(d)) * (exp(w[13] * ln(s + 1)) - 1) * exp(w[14] * (1 - retention)))
        } else {
            val modifier = when (grade) { RecallGrade.HARD -> w[15]; RecallGrade.EASY -> w[16]; else -> 1.0 }
            s * (1 + exp(w[8]) * (11 - d) * exp(-w[9] * ln(s)) * (exp(w[10] * (1 - retention)) - 1) * modifier)
        }
        return state(day, difficulty, stability)
    }

    private fun state(day: Long, difficulty: Double, stability: Double): RecallState {
        val safe = stability.coerceIn(0.1, 36500.0)
        return RecallState(day, difficulty, safe, day + kotlin.math.round(safe).toLong().coerceAtLeast(1))
    }
}

data class StudyBlockFeatures(val minute: Int, val duration: Int, val subject: String?)
data class StudyOutcome(val block: StudyBlockFeatures, val completed: Boolean)

/** A regularized logistic model fitted locally to resolved study blocks. */
object BlockCompletionModel {
    fun estimate(history: List<StudyOutcome>, target: StudyBlockFeatures): Double? {
        if (history.size < 12 || history.count { it.completed } < 3 || history.count { !it.completed } < 3) return null
        fun features(b: StudyBlockFeatures): DoubleArray {
            val hour = 2 * Math.PI * b.minute / 1440.0
            return doubleArrayOf(1.0, kotlin.math.sin(hour), kotlin.math.cos(hour),
                (b.duration.coerceIn(5, 120) - 35) / 45.0,
                if (target.subject != null && target.subject == b.subject) 1.0 else 0.0)
        }
        fun predict(w: DoubleArray, x: DoubleArray) = 1.0 / (1 + exp(-w.indices.sumOf { w[it] * x[it] }))
        val w = DoubleArray(5)
        val rows = history.map { features(it.block) to if (it.completed) 1.0 else 0.0 }
        repeat(40) {
            val gradient = DoubleArray(w.size)
            rows.forEach { (x, y) ->
                val error = predict(w, x) - y
                w.indices.forEach { j -> gradient[j] += error * x[j] }
            }
            w.indices.forEach { j ->
                val regularization = if (j == 0) 0.0 else 0.08 * w[j]
                w[j] -= 0.5 * (gradient[j] / rows.size + regularization)
            }
        }
        return predict(w, features(target))
    }
}

/** Forward filter over two states: regular and below the user's recent routine. */
object StudyRoutineFilter {
    fun belowRoutine(baseline: List<Int>, observations: List<Int>): Double? {
        if (baseline.count { it > 0 } < 4 || observations.isEmpty()) return null
        val threshold = baseline.average() * 0.6
        var below = 0.15
        observations.forEach { minutes ->
            val predicted = below * 0.72 + (1 - below) * 0.13
            val low = minutes < threshold
            val likelihoodBelow = if (low) 0.78 else 0.22
            val likelihoodRegular = if (low) 0.23 else 0.77
            below = predicted * likelihoodBelow /
                (predicted * likelihoodBelow + (1 - predicted) * likelihoodRegular)
        }
        return below
    }
}

/** Beta-smoothed preference learned from outcomes of short and longer planned blocks. */
object StudyBlockPreference {
    fun rescueMinutes(history: List<StudyOutcome>): Int {
        fun score(group: List<StudyOutcome>) =
            AdaptiveCoach.completion(group.count { it.completed }, group.size)
        val short = score(history.filter { it.block.duration <= 20 }) ?: return 20
        val long = score(history.filter { it.block.duration > 20 }) ?: return 20
        return when {
            short > long + 0.15 -> 15
            long > short + 0.15 -> 25
            else -> 20
        }
    }
}
