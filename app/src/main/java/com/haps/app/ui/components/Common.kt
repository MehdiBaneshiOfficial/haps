package com.haps.app.ui.components

import androidx.compose.ui.graphics.Color
import com.haps.app.data.ActivityCategory

/** Saturated colour of a category (thin "real time" bars, ring accents). Blue family leads; green / amber are the only off-palette accents. */
fun ActivityCategory.color(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFF1CB0F6)
    ActivityCategory.WORK -> Color(0xFF4F5BFF)
    ActivityCategory.EXERCISE -> Color(0xFF58CC02)
    ActivityCategory.SLEEP -> Color(0xFF5B6B8C)
    ActivityCategory.REST -> Color(0xFF06B6D4)
    ActivityCategory.PERSONAL -> Color(0xFFFFB020)
    ActivityCategory.OTHER -> Color(0xFF8B94A8)
}

/** Light block colours shown on the timeline; dark ink sits on them in both themes. */
fun ActivityCategory.pastel(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFFA5D3FF)
    ActivityCategory.WORK -> Color(0xFFBCC5FF)
    ActivityCategory.REST -> Color(0xFFC3EEF8)
    ActivityCategory.SLEEP -> Color(0xFFCBD4E8)
    ActivityCategory.EXERCISE -> Color(0xFFB4EFC8)
    ActivityCategory.PERSONAL -> Color(0xFFFFE08A)
    ActivityCategory.OTHER -> Color(0xFFE3E9F3)
}

/** Text colour used on top of a block colour. */
val OnPastel = Color(0xFF0B1426)

fun ActivityCategory.label(): String = when (this) {
    ActivityCategory.STUDY -> "مطالعه"; ActivityCategory.WORK -> "کار"; ActivityCategory.EXERCISE -> "ورزش"
    ActivityCategory.SLEEP -> "خواب"; ActivityCategory.REST -> "استراحت"; ActivityCategory.PERSONAL -> "شخصی"
    ActivityCategory.OTHER -> "سایر"
}

fun ActivityCategory.emoji(): String = when (this) {
    ActivityCategory.STUDY -> "📚"; ActivityCategory.WORK -> "💼"; ActivityCategory.EXERCISE -> "🏃"
    ActivityCategory.SLEEP -> "😴"; ActivityCategory.REST -> "☕"; ActivityCategory.PERSONAL -> "⭐"
    ActivityCategory.OTHER -> "📌"
}
