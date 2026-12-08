package com.haps.app.ui.components

import androidx.compose.ui.graphics.Color
import com.haps.app.data.ActivityCategory

/** Saturated colour of a category (thin "real time" bars, block lips). Gold leads; terracotta, sage, teal and slate are quiet companions. */
fun ActivityCategory.color(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFFE3B54E)
    ActivityCategory.WORK -> Color(0xFFC8553D)
    ActivityCategory.EXERCISE -> Color(0xFF5FA989)
    ActivityCategory.SLEEP -> Color(0xFF7683A8)
    ActivityCategory.REST -> Color(0xFF3BA7A8)
    ActivityCategory.PERSONAL -> Color(0xFFC9607F)
    ActivityCategory.OTHER -> Color(0xFF9A9288)
}

/** Light block colours shown on the timeline; dark ink sits on them in both themes. */
fun ActivityCategory.pastel(): Color = when (this) {
    ActivityCategory.STUDY -> Color(0xFFF3DFA5)
    ActivityCategory.WORK -> Color(0xFFF0C3B5)
    ActivityCategory.EXERCISE -> Color(0xFFCBE3D3)
    ActivityCategory.SLEEP -> Color(0xFFD3D8E8)
    ActivityCategory.REST -> Color(0xFFC4E3E3)
    ActivityCategory.PERSONAL -> Color(0xFFEFCAD6)
    ActivityCategory.OTHER -> Color(0xFFE6E0D6)
}

/** Text colour used on top of a block colour. */
val OnPastel = Color(0xFF241A0F)

fun ActivityCategory.label(): String = when (this) {
    ActivityCategory.STUDY -> "مطالعه"; ActivityCategory.WORK -> "کار"; ActivityCategory.EXERCISE -> "ورزش"
    ActivityCategory.SLEEP -> "خواب"; ActivityCategory.REST -> "استراحت"; ActivityCategory.PERSONAL -> "شخصی"
    ActivityCategory.OTHER -> "سایر"
}
