package com.haps.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haps.app.ui.theme.Clay

/** Sunken single-line text field with a placeholder (phone, password...). */
@Composable
fun HapsInput(
    value: String, onChange: (String) -> Unit, hint: String, type: KeyboardType, ime: ImeAction,
    modifier: Modifier = Modifier, transform: VisualTransformation = VisualTransformation.None, onDone: () -> Unit = {},
) {
    val c = Clay.c
    BasicTextField(
        value = value, onValueChange = onChange, singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.tx, textAlign = TextAlign.Start),
        cursorBrush = SolidColor(c.ac),
        visualTransformation = transform,
        keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime),
        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onDone() }),
        modifier = modifier.fillMaxWidth(),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().inset(16.dp).padding(horizontal = 16.dp, vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = c.sub)
                inner()
            }
        },
    )
}

/** Chunky full-width button: brand face + lip when enabled, flat grey when not. */
@Composable
fun HapsButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val c = Clay.c
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.fillMaxWidth().height(52.dp)
            .then(if (enabled) Modifier.clayAccent(16.dp, 4.dp) else Modifier.clay(16.dp, 3.dp))
            .clip(shape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) Color.White else c.sub, maxLines = 1)
    }
}
