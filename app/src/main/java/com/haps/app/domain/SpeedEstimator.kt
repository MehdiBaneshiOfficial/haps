package com.haps.app.domain

import com.haps.app.data.SpeedSample
import kotlin.math.roundToInt

/**
 * Learns "minutes per unit" for each (subject, taskType) from timer-backed samples only.
 * Starts from a prior and moves toward the user's real speed as samples arrive.
 * Pure and deterministic, so it is unit-testable like the rest of domain/.
 */
object SpeedEstimator {

    /** Default minutes per unit when the user has no data yet. */
    private val PRIOR = mapOf(
        "test" to 2.5, "exercise" to 4.0, "review" to 1.0, "lesson" to 1.5,
    )
    private val SUBJECT_FACTOR = mapOf("math" to 1.3, "physics" to 1.3, "chemistry" to 1.1)

    /** How many real samples it takes for the user's own data to weigh as much as the prior. */
    private const val PRIOR_WEIGHT = 3.0
    /** Each older sample counts this much less than the next newer one. */
    private const val DECAY = 0.85

    data class Estimate(val minutesPerUnit: Double, val samples: Int) {
        fun minutesFor(quantity: Int): Int = (minutesPerUnit * quantity).roundToInt().coerceAtLeast(5)
        /** True once personal data dominates the prior. */
        val personal: Boolean get() = samples >= PRIOR_WEIGHT
    }

    fun prior(subject: String, taskType: String): Double =
        (PRIOR[taskType] ?: 2.0) * (SUBJECT_FACTOR[subject] ?: 1.0)

    fun estimate(subject: String, taskType: String, all: List<SpeedSample>): Estimate {
        val prior = prior(subject, taskType)
        val rates = all.asSequence()
            .filter { it.subject == subject && it.taskType == taskType && it.quantity > 0 && it.actualMinutes > 0 }
            .sortedBy { it.dateEpochDay }
            .map { it.actualMinutes.toDouble() / it.quantity }
            .toList()
        if (rates.isEmpty()) return Estimate(prior, 0)

        // Clip outliers (forgotten timer, abandoned session) around the median.
        val med = rates.sorted()[rates.size / 2]
        val clipped = rates.map { it.coerceIn(med / 3, med * 3) }

        // Recency-weighted mean, blended with the prior.
        var w = 1.0; var sumW = 0.0; var sum = 0.0
        for (r in clipped.asReversed()) { sum += r * w; sumW += w; w *= DECAY }
        val mean = (sum + prior * PRIOR_WEIGHT) / (sumW + PRIOR_WEIGHT)
        return Estimate(mean, rates.size)
    }
}
