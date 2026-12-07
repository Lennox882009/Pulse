package app.pulse.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Quando il campo prende il focus e la tastiera è aperta, lo porta in vista sopra la tastiera (con un po' di margine sotto).
 * Riprova più volte perché la tastiera si anima e il layout si assesta dopo.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
fun Modifier.keepVisibleAboveKeyboard(): Modifier = composed {
    val requester = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val imeVisible = WindowInsets.isImeVisible
    val margin = with(LocalDensity.current) { 40.dp.toPx() }
    LaunchedEffect(focused, imeVisible) {
        if (focused && imeVisible) {
            repeat(3) { n ->
                delay(if (n == 0) 120L else 250L)
                requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + margin))
            }
        }
    }
    this.bringIntoViewRequester(requester).onSizeChanged { size = it }.onFocusChanged { focused = it.hasFocus }
}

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
        value, onValueChange, modifier.keepVisibleAboveKeyboard(),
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
