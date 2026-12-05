package app.pulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel

private val suggestions = listOf(
    "Come sto oggi?",
    "Come dovrei allenarmi oggi?",
    "Come posso dormire meglio?",
    "Cosa mangio per recuperare?",
)

@Composable
fun CoachScreen(vm: MainViewModel) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val hasKey = vm.prefs.geminiKey.isNotBlank()

    LaunchedEffect(vm.chat.size, vm.sending) {
        if (vm.chat.isNotEmpty()) listState.animateScrollToItem(vm.chat.lastIndex)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (!hasKey) {
            PCard(Modifier.padding(16.dp)) {
                Text("Serve una chiave Gemini (gratuita)", color = C.text, fontSize = 15.sp)
                Text(
                    "Creala su aistudio.google.com/apikey e incollala in Impostazioni (icona ingranaggio).",
                    color = C.dim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        if (vm.chat.isEmpty()) {
            Column(
                Modifier.weight(1f).padding(16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text("Chiedi al tuo coach", color = C.text, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(
                    "Ha accesso ai tuoi punteggi di oggi, agli allenamenti e ai pasti registrati.",
                    color = C.dim,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
                suggestions.forEachIndexed { i, s ->
                    Box(
                        Modifier
                            .cascade(i)
                            .padding(vertical = 4.dp)
                            .fillMaxWidth()
                            .pressScale { vm.send(s) }
                            .glass(RoundedCornerShape(16.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) { Text(s, color = C.text, fontSize = 15.sp) }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(vm.chat.toList()) { msg ->
                    val mine = msg.role == "user"
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                    ) {
                        Box(
                            Modifier
                                .cascade(0)
                                .fillMaxWidth(0.85f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    when {
                                        msg.error -> C.bad.copy(alpha = 0.25f)
                                        mine -> C.accent
                                        else -> C.card
                                    },
                                )
                                .padding(12.dp),
                        ) { Text(msg.text, color = if (mine && !msg.error) C.onAccent else C.text, fontSize = 14.sp) }
                    }
                }
                if (vm.sending) {
                    item { Text("Il coach sta scrivendo...", color = C.dim, fontSize = 13.sp) }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Scrivi un messaggio") },
                maxLines = 4,
            )
            IconButton(
                onClick = {
                    vm.send(input)
                    input = ""
                },
                enabled = !vm.sending,
                modifier = Modifier.padding(start = 8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(C.accent),
            ) {
                Icon(Icons.Filled.Send, contentDescription = "Invia", tint = C.onAccent)
            }
        }
    }
}
