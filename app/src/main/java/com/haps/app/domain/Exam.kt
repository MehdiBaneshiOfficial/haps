package com.haps.app.domain

/** Countdown to the konkoor. The user types "days left"; only the resulting day is stored. */
object ExamCountdown {
    /** Whole days from today to the exam (0 on or after the day); null when no date is set. */
    fun daysLeft(examEpochDay: Long?, todayEpochDay: Long): Int? =
        examEpochDay?.let { (it - todayEpochDay).coerceAtLeast(0).toInt() }

    /** Parses typed days (Persian, Arabic-Indic or ASCII digits); null unless 0..1500. */
    fun parseDays(text: String): Int? {
        val ascii = text.trim().map {
            when (it) {
                in '۰'..'۹' -> '0' + (it - '۰')
                in '٠'..'٩' -> '0' + (it - '٠')
                else -> it
            }
        }.joinToString("")
        return ascii.toIntOrNull()?.takeIf { it in 0..1500 }
    }
}
