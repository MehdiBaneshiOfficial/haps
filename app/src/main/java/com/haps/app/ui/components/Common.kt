package com.haps.app.ui.components

import androidx.compose.ui.graphics.Color
import com.haps.app.data.ActivityCategory

/** Saturated colour of a category (thin "real time" bars, block lips). Warm Phoenix family; teal and indigo are the cool accents. */
fun ActivityCategory.color(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFFFFB020)
    ActivityCategory.WORK -> Color(0xFFF04A1F)
    ActivityCategory.EXERCISE -> Color(0xFF3FB68B)
    ActivityCategory.SLEEP -> Color(0xFF6B7AA8)
    ActivityCategory.REST -> Color(0xFF2BB5C0)
    ActivityCategory.PERSONAL -> Color(0xFFE0457B)
    ActivityCategory.OTHER -> Color(0xFF9A8F86)
}

/** Light block colours shown on the timeline; dark ink sits on them in both themes. */
fun ActivityCategory.pastel(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFFFFDF8A)
    ActivityCategory.WORK -> Color(0xFFFFC2A8)
    ActivityCategory.REST -> Color(0xFFBDEBEF)
    ActivityCategory.SLEEP -> Color(0xFFCDD3EA)
    ActivityCategory.EXERCISE -> Color(0xFFBDEBCB)
    ActivityCategory.PERSONAL -> Color(0xFFFFC6D9)
    ActivityCategory.OTHER -> Color(0xFFE8E0D8)
}

/** Text colour used on top of a block colour. */
val OnPastel = Color(0xFF241510)

fun ActivityCategory.label(): String = when (this) {
    ActivityCategory.STUDY -> "مطالعه"; ActivityCategory.WORK -> "کار"; ActivityCategory.EXERCISE -> "ورزش"
    ActivityCategory.SLEEP -> "خواب"; ActivityCategory.REST -> "استراحت"; ActivityCategory.PERSONAL -> "شخصی"
    ActivityCategory.OTHER -> "سایر"
}
