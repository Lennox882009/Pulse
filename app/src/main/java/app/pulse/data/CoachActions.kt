package app.pulse.data

import org.json.JSONObject

/**
 * Azione che il coach propone: l'utente la conferma (anche dopo averla corretta) con un tocco.
 * Principio dell'app: il coach può fare, inserire e modificare qualunque parametro che anche l'utente può toccare,
 * ma sempre attraverso una card da confermare. La chiave API di Gemini non è modificabile dal coach.
 */
data class CoachAction(
    val tag: String,
    val fields: Map<String, String>,
    val saved: Boolean = false,
)

class ActionField(
    val key: String,
    val label: String,
    val numeric: Boolean = true,
    /** Campo tecnico (per esempio l'id di un pasto): non si mostra né si modifica. */
    val hidden: Boolean = false,
    /** Orario "HH:MM": si sceglie dal selettore invece di scriverlo. */
    val time: Boolean = false,
    /** Valori che un campo orario accetta al posto di un'ora, mostrati come scelte. */
    val choices: List<String> = emptyList(),
)

class ActionSpec(
    val tag: String,
    val title: String,
    val button: String,
    val fields: List<ActionField>,
    /** Se vero, la card e il foglio mostrano solo i campi presenti: quelli assenti restano invariati. */
    val onlyPresent: Boolean,
    val destructive: Boolean = false,
    val summary: (Map<String, String>) -> String,
    val doneText: String = "Fatto ✓",
    /** Si applica da sola appena il Coach la scrive: la card avvisa e offre "Annulla". */
    val auto: Boolean = false,
)

object CoachActions {
    private val num = { v: String? -> v?.takeIf { it.isNotBlank() } }

    val specs: Map<String, ActionSpec> = listOf(
        ActionSpec(
            "PASTO", "Nuovo pasto", "Registra",
            listOf(
                ActionField("nome", "Nome", numeric = false), ActionField("kcal", "Calorie (kcal)"),
                ActionField("proteine", "Proteine (g)"), ActionField("carboidrati", "Carboidrati (g)"), ActionField("grassi", "Grassi (g)"),
            ),
            onlyPresent = false,
            summary = { f -> "${f["nome"] ?: "Pasto"}\n${f["kcal"] ?: "0"} kcal · P ${f["proteine"] ?: "0"} · C ${f["carboidrati"] ?: "0"} · G ${f["grassi"] ?: "0"}" },
            doneText = "Registrato in Cibo ✓",
        ),
        ActionSpec(
            "PASTO_MODIFICA", "Modifica pasto", "Applica",
            listOf(
                ActionField("id", "id", hidden = true), ActionField("nome", "Nome", numeric = false), ActionField("kcal", "Calorie (kcal)"),
                ActionField("proteine", "Proteine (g)"), ActionField("carboidrati", "Carboidrati (g)"), ActionField("grassi", "Grassi (g)"),
            ),
            onlyPresent = true,
            summary = { f ->
                val rest = listOfNotNull(num(f["kcal"])?.let { "$it kcal" }, num(f["proteine"])?.let { "P $it" }, num(f["carboidrati"])?.let { "C $it" }, num(f["grassi"])?.let { "G $it" }).joinToString(" · ")
                if (f["nome"] != null && rest.isNotEmpty()) "${f["nome"]}\n$rest" else f["nome"] ?: rest
            },
            doneText = "Pasto modificato ✓",
        ),
        ActionSpec(
            "PASTO_ELIMINA", "Elimina pasto", "Elimina",
            listOf(ActionField("id", "id", hidden = true), ActionField("nome", "Nome", numeric = false, hidden = true)),
            onlyPresent = true, destructive = true,
            summary = { f -> f["nome"] ?: "Pasto" },
            doneText = "Pasto eliminato ✓",
        ),
        ActionSpec(
            "ACQUA", "Acqua", "Registra",
            listOf(ActionField("ml", "Quantità (ml)")), onlyPresent = false,
            summary = { f -> "${f["ml"] ?: "0"} ml" }, doneText = "Registrata ✓",
        ),
        ActionSpec(
            "CAFFEINA", "Caffeina", "Registra",
            listOf(ActionField("nome", "Bevanda", numeric = false), ActionField("mg", "Caffeina (mg)")), onlyPresent = false,
            summary = { f -> "${f["nome"] ?: "Caffè"} · ${f["mg"] ?: "0"} mg" }, doneText = "Registrata ✓",
        ),
        ActionSpec(
            "PESO", "Peso", "Registra",
            listOf(ActionField("kg", "Peso (kg)")), onlyPresent = false,
            summary = { f -> "${f["kg"] ?: "0"} kg" }, doneText = "Registrato ✓",
        ),
        ActionSpec(
            "OBIETTIVI", "Obiettivi", "Applica",
            listOf(
                ActionField("adattivi", "Obiettivi di cibo che salgono nei giorni di allenamento (si/no)", numeric = false),
                ActionField("kcal", "Calorie al giorno"), ActionField("proteine", "Proteine (g)"), ActionField("carboidrati", "Carboidrati (g)"),
                ActionField("grassi", "Grassi (g)"), ActionField("sonno_ore", "Sonno (ore)"), ActionField("acqua_ml", "Acqua (ml)"),
                ActionField("caffeina_max_mg", "Caffeina massima (mg)"), ActionField("peso_kg", "Peso obiettivo (kg)"),
                ActionField("carico_max_aumento_pct", "Avviso carico (% di aumento, 0 = off)"),
            ),
            onlyPresent = true,
            summary = { f ->
                listOfNotNull(
                    num(f["adattivi"])?.let { "obiettivi adattivi: $it" }, num(f["kcal"])?.let { "$it kcal" }, num(f["proteine"])?.let { "P $it g" }, num(f["carboidrati"])?.let { "C $it g" },
                    num(f["grassi"])?.let { "G $it g" }, num(f["sonno_ore"])?.let { "sonno $it h" }, num(f["acqua_ml"])?.let { "acqua $it ml" },
                    num(f["caffeina_max_mg"])?.let { "caffeina max $it mg" }, num(f["peso_kg"])?.let { "peso $it kg" },
                    num(f["carico_max_aumento_pct"])?.let { "avviso carico +$it%" },
                ).joinToString(" · ")
            },
            doneText = "Obiettivi aggiornati ✓",
        ),
        ActionSpec(
            "PROFILO", "Profilo", "Applica",
            listOf(ActionField("eta", "Età"), ActionField("fc_max", "Frequenza cardiaca massima (bpm)")), onlyPresent = true,
            summary = { f -> listOfNotNull(num(f["eta"])?.let { "età $it" }, num(f["fc_max"])?.let { "FC max $it bpm" }).joinToString(" · ") },
            doneText = "Profilo aggiornato ✓",
        ),
        ActionSpec(
            "VALUTAZIONE_ALLENAMENTO", "Voto all'allenamento", "Salva voto",
            listOf(ActionField("id", "id", numeric = false, hidden = true), ActionField("voto", "Voto (1-5)"), ActionField("nota", "Nota", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Fatica ${f["voto"] ?: "?"}/5" + (num(f["nota"])?.let { " · $it" } ?: "") },
            doneText = "Voto salvato ✓",
        ),
        ActionSpec(
            "ALLENAMENTO_DOPPIONE", "Allenamento doppio", "Tieni questo",
            listOf(ActionField("tieni", "id da tenere", numeric = false, hidden = true), ActionField("scarta", "id da nascondere", numeric = false, hidden = true)),
            onlyPresent = true,
            summary = { _ -> "Tieni una sola sessione e nascondi l'altra" },
            doneText = "Doppione nascosto ✓",
        ),
        ActionSpec(
            "SONNO_PAUSA", "Pausa nel sonno", "Conferma",
            listOf(ActionField("id", "id della pausa", numeric = false, hidden = true), ActionField("risposta", "veglia o separati", numeric = false)),
            onlyPresent = true,
            summary = { f -> if (f["risposta"]?.startsWith("separ") == true) "Due riposi separati" else "Era una veglia" },
            doneText = "Sonno aggiornato ✓",
        ),
        ActionSpec(
            "GOOGLE_HEALTH", "Google Health", "Conferma",
            listOf(ActionField("azione", "aggiorna o scollega", numeric = false)), onlyPresent = false,
            summary = { f -> if (f["azione"]?.startsWith("scolleg") == true) "Scollega Google Health" else "Rileggi il sonno da Google Health" },
            doneText = "Fatto ✓",
        ),
        ActionSpec(
            "SVEGLIA", "Orario di sveglia", "Imposta",
            listOf(ActionField("quando", "Quando (domani, lun,mar, feriali, weekend, tutti)", numeric = false), ActionField("ora", "Ora", numeric = false, time = true, choices = listOf("salta", "normale"))),
            onlyPresent = false,
            summary = { f ->
                val whenText = f["quando"]?.lowercase().orEmpty()
                val time = f["ora"]?.lowercase().orEmpty()
                val day = when (whenText) { "domani", "oggi" -> "Solo ${whenText}"; "tutti" -> "Ogni giorno"; "feriali" -> "Da lunedì a venerdì"; "weekend" -> "Sabato e domenica"; else -> "Ogni $whenText" }
                day + ": " + when {
                    time.startsWith("salt") || time == "nessuna" -> "nessun orario"
                    time.startsWith("norm") -> "torna la programmazione"
                    else -> "sveglia alle $time"
                } + "\nNon suona nulla: serve a calcolare quando andare a letto."
            },
            doneText = "Orario aggiornato ✓",
        ),
        ActionSpec(
            "PUNTEGGIO_GOOGLE", "Punteggio di Google", "Annota",
            listOf(ActionField("punti", "punti (0-100)", numeric = true)), onlyPresent = false,
            summary = { f -> "Google Health: ${f["punti"] ?: "?"} punti" },
            doneText = "Annotato ✓",
        ),
        ActionSpec(
            "REGISTRA_ALLENAMENTO", "Registra allenamento", "Registra",
            listOf(
                ActionField("titolo", "Nome", numeric = false), ActionField("tipo", "Sport", numeric = false),
                ActionField("data", "Data (AAAA-MM-GG)", numeric = false), ActionField("ora", "Inizio", numeric = false, time = true),
                ActionField("minuti", "Durata (minuti)"),
            ),
            onlyPresent = false,
            summary = { f -> listOfNotNull(f["titolo"] ?: f["tipo"], num(f["data"]), num(f["ora"]), num(f["minuti"])?.let { "$it min" }).joinToString(" · ") },
            doneText = "Allenamento registrato su Health Connect ✓",
        ),
        ActionSpec(
            "HEVY_SINCRONIZZA", "Aggiorna Hevy", "Aggiorna",
            emptyList(),
            onlyPresent = false,
            summary = { _ -> "Scarica gli ultimi allenamenti di pesi da Hevy" },
            doneText = "Aggiornamento di Hevy avviato ✓",
        ),
        ActionSpec(
            "COPIA_STORICO_HC", "Copia lo storico su Health Connect", "Copia",
            emptyList(),
            onlyPresent = false,
            summary = { _ -> "Peso, acqua e pasti già salvati in Pulse (solo i tipi con l'interruttore acceso)" },
            doneText = "Copia avviata ✓",
        ),
        ActionSpec(
            "ALLENAMENTO_RINOMINA", "Rinomina allenamento", "Rinomina",
            listOf(ActionField("id", "id", hidden = true), ActionField("titolo", "Nuovo nome", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Nuovo nome: ${f["titolo"] ?: "?"}" },
            doneText = "Allenamento rinominato ✓",
        ),
        ActionSpec(
            "ALLENAMENTO_ELIMINA", "Elimina allenamento registrato", "Elimina",
            listOf(ActionField("id", "id", hidden = true), ActionField("titolo", "Titolo", numeric = false, hidden = true)),
            onlyPresent = true, destructive = true,
            summary = { f -> (f["titolo"] ?: "Allenamento") + " · viene tolto anche da Health Connect" },
            doneText = "Allenamento eliminato ✓",
        ),
        ActionSpec(
            "FEEDBACK_SALTA", "Salta una domanda di feedback", "Salta",
            listOf(ActionField("id", "id", numeric = false, hidden = true)), onlyPresent = true,
            summary = { _ -> "La domanda esce dalla coda" },
            doneText = "Domanda saltata ✓",
        ),
        ActionSpec(
            "FEEDBACK_RISPOSTA", "Rispondi a una domanda di feedback", "Salva risposta",
            listOf(ActionField("id", "id", numeric = false, hidden = true), ActionField("voto", "Voto (1-5, per il dolore muscolare 0-5)"), ActionField("nota", "Nota", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Voto ${f["voto"] ?: "?"}" + (num(f["nota"])?.let { " · $it" } ?: "") },
            doneText = "Risposta salvata ✓",
        ),
        ActionSpec(
            "DIARIO_GIORNATA", "Giornata di diario", "Applica",
            listOf(ActionField("data", "Data (AAAA-MM-GG)", numeric = false), ActionField("stato", "Stato (completa, incompleta o automatica)", numeric = false)),
            onlyPresent = true,
            summary = { f -> "${f["data"] ?: "Oggi"}: " + when (f["stato"]?.lowercase()) { "completa" -> "giornata completa"; "incompleta" -> "giornata incompleta, non conta per il fabbisogno"; else -> "decide il calcolo" } },
            doneText = "Diario aggiornato ✓",
        ),
        ActionSpec(
            "TDEE_AGGIORNA", "Aggiorna il fabbisogno", "Applica", emptyList(), onlyPresent = true,
            summary = { "Cambia obiettivo di calorie e fabbisogno di riferimento di un piccolo passo (al massimo 100 kcal), calcolato sui tuoi dati di peso e diario" },
            doneText = "Obiettivo aggiornato ✓",
        ),
        ActionSpec(
            "CALIBRAZIONE_CATEGORIE", "Calibrazione personale (V2)", "Applica",
            listOf(ActionField("attiva", "Attiva (si/no)", numeric = false)), onlyPresent = true,
            summary = { f -> if (f["attiva"]?.lowercase() in listOf("si", "sì", "true")) "Sforzo e Recupero usano la correzione per categoria (pesi, cardio, altri sport)" else "Sforzo e Recupero tornano grezzi (scala standard, senza calibrazione)" },
            doneText = "Impostazione cambiata ✓",
        ),
        ActionSpec(
            "CALIBRAZIONE_AZZERA", "Azzera una categoria della calibrazione", "Azzera",
            listOf(ActionField("categoria", "Categoria (PESI, CARDIO, ALTRO, RECUPERO)", numeric = false)), onlyPresent = true, destructive = true,
            summary = { f -> "I voti già dati a «${f["categoria"] ?: "?"}» smettono di contare (restano salvati)" },
            doneText = "Categoria azzerata ✓",
        ),
        ActionSpec(
            "VALUTAZIONE_MATTINA", "Come ti senti", "Salva voto",
            listOf(ActionField("voto", "Voto (1-5)"), ActionField("nota", "Nota", numeric = false)), onlyPresent = false,
            summary = { f -> "Mattina ${f["voto"] ?: "?"}/5" + (num(f["nota"])?.let { " · $it" } ?: "") },
            doneText = "Voto salvato ✓",
        ),
        ActionSpec(
            "MUSCOLI_ALLENAMENTO", "Muscoli affaticati", "Salva",
            listOf(ActionField("id", "Allenamento (id)", numeric = false), ActionField("gruppi", "Gruppi (Gambe, Petto, Schiena, Spalle, Braccia, Addominali, Glutei, Tutto il corpo, Nessuno)", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Muscoli: " + (num(f["gruppi"]) ?: "?") },
            doneText = "Salvato ✓",
        ),
        ActionSpec(
            "NOTIFICHE", "Notifiche", "Applica",
            listOf(
                ActionField("allenamenti", "Dopo l'allenamento (si/no)", numeric = false), ActionField("mattina", "Domanda del mattino (si/no)", numeric = false),
                ActionField("ora_mattina", "Ora domanda mattino", numeric = false, time = true),
                ActionField("silenzio_da", "Silenzio da", numeric = false, time = true), ActionField("silenzio_a", "Silenzio fino a", numeric = false, time = true),
                ActionField("sprono", "Spinta ad allenarti (si/no)", numeric = false),
                ActionField("dolore_muscolare", "Dolore muscolare mattina e sera (si/no)", numeric = false),
                ActionField("riepilogo", "Riepilogo settimanale della domenica (si/no)", numeric = false),
                ActionField("consiglio", "Consiglio per oggi al mattino (si/no)", numeric = false),
                ActionField("letto", "Promemoria della sera per andare a letto (si/no)", numeric = false),
                ActionField("ora_riepilogo", "Ora del riepilogo", numeric = false, time = true), ActionField("malattia", "Avviso al mattino se più segnali escono dalla tua norma (si/no)", numeric = false),
                ActionField("diario", "Promemoria del diario del dolore (si/no)", numeric = false), ActionField("ora_diario", "Ora del diario", numeric = false, time = true),
                ActionField("verifica", "Verifica a fine periodo dei malanni (si/no)", numeric = false), ActionField("ore_verifica", "Ogni quante ore si ripete la verifica (1-12)"),
                ActionField("recupero_dopo", "Consiglio di recupero subito dopo l'allenamento (si/no)", numeric = false),
                ActionField("recupero_sera", "Consiglio di recupero la sera (si/no)", numeric = false), ActionField("ora_recupero", "Ora del consiglio serale", numeric = false, time = true),
            ),
            onlyPresent = true,
            summary = { f ->
                listOfNotNull(
                    num(f["allenamenti"])?.let { "dopo allenamento: $it" }, num(f["mattina"])?.let { "mattina: $it" },
                    num(f["ora_mattina"])?.let { "domanda alle $it" },
                    num(f["sprono"])?.let { "spinta ad allenarti: $it" },
                    num(f["riepilogo"])?.let { "riepilogo settimanale: $it" },
                    num(f["consiglio"])?.let { "consiglio per oggi: $it" },
                    num(f["letto"])?.let { "promemoria a letto: $it" },
                    num(f["ora_riepilogo"])?.let { "riepilogo alle $it" },
                    num(f["diario"])?.let { "diario del dolore: $it" }, num(f["ora_diario"])?.let { "diario alle $it" },
                    num(f["recupero_dopo"])?.let { "recupero dopo allenamento: $it" },
                    num(f["recupero_sera"])?.let { "recupero la sera: $it" }, num(f["ora_recupero"])?.let { "recupero serale alle $it" },
                    num(f["verifica"])?.let { "verifica malanni: $it" }, num(f["ore_verifica"])?.let { "verifica ogni $it h" },
                    if (num(f["silenzio_da"]) != null || num(f["silenzio_a"]) != null) "silenzio ${f["silenzio_da"] ?: "…"}–${f["silenzio_a"] ?: "…"}" else null,
                ).joinToString(" · ")
            },
            doneText = "Notifiche aggiornate ✓",
        ),
        ActionSpec(
            "MODELLI", "Modelli del Coach", "Applica",
            listOf(
                ActionField("selettore", "Livello della chat (veloce, normale, pro)", numeric = false),
                ActionField("suggerimento", "Suggerisci il livello Normale (si/no)", numeric = false),
                ActionField("ordine", "Ordine (id separati da virgola)", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> listOfNotNull(f["selettore"]?.let { "livello: $it" }, f["suggerimento"]?.let { "suggerimento: $it" }, f["ordine"]?.let { "ordine: $it" }).joinToString(" · ") },
            doneText = "Modelli aggiornati ✓",
        ),
        ActionSpec(
            "LIMITI_MODELLO", "Limiti di un modello", "Applica",
            listOf(
                ActionField("modello", "Modello (id)", numeric = false), ActionField("livello", "Livello (veloce, normale, pro)", numeric = false), ActionField("minuto", "Richieste al minuto"),
                ActionField("token", "Token al minuto"), ActionField("giorno", "Richieste al giorno"),
            ),
            onlyPresent = true,
            summary = { f -> "${f["modello"] ?: "?"}: " + listOfNotNull(f["livello"]?.let { "livello $it" }, f["minuto"]?.let { "$it/min" }, f["token"]?.let { "$it token/min" }, f["giorno"]?.let { "$it/giorno" }).joinToString(" · ") },
            doneText = "Limiti aggiornati ✓",
        ),
        ActionSpec(
            "CHI_SEI", "Chi sei", "Applica",
            listOf(
                ActionField("azione", "Azione (aggiungi, modifica, rimuovi)", numeric = false),
                ActionField("categoria", "Categoria (sport, mezzi, quando, lavoro, impegni)", numeric = false),
                ActionField("testo", "Testo", numeric = false),
                ActionField("id", "Id", hidden = true),
                ActionField("annulla", "Annulla", numeric = false, hidden = true),
                ActionField("stato", "Stato", numeric = false, hidden = true),
            ),
            onlyPresent = true,
            auto = true,
            summary = { f ->
                val cat = WhoCats.resolve(f["categoria"])?.let { WhoCats.title(it) }
                when (f["azione"]?.lowercase()) {
                    "rimuovi" -> "Tolto da Chi sei" + (f["testo"]?.let { ": $it" } ?: "")
                    "modifica" -> "Aggiornato in Chi sei: ${f["testo"] ?: ""}"
                    else -> "Aggiunto a Chi sei" + (cat?.let { " · $it" } ?: "") + (f["testo"]?.let { ": $it" } ?: "")
                }
            },
            doneText = "Salvato ✓",
        ),
        ActionSpec(
            "STILE", "Durezza del Coach", "Applica",
            listOf(ActionField("durezza", "Durezza (0 Dolce - 100 Spietato)")),
            onlyPresent = true,
            summary = { f -> f["durezza"]?.toDoubleOrNull()?.toInt()?.let { "Durezza $it · ${CoachStyle.name(it)}" } ?: "Durezza" },
            doneText = "Tono aggiornato ✓",
        ),
        ActionSpec(
            "STORICO", "Importa lo storico", "Importa",
            listOf(ActionField("giorni", "Giorni da importare (30, 60, 90, 180, 365, 730, 1825 oppure tutto)", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Importa " + (f["giorni"]?.trim()?.lowercase()?.let { if (it == "tutto") "tutto lo storico" else "gli ultimi $it giorni" } ?: "lo storico") },
            doneText = "Importazione avviata ✓",
        ),
        ActionSpec(
            "CHAT", "Conversazione", "Applica",
            listOf(ActionField("azione", "Azione (nuova, rinomina, apri)", numeric = false), ActionField("titolo", "Titolo", numeric = false)),
            onlyPresent = true,
            summary = { f -> when (f["azione"]?.lowercase()) { "rinomina" -> "Rinomina: ${f["titolo"] ?: "?"}"; "apri" -> "Apri la cronologia delle chat"; else -> "Nuova chat" } },
            doneText = "Fatto ✓",
        ),
        ActionSpec(
            "ROUTINE_HEVY", "Routine in Hevy", "Crea in Hevy",
            listOf(
                ActionField("titolo", "Nome della routine", numeric = false),
                ActionField("esercizi", "Esercizi: \"Nome serie×ripetizioni @ kg\" separati da punto e virgola", numeric = false),
                ActionField("note", "Note (facoltative)", numeric = false),
            ),
            onlyPresent = false,
            summary = { f -> (f["titolo"] ?: "Routine") + "\n" + HevyRoutine.parse(f["esercizi"].orEmpty()).size.let { if (it == 1) "1 esercizio" else "$it esercizi" } },
            doneText = "Routine creata ✓",
        ),
        ActionSpec(
            "CALENDARIO_ALLENAMENTI", "Allenamenti dal calendario", "Applica",
            listOf(
                ActionField("auto", "Registra da solo gli allenamenti del calendario (si/no)", numeric = false),
                ActionField("parole", "Parole chiave nel titolo, separate da virgola (vuoto = elenco di base)", numeric = false),
                ActionField("escludi", "Parole da non registrare mai, separate da virgola (vuoto = nessuna)", numeric = false),
            ),
            onlyPresent = true,
            summary = { f ->
                listOfNotNull(
                    num(f["auto"])?.let { "registrazione automatica: $it" },
                    num(f["parole"])?.let { "parole: $it" },
                    num(f["escludi"])?.let { "da non registrare: $it" },
                ).joinToString(" · ")
            },
            doneText = "Impostazioni del calendario aggiornate ✓",
        ),
        ActionSpec(
            "REPORT_MESE", "Report mensile", "Crea",
            listOf(ActionField("mese", "Mese (scorso, corrente)", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Crea il PDF del mese " + (if (f["mese"]?.lowercase()?.startsWith("corr") == true) "corrente" else "scorso") },
            doneText = "Report in preparazione ✓",
        ),
        ActionSpec(
            "BACKUP", "Backup dei dati", "Continua",
            listOf(ActionField("azione", "Azione (esporta, ripristina)", numeric = false)),
            onlyPresent = false,
            summary = { f -> if (f["azione"]?.lowercase() == "ripristina") "Ripristina i dati da un file di backup (sostituisce quelli attuali)" else "Salva tutti i dati in un file di backup (senza chiavi API)" },
            doneText = "Scegli il file ✓",
        ),
        ActionSpec(
            "VERIFICA_MODELLI", "Verifica modelli", "Verifica",
            emptyList(), onlyPresent = false,
            summary = { "Controlla che i modelli dell'elenco siano ancora disponibili (nessuna quota usata)" },
            doneText = "Verifica avviata ✓",
        ),
        ActionSpec(
            "CALENDARI", "Calendari da leggere", "Applica",
            listOf(ActionField("leggi", "Calendari (nomi separati da virgola, oppure \"tutti\")", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Leggi: ${f["leggi"] ?: "?"}" },
            doneText = "Calendari aggiornati ✓",
        ),
        ActionSpec(
            "MONITOR_RIQUADRI", "Riquadri del Monitor della salute", "Applica",
            listOf(ActionField("riquadri", "Riquadri nell'ordine voluto (Respirazione, FC a riposo, HRV, SpO2, Temperatura, Sonno), \"tutti\" oppure \"nessuno\"", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Monitor: ${f["riquadri"] ?: "?"}" },
            doneText = "Monitor aggiornato ✓",
        ),
        ActionSpec(
            "CALENDARI_WIDGET", "Calendari nei widget", "Applica",
            listOf(ActionField("mostra", "Calendari (nomi separati da virgola, \"tutti\" oppure \"nessuno\")", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Widget, mostra: ${f["mostra"] ?: "?"}" },
            doneText = "Calendari dei widget aggiornati ✓",
        ),
        ActionSpec(
            "CALENDARIO_SCRITTURA", "Calendario dove scrivere", "Applica",
            listOf(ActionField("scrivi", "Calendario (nome, oppure \"nessuno\")", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Scrivi in: ${f["scrivi"] ?: "?"}" },
            doneText = "Calendario scelto ✓",
        ),
        ActionSpec(
            "APRI_SALUTE", "Scheda Salute", "Apri",
            listOf(ActionField("sezione", "Sezione (sonno, malanni, recupero)", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Apri Salute: ${f["sezione"] ?: "malanni"}" },
            doneText = "Salute aperta ✓",
        ),
        ActionSpec(
            "MALANNO_AGGIUNGI", "Nuovo malanno", "Aggiungi",
            listOf(
                ActionField("tipo", "Tipo (infortunio, malessere, altro)", numeric = false), ActionField("titolo", "Nome", numeric = false),
                ActionField("zone", "Zone (separate da virgola)", numeric = false), ActionField("lato", "Lato (sinistro, destro, bilaterale)", numeric = false),
                ActionField("gravita", "Gravità da 1 a 5"), ActionField("giorni", "Durata in giorni"),
                ActionField("inizio", "Inizio (AAAA-MM-GG)", numeric = false), ActionField("note", "Note", numeric = false),
            ),
            onlyPresent = false,
            summary = { f ->
                listOfNotNull(f["titolo"], f["tipo"], num(f["gravita"])?.let { "gravità $it/5" }, num(f["giorni"])?.let { "$it giorni" }, num(f["zone"])).joinToString(" · ")
            },
            doneText = "Malanno aggiunto ✓",
        ),
        ActionSpec(
            "MALANNO_MODIFICA", "Modifica malanno", "Salva",
            listOf(
                ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("titolo", "Nuovo nome", numeric = false),
                ActionField("tipo", "Tipo", numeric = false), ActionField("zone", "Zone", numeric = false), ActionField("lato", "Lato", numeric = false),
                ActionField("gravita", "Gravità da 1 a 5"), ActionField("giorni", "Durata in giorni"),
                ActionField("inizio", "Inizio (AAAA-MM-GG)", numeric = false), ActionField("note", "Note", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> "Modifica ${f["malanno"] ?: "?"}: " + listOfNotNull(num(f["titolo"]), num(f["gravita"])?.let { "gravità $it/5" }, num(f["giorni"])?.let { "$it giorni" }, num(f["zone"])).joinToString(" · ") },
            doneText = "Malanno modificato ✓",
        ),
        ActionSpec(
            "MALANNO_ELIMINA", "Elimina malanno", "Elimina",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false)),
            onlyPresent = false, destructive = true,
            summary = { f -> "Elimina ${f["malanno"] ?: "?"} e il suo diario" },
            doneText = "Malanno eliminato ✓",
        ),
        ActionSpec(
            "MALANNO_CHIUDI", "Malanno guarito", "Conferma guarigione",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("data", "Guarito il (aaaa-mm-gg, vuoto = oggi)", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Segna come concluso: ${f["malanno"] ?: "?"}" + (f["data"]?.takeIf { it.isNotBlank() }?.let { " · guarito il $it" }.orEmpty()) },
            doneText = "Malanno concluso ✓",
        ),
        ActionSpec(
            "MALANNO_RIAPRI", "Ricaduta", "Riapri",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("giorni", "Giorni da oggi")),
            onlyPresent = false,
            summary = { f -> "Riapri ${f["malanno"] ?: "?"} per ${f["giorni"] ?: "7"} giorni" },
            doneText = "Malanno riaperto ✓",
        ),
        ActionSpec(
            "MALANNO_ESTENDI", "Allunga il periodo", "Allunga",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("giorni", "Giorni in più")),
            onlyPresent = false,
            summary = { f -> "Allunga ${f["malanno"] ?: "?"} di ${f["giorni"] ?: "3"} giorni" },
            doneText = "Periodo allungato ✓",
        ),
        ActionSpec(
            "RECUPERO_AGGIUNGI", "Sessione di recupero", "Registra",
            listOf(
                ActionField("tipo", "Tipo", numeric = false), ActionField("minuti", "Minuti"), ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false),
                ActionField("ora", "Ora", numeric = false, time = true), ActionField("zone", "Zone", numeric = false), ActionField("note", "Note", numeric = false),
            ),
            onlyPresent = false,
            summary = { f -> "${f["tipo"] ?: "Recupero"}, ${f["minuti"] ?: "?"} min" + (f["data"]?.let { " il $it" } ?: "") },
            doneText = "Sessione registrata ✓",
        ),
        ActionSpec(
            "RECUPERO_MODIFICA", "Correggi una sessione", "Correggi",
            listOf(
                ActionField("id", "Numero sessione"), ActionField("tipo", "Tipo", numeric = false), ActionField("minuti", "Minuti"),
                ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false), ActionField("ora", "Ora", numeric = false, time = true),
                ActionField("zone", "Zone", numeric = false), ActionField("note", "Note", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> "Correggi la sessione ${f["id"] ?: "?"}" },
            doneText = "Sessione corretta ✓",
        ),
        ActionSpec(
            "RECUPERO_GUIDATO", "Sessione guidata", "Avvia il timer",
            listOf(ActionField("tipo", "Tipo", numeric = false), ActionField("passi", "Passi (nome e secondi, separati da ;)", numeric = false), ActionField("minuti", "Minuti (se un solo passo)")),
            onlyPresent = false,
            summary = { f -> "${f["tipo"] ?: "Recupero"}: ${f["passi"] ?: (f["minuti"] ?: "?") + " min"}" },
            doneText = "Timer avviato ✓",
        ),
        ActionSpec(
            "RECUPERO_ELIMINA", "Elimina una sessione", "Elimina",
            listOf(ActionField("id", "Numero sessione")),
            onlyPresent = false, destructive = true,
            summary = { f -> "Elimina la sessione ${f["id"] ?: "?"}" },
            doneText = "Sessione eliminata ✓",
        ),
        ActionSpec(
            "RECUPERI_PREFERITI", "Recuperi preferiti", "Salva",
            listOf(ActionField("tipi", "Tipi (separati da virgola)", numeric = false)),
            onlyPresent = false,
            summary = { f -> "Preferiti: ${f["tipi"] ?: "nessuno"}" },
            doneText = "Preferiti salvati ✓",
        ),
        ActionSpec(
            "MALANNO_STIMA", "Stima del coach", "Salva la stima",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("giorni", "Giorni stimati")),
            onlyPresent = false,
            summary = { f -> "Stima per ${f["malanno"] ?: "?"}: ${f["giorni"] ?: "?"} giorni (la tua durata non cambia)" },
            doneText = "Stima salvata ✓",
        ),
        ActionSpec(
            "MALANNO_DURATA", "Quale durata usare", "Conferma",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("scelta", "stima o scarta", numeric = false)),
            onlyPresent = false,
            summary = { f -> if (f["scelta"]?.lowercase() == "stima") "Usa la stima del coach per ${f["malanno"] ?: "?"}" else "Tieni la tua durata per ${f["malanno"] ?: "?"}" },
            doneText = "Durata aggiornata ✓",
        ),
        ActionSpec(
            "PRIVACY_SALUTE", "Privacy dei dati di salute", "Conferma",
            listOf(ActionField("condividi", "si o no", numeric = false)),
            onlyPresent = false,
            summary = { f -> if (f["condividi"]?.lowercase() == "no") "Il coach non vedrà più malanni e diario" else "Il coach potrà vedere malanni e diario" },
            doneText = "Privacy aggiornata ✓",
        ),
        ActionSpec(
            "DOLORE_AGGIUNGI", "Diario del dolore", "Aggiungi",
            listOf(
                ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("dolore", "Dolore da 1 a 5"),
                ActionField("nota", "Nota", numeric = false), ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false),
            ),
            onlyPresent = false,
            summary = { f -> "${f["malanno"] ?: "?"}: dolore ${f["dolore"] ?: "?"}/5" + (f["data"]?.let { " il $it" } ?: "") },
            doneText = "Dolore registrato ✓",
        ),
        ActionSpec(
            "DOLORE_MODIFICA", "Correggi il diario", "Correggi",
            listOf(
                ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false),
                ActionField("dolore", "Dolore da 1 a 5"), ActionField("nota", "Nota", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> "Correggi il diario di ${f["malanno"] ?: "?"}" + (f["data"]?.let { " del $it" } ?: "") + (f["dolore"]?.let { ": $it/5" } ?: "") },
            doneText = "Diario corretto ✓",
        ),
        ActionSpec(
            "DOLORE_ELIMINA", "Togli dal diario", "Elimina",
            listOf(ActionField("malanno", "Malanno (nome)", numeric = false), ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false)),
            onlyPresent = false, destructive = true,
            summary = { f -> "Elimina la voce di ${f["malanno"] ?: "?"}" + (f["data"]?.let { " del $it" } ?: "") },
            doneText = "Voce eliminata ✓",
        ),
        ActionSpec(
            "APRI_CALENDARIO", "Calendario allenamenti", "Apri",
            listOf(ActionField("mese", "Mese (AAAA-MM)", numeric = false), ActionField("giorno", "Giorno (AAAA-MM-GG)", numeric = false)),
            onlyPresent = true,
            summary = { f -> "Apri il calendario degli allenamenti" + (f["giorno"] ?: f["mese"])?.let { " ($it)" }.orEmpty() },
            doneText = "Calendario aperto ✓",
        ),
        ActionSpec(
            "APRI_STORICO", "Storico allenamenti", "Apri",
            listOf(
                ActionField("periodo", "Periodo (settimana, mese o anno)", numeric = false),
                ActionField("data", "Quando (AAAA-MM-GG, AAAA-MM o AAAA)", numeric = false),
                ActionField("filtro", "Filtro (tutti, palestra, altri sport)", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> "Apri lo storico degli allenamenti" + listOfNotNull(f["periodo"], f["data"], f["filtro"]).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" } },
            doneText = "Storico aperto ✓",
        ),
        ActionSpec(
            "APRI_STORICO_SONNO", "Storico del sonno", "Apri",
            listOf(
                ActionField("periodo", "Periodo (settimana, mese o anno)", numeric = false),
                ActionField("data", "Quando (AAAA-MM-GG, AAAA-MM o AAAA)", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> "Apri lo storico del sonno" + listOfNotNull(f["periodo"], f["data"]).joinToString(", ").let { if (it.isEmpty()) "" else " ($it)" } },
            doneText = "Storico aperto ✓",
        ),
        ActionSpec(
            "TIPO_ALLENAMENTO", "Tipo di allenamento", "Salva",
            listOf(
                ActionField("azione", "Azione (salva o elimina)", numeric = false), ActionField("nome", "Nome (es. Dr2)", numeric = false),
                ActionField("sport", "Sport (es. Basket)", numeric = false),
                ActionField("parole", "Parole nel titolo che lo richiamano (separate da virgola)", numeric = false), ActionField("colore", "Colore", numeric = false),
            ),
            onlyPresent = true,
            summary = { f ->
                if (f["azione"]?.lowercase() == "elimina") "Elimina il tipo: ${f["nome"] ?: "?"}"
                else listOfNotNull(f["sport"], f["nome"], num(f["parole"])?.let { "parole: $it" }, num(f["colore"])).joinToString(" · ")
            },
            doneText = "Tipo salvato ✓",
        ),
        ActionSpec(
            "ASSEGNA_TIPO", "Assegna un tipo", "Assegna",
            listOf(
                ActionField("tipo", "Tipo", numeric = false), ActionField("data", "Giorno (AAAA-MM-GG)", numeric = false),
                ActionField("titolo", "Parte del titolo (facoltativo)", numeric = false),
            ),
            onlyPresent = false,
            summary = { f -> "${f["tipo"] ?: "?"} agli allenamenti del ${f["data"] ?: "?"}" + (f["titolo"]?.let { " (titolo con “$it”)" } ?: "") },
            doneText = "Tipo assegnato ✓",
        ),
        ActionSpec(
            "FORMATO_ALLENAMENTO", "Formato di allenamento", "Salva",
            listOf(
                ActionField("azione", "Azione (salva o elimina)", numeric = false), ActionField("nome", "Nome", numeric = false),
                ActionField("parole", "Parole che lo richiamano (separate da virgola)", numeric = false), ActionField("minuti", "Durata (minuti)"),
                ActionField("promemoria", "Promemoria (minuti prima, 0 = nessuno)"), ActionField("colore", "Colore", numeric = false),
            ),
            onlyPresent = true,
            summary = { f ->
                if (f["azione"]?.lowercase() == "elimina") "Elimina: ${f["nome"] ?: "?"}"
                else listOfNotNull(f["nome"], num(f["minuti"])?.let { "$it min" }, num(f["promemoria"])?.let { if (it == "0") "senza promemoria" else "promemoria $it min" }, num(f["colore"])).joinToString(" · ")
            },
            doneText = "Formato salvato ✓",
        ),
        ActionSpec(
            "PIANO_SETTIMANA", "Allenamenti nel calendario", "Aggiungi al calendario",
            listOf(ActionField("eventi", "Allenamenti (AAAA-MM-GG HH:MM durata nome, separati da |)", numeric = false)),
            onlyPresent = false,
            summary = { f -> WeekPlan.summary(WeekPlan.parse(f["eventi"].orEmpty(), WorkoutFormats.live)).ifBlank { "Nessun allenamento valido" } },
            doneText = "Aggiunti al calendario ✓",
        ),
        ActionSpec(
            "EVENTO_MODIFICA", "Sposta allenamento", "Applica",
            listOf(
                ActionField("id", "id", hidden = true), ActionField("titolo", "Titolo", numeric = false), ActionField("data", "Data (AAAA-MM-GG)", numeric = false),
                ActionField("ora", "Ora", numeric = false, time = true), ActionField("minuti", "Durata (minuti)"),
            ),
            onlyPresent = true,
            summary = { f -> listOfNotNull(f["titolo"], num(f["data"]), num(f["ora"]), num(f["minuti"])?.let { "$it min" }).joinToString(" · ") },
            doneText = "Evento aggiornato ✓",
        ),
        ActionSpec(
            "EVENTO_ELIMINA", "Elimina allenamento", "Elimina",
            listOf(ActionField("id", "id", hidden = true), ActionField("titolo", "Titolo", numeric = false, hidden = true)),
            onlyPresent = true, destructive = true,
            summary = { f -> f["titolo"] ?: "Evento" },
            doneText = "Evento eliminato ✓",
        ),
        ActionSpec(
            "TEMA", "Aspetto", "Applica",
            listOf(
                ActionField("modo", "Tema (auto, chiaro, scuro)", numeric = false), ActionField("amoled", "Nero puro (si/no)", numeric = false),
                ActionField("colore", "Colore", numeric = false),
            ),
            onlyPresent = true,
            summary = { f -> listOfNotNull(num(f["modo"])?.let { "tema $it" }, num(f["amoled"])?.let { "nero puro: $it" }, num(f["colore"])?.let { "colore $it" }).joinToString(" · ") },
            doneText = "Aspetto aggiornato ✓",
        ),
    ).associateBy { it.tag }

    private val tagRegex = Regex("""\[\[\s*([A-Z_]+)\s*(\{.*?\})\s*\]\]""", setOf(RegexOption.DOT_MATCHES_ALL))

    /** Toglie dal testo i blocchi `[[TAG {json}]]` e li restituisce come azioni; i blocchi malformati o sconosciuti si ignorano. */
    fun parse(raw: String): Pair<String, List<CoachAction>> {
        val actions = mutableListOf<CoachAction>()
        val text = tagRegex.replace(raw) { m ->
            val tag = m.groupValues[1].uppercase()
            val spec = specs[tag]
            val parsed = if (spec == null) null else runCatching {
                val o = JSONObject(m.groupValues[2])
                val allowed = spec.fields.map { it.key }.toSet()
                val map = linkedMapOf<String, String>()
                for (k in o.keys()) {
                    if (k !in allowed) continue
                    val v = o.get(k)
                    map[k] = when (v) {
                        is Double -> if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString() else v.toString()
                        else -> v.toString().trim()
                    }
                }
                CoachAction(tag, map)
            }.getOrNull()
            if (parsed != null && (parsed.fields.isNotEmpty() || spec?.onlyPresent != true)) {
                actions += parsed
                ""
            } else {
                m.value
            }
        }
        return text.replace(Regex("\n{3,}"), "\n\n").trim() to actions
    }
}
