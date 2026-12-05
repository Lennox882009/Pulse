package app.pulse.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

/** Converte il markdown più comune nelle risposte del coach (**grassetto**, *corsivo*, elenchi, titoli) in testo formattato. */
fun markdownText(text: String): AnnotatedString = buildAnnotatedString {
    val lines = text.lines()
    lines.forEachIndexed { index, raw ->
        var line = raw.trimEnd().replace(Regex("^\\s*#{1,6}\\s+"), "")
        Regex("^\\s*[*-]\\s+").find(line)?.let {
            append("• ")
            line = line.substring(it.range.last + 1)
        }
        appendInline(line)
        if (index < lines.lastIndex) append("\n")
    }
}

private fun AnnotatedString.Builder.appendInline(s: String) {
    var i = 0
    while (i < s.length) {
        if (s.startsWith("**", i)) {
            val end = s.indexOf("**", i + 2)
            if (end > i + 2) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendInline(s.substring(i + 2, end)) }
                i = end + 2
            } else {
                i += 2
            }
        } else if (s[i] == '*') {
            val end = s.indexOf('*', i + 1)
            if (end > i + 1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendInline(s.substring(i + 1, end)) }
                i = end + 1
            } else {
                i += 1
            }
        } else {
            append(s[i])
            i += 1
        }
    }
}
