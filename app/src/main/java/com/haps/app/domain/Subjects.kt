package com.haps.app.domain

/** The konkoor field (رشته) the user picks on first run; it only decides the starting list of subjects. */
enum class Track(val label: String, val hint: String) {
    MATH("ریاضی و فیزیک", "ریاضی، هندسه، گسسته، فیزیک، شیمی"),
    SCIENCE("علوم تجربی", "زیست، شیمی، فیزیک، ریاضی، زمین‌شناسی"),
    HUMANITIES("علوم انسانی", "ادبیات، عربی، اقتصاد، تاریخ، جامعه‌شناسی"),
}

data class SubjectDef(val id: String, val name: String, val color: Int)

/**
 * Starting subjects per track, plus the colour palette. Ids of the old hard-coded subjects ("math", "physics", ...)
 * are kept so blocks planned before subjects became editable still resolve.
 */
object Subjects {
    private fun argb(v: Long): Int = v.toInt()

    /** Colours offered for custom subjects, in order. */
    val PALETTE: List<Int> = listOf(
        argb(0xFF1CB0F6), argb(0xFF58CC02), argb(0xFFFF9600), argb(0xFFCE82FF),
        argb(0xFFFF4B4B), argb(0xFF00CD9C), argb(0xFFFFC800), argb(0xFFFF86D0),
        argb(0xFF2B70C9), argb(0xFFA56644), argb(0xFF7AC70C), argb(0xFF8B94A8),
    )

    private val BUILTIN: List<SubjectDef> = listOf(
        SubjectDef("science_9", "علوم تجربی نهم", PALETTE[1]),
        SubjectDef("iran_geography", "جغرافیای ایران", PALETTE[5]),
        SubjectDef("math", "ریاضی", PALETTE[0]),
        SubjectDef("geometry", "هندسه", PALETTE[8]),
        SubjectDef("discrete", "گسسته", PALETTE[3]),
        SubjectDef("physics", "فیزیک", PALETTE[2]),
        SubjectDef("chemistry", "شیمی", PALETTE[5]),
        SubjectDef("biology", "زیست", PALETTE[1]),
        SubjectDef("geology", "زمین‌شناسی", PALETTE[9]),
        SubjectDef("literature", "ادبیات", PALETTE[4]),
        SubjectDef("arabic", "عربی", PALETTE[6]),
        SubjectDef("religion", "دینی", PALETTE[10]),
        SubjectDef("english", "زبان", PALETTE[7]),
        SubjectDef("economics", "اقتصاد", PALETTE[2]),
        SubjectDef("history", "تاریخ", PALETTE[9]),
        SubjectDef("geography", "جغرافیا", PALETTE[5]),
        SubjectDef("social", "جامعه‌شناسی", PALETTE[3]),
        SubjectDef("philosophy", "فلسفه و منطق", PALETTE[8]),
        SubjectDef("psychology", "روان‌شناسی", PALETTE[11]),
        SubjectDef("calculus", "حسابان", PALETTE[0]),
        SubjectDef("probability", "آمار و احتمال", PALETTE[1]),
        SubjectDef("defense", "آمادگی دفاعی", PALETTE[2]),
        SubjectDef("health", "سلامت و بهداشت", PALETTE[3]),
        SubjectDef("social_identity", "هویت اجتماعی", PALETTE[4]),
        SubjectDef("family", "مدیریت خانواده و سبک زندگی", PALETTE[5]),
        SubjectDef("writing", "نگارش", PALETTE[6]),
        SubjectDef("media", "تفکر و سواد رسانه‌ای", PALETTE[7]),
        SubjectDef("environment", "انسان و محیط زیست", PALETTE[8]),
        SubjectDef("entrepreneurship", "کارگاه کارآفرینی و تولید", PALETTE[9]),
        SubjectDef("contemporary_history", "تاریخ معاصر ایران", PALETTE[10]),
        SubjectDef("iran_provinces", "استان‌شناسی", PALETTE[11]),
        SubjectDef("literary_sciences", "علوم و فنون ادبی", PALETTE[0]),
        SubjectDef("logic", "منطق", PALETTE[1]),
        SubjectDef("physical_education", "تربیت بدنی", PALETTE[2]),
        SubjectDef("lab", "آزمایشگاه علوم تجربی", PALETTE[5]),
        SubjectDef("art", "هنر", PALETTE[7]),
        SubjectDef("english_workbook", "کتاب کار زبان انگلیسی", PALETTE[8]),
    )

    private val byId = BUILTIN.associateBy { it.id }

    // Numbered volumes share a subject; the study form records the grade separately.
    // The setup screen lets the student trim electives offered by their school.
    private val common = listOf(
        "literature", "writing", "arabic", "religion", "english", "defense", "health",
        "family", "environment", "iran_provinces", "physical_education",
        "media", "entrepreneurship", "art", "english_workbook",
    )
    private val generalScience = listOf("lab", "geography", "contemporary_history", "social_identity")
    private val ids = mapOf(
        Track.MATH to listOf("math", "geometry", "probability", "calculus", "discrete", "physics", "chemistry") + generalScience,
        Track.SCIENCE to listOf("biology", "chemistry", "physics", "math", "geology") + generalScience,
        Track.HUMANITIES to listOf(
            "literary_sciences", "math", "economics", "history", "geography",
            "social", "logic", "philosophy", "psychology",
        ),
    )

    fun defaults(track: Track): List<SubjectDef> = (ids.getValue(track) + common).map { id ->
        val book = byId.getValue(id)
        when {
            track == Track.HUMANITIES && id == "math" -> book.copy(name = "ریاضی و آمار")
            track == Track.HUMANITIES && id == "philosophy" -> book.copy(name = "فلسفه")
            track == Track.HUMANITIES && id == "arabic" -> book.copy(name = "عربی تخصصی")
            id == "literature" -> book.copy(name = "فارسی")
            id == "religion" -> book.copy(name = "دین و زندگی")
            id == "english" -> book.copy(name = "زبان انگلیسی")
            id == "discrete" -> book.copy(name = "ریاضیات گسسته")
            id == "biology" -> book.copy(name = "زیست‌شناسی")
            else -> book
        }
    }

    /** Name of a subject id the table no longer (or does not yet) holds, e.g. a block from before the subjects table. */
    fun color(id: String): Int? = byId[id]?.color

    fun legacyName(id: String): String? = if (id == "other") "سایر" else byId[id]?.name

    /** Id for a user-made subject. [nowMillis] is passed in so it stays testable. */
    fun newId(nowMillis: Long, taken: Set<String>): String {
        var n = nowMillis
        while ("c" + n.toString(36) in taken) n++
        return "c" + n.toString(36)
    }

    /** Next colour for a custom subject: the first palette colour not yet used, else cycling. */
    fun nextColor(used: List<Int>): Int =
        PALETTE.firstOrNull { it !in used } ?: PALETTE[used.size % PALETTE.size]
}

/** Auto title of a study block: "شیمی · ۲۰ تست", "ریاضی · مرور", or just the subject. Empty without a subject. */
object TaskTitle {
    private val TYPE = mapOf("test" to "تست", "lesson" to "درس‌نامه", "review" to "مرور", "exercise" to "تمرین")

    fun auto(subjectName: String?, taskType: String?, quantity: Int?, digits: (Int) -> String = { it.toString() }): String {
        if (subjectName.isNullOrBlank()) return ""
        val type = TYPE[taskType] ?: return subjectName
        val counted = quantity != null && (taskType == "test" || taskType == "exercise")
        return if (counted) "$subjectName · ${digits(quantity!!)} $type" else "$subjectName · $type"
    }
}
