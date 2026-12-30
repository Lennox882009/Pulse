package app.pulse.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Barra che si riempie con una molla alla prima comparsa e quando il valore cambia. */
@Composable
fun AnimatedBar(fraction: Float, color: Color, id: String, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val f = rememberSpringValue(fraction.coerceIn(0f, 1f), id).coerceIn(0f, 1f)
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(color.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxWidth(f).height(height).clip(RoundedCornerShape(height)).background(color))
    }
}

/** Elenco di righe in una sola superficie, separate da una linea sottile. */
@Composable
fun DataList(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)), content = content)
}

@Composable
fun RowDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(C.line))
}

/** Riga di dato: etichetta, valore e, se serve, una nota colorata. Con [onClick] mostra la freccia e si può toccare. */
@Composable
fun DataRow(
    label: String,
    value: String,
    note: String? = null,
    noteColor: Color = C.dim,
    dot: Color? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.size(10.dp))
        }
        // Una nota o un valore lunghi vanno sotto il nome, a tutta larghezza, così nessun testo viene schiacciato.
        val noteBelow = note != null && note.length > 14
        val valueBelow = value.length > 16
        Column(Modifier.weight(1f)) {
            Text(label, color = C.text.copy(alpha = 0.85f), fontSize = 14.sp)
            if (valueBelow) Text(value, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 2.dp))
            if (noteBelow && note != null) Text(note, color = noteColor, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
        }
        if (!valueBelow) Text(value, color = C.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
        if (note != null && !noteBelow) {
            Text(note, color = noteColor, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.padding(start = 10.dp))
        }
        if (onClick != null) Text("›", color = C.dim, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
fun SectionHeader(title: String, hint: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (hint != null) Text(hint, color = C.dim, fontSize = 12.sp)
    }
}

/** Selettore a pillole: l'indicatore con l'accento scivola da una voce all'altra. */
@Composable
fun PillSelector(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = C.accent,
    onColor: Color = C.onAccent,
    itemHeight: Dp = 34.dp,
) {
    val tick = rememberTick()
    val gap = 2.dp
    Box(modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).padding(3.dp)) {
        BoxWithConstraints {
            val n = options.size.coerceAtLeast(1)
            val itemW = (maxWidth - gap * (n - 1)) / n
            val pos by animateFloatAsState(
                selected.toFloat(),
                spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                label = "pillPos",
            )
            val step = with(LocalDensity.current) { (itemW + gap).toPx() }
            Box(
                Modifier
                    .offset { IntOffset((step * pos).roundToInt(), 0) }
                    .width(itemW)
                    .height(itemHeight)
                    .clip(RoundedCornerShape(13.dp))
                    .background(color),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                options.forEachIndexed { i, label ->
                    val on = i == selected
                    val fg by animateColorAsState(if (on) onColor else C.dim, label = "pillText")
                    Box(
                        Modifier
                            .weight(1f)
                            .height(itemHeight)
                            .clip(RoundedCornerShape(13.dp))
                            .clickable { if (i != selected) tick(); onSelect(i) },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = fg, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
                }
            }
        }
    }
}

/** Foglio dal basso, opaco, per i dettagli di un dato. */
/** Messaggio di errore corrente dell'app, così anche i fogli (che coprono lo schermo) possono mostrarlo. */
val LocalErrorText = androidx.compose.runtime.compositionLocalOf<String?> { null }
val LocalErrorDismiss = androidx.compose.runtime.compositionLocalOf<() -> Unit> { {} }

/** Riquadro d'errore leggibile per intero; un tocco lo chiude. */
@Composable
fun ErrorNote(text: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        text, color = C.bad, fontSize = 13.sp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(C.sheet)
            .border(1.dp, C.bad.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .clickable(onClick = onDismiss)
            .padding(12.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    // Solo "aperto del tutto": se il contenuto cresce (un bicchiere in più, un voto) il foglio si allarga verso l'alto
    // invece di scendere e risalire tra due altezze.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.sheet,
        contentColor = C.text,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            LocalErrorText.current?.let { ErrorNote(it, LocalErrorDismiss.current, Modifier.padding(bottom = 12.dp)) }
            content()
        }
    }
}

/** Intestazione standard di un foglio: titolo, numero grande colorato e sottotitolo. */
@Composable
fun SheetHeader(title: String, value: String, color: Color = C.text, subtitle: String? = null) {
    Text(title, color = C.dim, fontSize = 14.sp)
    Text(value, color = color, fontSize = 40.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
    if (subtitle != null) Text(subtitle, color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp))
    Spacer(Modifier.height(16.dp))
}

@Composable
fun SheetNote(text: String) {
    Text(text, color = C.dim, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(top = 14.dp))
}
