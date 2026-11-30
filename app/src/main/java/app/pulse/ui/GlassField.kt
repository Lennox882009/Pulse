package app.pulse.ui

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation

/** Campo di testo coerente col vetro: sfondo traslucido, bordo morbido, evidenziazione nel colore del tema. */
@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
) {
    val fill = if (C.isLight) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.08f)
    val line = C.dim.copy(alpha = 0.45f)
    OutlinedTextField(
        value, onValueChange, modifier,
        label = label, placeholder = placeholder, supportingText = supportingText, isError = isError,
        visualTransformation = visualTransformation, keyboardOptions = keyboardOptions, keyboardActions = keyboardActions,
        singleLine = singleLine, maxLines = maxLines,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = fill, unfocusedContainerColor = fill, errorContainerColor = fill,
            focusedBorderColor = C.accent, unfocusedBorderColor = line,
            focusedTextColor = C.text, unfocusedTextColor = C.text,
            focusedLabelColor = C.accent, unfocusedLabelColor = C.dim,
            focusedPlaceholderColor = C.dim, unfocusedPlaceholderColor = C.dim,
            cursorColor = C.accent,
        ),
    )
}
