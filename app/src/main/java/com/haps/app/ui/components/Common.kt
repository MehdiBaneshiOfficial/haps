package com.haps.app.ui.components

import androidx.compose.ui.graphics.Color
import com.haps.app.data.ActivityCategory

/** Saturated colour of a category (thin "real time" bars, ring accents). */
fun ActivityCategory.color(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFF3B82F6)
    ActivityCategory.WORK -> Color(0xFF7C5CFF)
    ActivityCategory.EXERCISE -> Color(0xFF22A55B)
    ActivityCategory.SLEEP -> Color(0xFFC2457A)
    ActivityCategory.REST -> Color(0xFF0EA5C6)
    ActivityCategory.PERSONAL -> Color(0xFFF08A24)
    ActivityCategory.OTHER -> Color(0xFF8B94A8)
}

/** The soft pastel the UI actually shows (same palette family as Diban). Dark text sits on it in both themes. */
fun ActivityCategory.pastel(): Color = when (this) {
    ActivityCategory.WORK -> Color(0xFFD9D0F7)
    ActivityCategory.STUDY -> Color(0xFFC9E4F7)
    ActivityCategory.EXERCISE -> Color(0xFFCDEBC9)
    ActivityCategory.PERSONAL -> Color(0xFFFBE3A1)
    ActivityCategory.SLEEP -> Color(0xFFF5C8DC)
    ActivityCategory.REST -> Color(0xFFC8EDE6)
    ActivityCategory.OTHER -> Color(0xFFE0E0E6)
}

/** Text colour used on top of a pastel block. */
val OnPastel = Color(0xFF3C3754)
