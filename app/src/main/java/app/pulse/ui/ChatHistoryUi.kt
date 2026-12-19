package app.pulse.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.pulse.MainViewModel
import app.pulse.data.ChatHistory
import app.pulse.data.ChatThread

/**
 * Riga sopra la chat, come nell'app Gemini: menu delle conversazioni a sinistra, titolo con freccia al centro
 * (il menu del titolo ha lo stile del Coach e la nuova chat) e icona "nuova chat" a destra.
 */
@Composable
internal fun ChatHeader(vm: MainViewModel, onMenu: () -> Unit, onStyle: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val rev = vm.settingsRev
    var titleMenu by remember { mutableStateOf(false) }
    val canNew = !vm.sending && vm.chat.isNotEmpty()
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, "Cronologia chat", tint = C.text) }
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(14.dp)).clickable { titleMenu = true }.padding(start = 8.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    vm.currentTitle, color = C.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(Icons.Filled.KeyboardArrowDown, "Opzioni della chat", tint = C.dim)
            }
            androidx.compose.material3.DropdownMenu(expanded = titleMenu, onDismissRequest = { titleMenu = false }) {
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Stile del Coach: ${app.pulse.data.CoachStyle.name(vm.prefs.coachIntensity)}") },
                    onClick = { titleMenu = false; onStyle() },
                )
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text("Nuova chat") }, enabled = canNew,
                    onClick = { titleMenu = false; vm.newChat() },
                )
            }
        }
        IconButton(onClick = { vm.newChat() }, enabled = canNew) {
            Icon(Icons.Filled.Edit, "Nuova chat", tint = if (canNew) C.text else C.dim.copy(alpha = 0.35f))
        }
    }
}

/** Cassetto a sinistra con le conversazioni salvate, ricerca e gruppi per data. */
@Composable
internal fun ChatDrawer(vm: MainViewModel, open: Boolean, onClose: () -> Unit, onOpenSettings: () -> Unit) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(open) { if (!open) { query = ""; vm.searchChats("") } }
    AnimatedVisibility(open, enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose),
        )
    }
    AnimatedVisibility(open, enter = slideInHorizontally { -it }, exit = slideOutHorizontally { -it }) {
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.84f).background(C.sheet).clickable(enabled = false) {}.padding(horizontal = 14.dp),
        ) {
            Spacer(Modifier.height(12.dp))
            GlassField(
                query, { query = it; vm.searchChats(it) }, modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Cerca nelle chat") }, singleLine = true,
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = !vm.sending) { vm.newChat(); onClose() }.padding(horizontal = 6.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Add, null, tint = C.accent, modifier = Modifier.size(20.dp))
                Text("Nuova chat", color = C.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp))
            }
            val hits = vm.chatSearchHits
            val shown = vm.threads.filter { hits == null || it.id in hits }
            val groups = ChatHistory.group(shown, System.currentTimeMillis())
            LazyColumn(Modifier.weight(1f)) {
                if (groups.isEmpty()) {
                    item {
                        Text(
                            if (hits != null) "Nessuna chat trovata." else "Qui compariranno le tue conversazioni.",
                            color = C.dim, fontSize = 13.sp, modifier = Modifier.padding(8.dp),
                        )
                    }
                }
                groups.forEach { (name, list) ->
                    item(key = "g_$name") { Text(name, color = C.dim, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp)) }
                    items(list, key = { it.id }) { t -> ThreadRow(vm, t, selected = t.id == vm.currentThreadId, onOpen = { vm.openThread(t.id); onClose() }) }
                }
            }
            Text(
                "Impostazioni del Coach", color = C.dim, fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth().clickable { onClose(); onOpenSettings() }.padding(horizontal = 6.dp, vertical = 16.dp),
            )
        }
    }
}

@Composable
private fun ThreadRow(vm: MainViewModel, t: ChatThread, selected: Boolean, onOpen: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) C.accent.copy(alpha = 0.14f) else Color.Transparent)
            .clickable(onClick = onOpen).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(t.title, color = C.text, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) { Icon(Icons.Filled.MoreVert, "Opzioni chat", tint = C.dim) }
            DropdownMenu(menu, { menu = false }) {
                DropdownMenuItem(text = { Text("Rinomina") }, onClick = { menu = false; renaming = true })
                DropdownMenuItem(text = { Text("Elimina", color = C.bad) }, onClick = { menu = false; confirmDelete = true })
            }
        }
    }
    if (renaming) {
        var name by remember { mutableStateOf(t.title) }
        AlertDialog(
            onDismissRequest = { renaming = false }, containerColor = C.sheet,
            title = { Text("Rinomina chat", color = C.text) },
            text = { GlassField(name, { name = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = { vm.renameThread(t.id, name); renaming = false }, enabled = name.isNotBlank()) { Text("Salva", color = C.accent) } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Annulla", color = C.dim) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = C.sheet,
            title = { Text("Eliminare la chat?", color = C.text) },
            text = { Text("«${t.title}» sparisce dal telefono.", color = C.dim) },
            confirmButton = { TextButton(onClick = { vm.deleteThread(t.id); confirmDelete = false }) { Text("Elimina", color = C.bad) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Annulla", color = C.dim) } },
        )
    }
}
