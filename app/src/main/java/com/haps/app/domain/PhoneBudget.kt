package com.haps.app.domain

internal object PhoneBudget {
    data class Plan(val day: Long, val baseline: Int, val budget: Int)

    fun next(today: Long, history: Map<Long, Int>, previous: Plan?): Plan {
        val recent = history.filterKeys { it in (today - 7) until today }.toSortedMap().values.toList()
        if (previous == null || previous.baseline == 0) {
            if (recent.size < 2) return Plan(today, 0, 720)
            val baseline = recent.takeLast(4).average().toInt().coerceAtLeast(15)
            val first = baseline - (baseline * 12 / 100).coerceIn(5, 75)
            return Plan(today, baseline, first.coerceAtLeast(15))
        }
        val floor = (previous.baseline * 75 / 100).coerceIn(15, 120)
        val since = history.filterKeys { it in previous.day until today }.values
        if (since.size < 2 || since.average() > previous.budget * 1.25 || previous.budget <= floor) return previous
        val step = (previous.budget * 12 / 100).coerceIn(5, 60)
        return Plan(today, previous.baseline, (previous.budget - step).coerceAtLeast(floor))
    }

    fun visitOptions(remaining: Int, ceiling: Int): List<Int> {
        val available = minOf(remaining, ceiling)
        if (available <= 0) return emptyList()
        return listOf(minOf(5, available), minOf(10, available), available).distinct()
    }
}