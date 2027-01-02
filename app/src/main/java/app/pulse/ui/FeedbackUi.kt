package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.pulse.MainViewModel
import app.pulse.data.FeedbackItemEntity
import app.pulse.data.FeedbackKind
import app.pulse.data.FeedbackQueue
import org.json.JSONObject
import java.time.ZoneId

private fun title(item: FeedbackItemEntity): String = when (item.kind) {
    FeedbackKind.MORNING -> "Come ti senti oggi?"
    FeedbackKind.SLEEP -> "Com'è stato il sonno?"
    FeedbackKind.DOMS -> "${runCatching { app.pulse.data.Hevy.muscleName(JSONObject(item.contextJson).getString("muscle")) }.getOrDefault("Muscoli")}: quanto dolore senti?"
    FeedbackKind.WORKOUT -> "Com'è andato ${runCatching { JSONObject(item.contextJson).getString("title") }.getOrDefault("l'allenamento").lowercase()}?"
    else -> "Domanda"
}

private fun hint(item: FeedbackItemEntity): String = when (item.kind) {
    FeedbackKind.MORNING -> "Da 1 (distrutto) a 5 (al top). Serve a tarare il Recupero su di te."
    FeedbackKind.DOMS -> {
        val recent = runCatching { JSONObject(item.contextJson).getString("title") }.getOrNull()
        "Da 0 (niente) a 5 (molto dolenti)." + (recent?.let { " Vale per tutto il lavoro recente: $it." } ?: "") +
            " Te lo chiedo mattina e sera finché scendi a 0 o 1. Non è una diagnosi: dopo 5 episodi sullo stesso muscolo e sport correggo di poco i tempi di recupero, se la calibrazione per categoria è accesa. Se senti dolore acuto o hai un infortunio, usa la sezione Salute."
    }
    FeedbackKind.SLEEP -> "Da 1 (pessimo) a 5 (ottimo). Per ora la risposta è solo raccolta per capire se il punteggio del sonno ti somiglia: non lo cambia."
    FeedbackKind.WORKOUT -> {
        val strain = runCatching { JSONObject(item.contextJson).getString("strain") }.getOrNull()
        "Da 1 (molto facile) a 5 (sforzo massimo)" + (strain?.let { " · sforzo calcolato $it" } ?: "") + ". Serve a tarare lo sforzo su di te."
    }
    else -> ""
}

private fun seconds(items: List<FeedbackItemEntity>, extras: Int) =
    FeedbackQueue.totalSeconds(items) + extras * FeedbackQueue.ESTIMATED_SECONDS_RATING

/** L'ingresso fisso alla pagina Feedback, in alto in Oggi, con il numero di domande in attesa. */
@Composable
fun FeedbackInboxButton(vm: MainViewModel, modifier: Modifier = Modifier) {
    val n = vm.feedbackVisible.size + vm.feedbackExtras()
    IconButton(onClick = { vm.showFeedback = true }, modifier = modifier) {
        BadgedBox(badge = { if (n > 0) Badge(containerColor = C.accent, contentColor = C.onAccent) { Text("$n") } }) {
            Icon(Icons.Filled.Notifications, contentDescription = if (n == 0) "Feedback: nessuna domanda" else "Feedback: $n in attesa", tint = C.text)
        }
    }
}

/** Riga nella schermata Oggi: quante domande aspettano e quanto tempo servono. Compare solo se ce ne sono. */
@Composable
fun FeedbackCard(vm: MainViewModel) {
    val items = vm.feedbackVisible
    val extras = vm.feedbackExtras()
    val count = items.size + extras
    if (count == 0 || vm.selectedDate != null) return
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // La colonna prende lo spazio che resta: con il testo grande «Rispondi» non si spezza.
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text("Feedback", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "$count ${if (count == 1) "domanda aperta" else "domande aperte"} · ${FeedbackQueue.minutesText(seconds(items, extras))}",
                color = C.dim, fontSize = 12.sp,
            )
        }
        TextButton(onClick = { vm.showFeedback = true }) { Text("Rispondi", color = C.accent) }
    }
}

/** La pagina con tutte le domande: si risponde con un tocco, si può saltare o rimandare. */
@Composable
fun FeedbackScreen(vm: MainViewModel) {
    if (!vm.showFeedback) return
    val items = vm.feedbackVisible
    val extras = vm.feedbackExtras()
    val count = items.size + extras
    Dialog(
        onDismissRequest = { vm.showFeedback = false },
        // decorFitsSystemWindows = false: serve perché imePadding tenga il campo sopra la tastiera.
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(C.bg)) {
            Column(
                Modifier.fillMaxSize().systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Feedback", color = C.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    TextButton(onClick = { vm.showFeedback = false }) { Text("Chiudi", color = C.accent) }
                }
                IllnessQuestionCard(vm)
                val b = vm.feedbackBudgetView
                Text(
                    if (count == 0) "Nessuna domanda per ora."
                    else "$count ${if (count == 1) "domanda" else "domande"} · ${FeedbackQueue.minutesText(seconds(items, extras))}",
                    color = C.dim, fontSize = 13.sp,
                )
                Text(
                    "Oggi hai risposto a ${b.answeredToday}. Al giorno chiedo al massimo ${FeedbackQueue.MAX_ITEMS_PER_DAY} domande e 5 minuti, solo su cose recenti.",
                    color = C.dim, fontSize = 12.sp,
                )
                items.forEach { item -> FeedbackQuestion(vm, item) }
                SleepDoubtCards(vm)
                KindQuestionCards(vm, vm.feedbackKindWorkouts())
                vm.scoreToNote()?.let { ScoreNoteCard(vm, it) }
            }
        }
    }
}

@Composable
private fun FeedbackQuestion(vm: MainViewModel, item: FeedbackItemEntity) {
    var note by remember(item.id) { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            Text(title(item), color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            FeedbackQueue.whenText(item, ZoneId.systemDefault())?.let { Text(it, color = C.dim, fontSize = 13.sp) }
        }
        RatingButtons(null, range = if (item.kind == FeedbackKind.DOMS) 0..5 else 1..5) { vm.answerFeedback(item.id, it, note) }
        when (item.kind) {
            FeedbackKind.WORKOUT -> Text(EFFORT_LEGEND, color = C.dim, fontSize = 12.sp)
            FeedbackKind.MORNING -> Text(RECOVERY_LEGEND, color = C.dim, fontSize = 12.sp)
            else -> {}
        }
        Text(hint(item), color = C.dim, fontSize = 12.sp)
        GlassField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Nota (facoltativa)") }, singleLine = true)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { vm.snoozeFeedback(item.id) }) { Text("Più tardi", color = C.dim) }
            TextButton(onClick = { vm.skipFeedback(item.id, "non ricordo") }) { Text("Non ricordo", color = C.dim) }
            TextButton(onClick = { vm.skipFeedback(item.id, "salta") }) { Text("Salta", color = C.dim) }
        }
    }
}

/** Domanda sull'avviso dei segnali fuori norma: se rispondi sì, nasce un malessere in Salute; se no, l'avviso conta come falso allarme e la soglia si adatta. */
@Composable
fun IllnessQuestionCard(vm: MainViewModel) {
    val r = vm.illnessQuestion() ?: return
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(24.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Segnali fuori dalla tua norma", color = C.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(app.pulse.data.IllnessAlert.text(r), color = C.dim, fontSize = 13.sp)
        Text("Ti senti poco bene o stai covando qualcosa?", color = C.text, fontSize = 15.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Button(onClick = { vm.answerIllness(true) }) { Text("Sì, sto male") }
            androidx.compose.material3.OutlinedButton(onClick = { vm.answerIllness(false) }) { Text("No, sto bene", color = C.text) }
        }
        Text("Le risposte servono solo a tarare la sensibilità dell'avviso su di te. «Sì» registra un malessere in Salute, Malanni.", color = C.dim, fontSize = 12.sp)
    }
}
