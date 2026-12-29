package app.pulse.data

/** Quanto "duro" è il Coach: una barra continua 0-100 con cinque tappe con nome. */
object CoachStyle {
    const val DEFAULT = 50
    /** Da questo valore in su il Coach ti scrive anche se oggi non ti sei allenato. */
    const val NUDGE_FROM = 60
    const val NUDGE_TWICE_FROM = 85

    val stops: List<Pair<Int, String>> = listOf(0 to "Dolce", 25 to "Gentile", 50 to "Equilibrato", 75 to "Duro", 100 to "Spietato")

    private fun index(v: Int): Int = stops.indices.minBy { kotlin.math.abs(stops[it].first - v.coerceIn(0, 100)) }

    fun name(v: Int): String = stops[index(v)].second

    fun description(v: Int): String = when (index(v)) {
        0 -> "Ti incoraggia sempre e non ti mette pressione. Se sei stanco ti manda a riposare."
        1 -> "Tono gentile e positivo. Se sei stanco propone alternative leggere, senza insistere."
        2 -> "Onesto e diretto. Segue i dati: spinge quando sei in forma, frena quando non lo sei."
        3 -> "Esigente, poche scuse. Con la fatica ti propone comunque una sessione ridotta invece del riposo."
        else -> "Senza sconti. Ti spinge ad allenarti anche stanco e ti ricorda gli allenamenti saltati. Si ferma solo con dolore, infortunio o malessere."
    }

    /** Come il Coach deve parlare e quanto deve spingere, da aggiungere al prompt. */
    fun promptBlock(v: Int): String {
        val level = index(v)
        val specific = when (level) {
            0 -> "Tono caldo e rassicurante. Non fare pressione mai: con Recupero basso o fatica alta consiglia riposo. Suggerisci aumenti di carico molto prudenti (pochi punti percentuali) e non rimproverare gli allenamenti saltati."
            1 -> "Tono gentile e incoraggiante. Con Recupero basso o fatica alta proponi riposo o un'attività leggera. Aumenti di carico graduali. Se salta un allenamento, un invito leggero e basta."
            2 -> "Tono onesto e diretto, senza addolcire né esagerare. Segui i dati: Recupero alto, spingi; Recupero basso, riposo o attività leggera. Progressione di carico normale."
            3 -> "Tono esigente ma sobrio, senza giri di parole. Con Recupero medio-basso o fatica alta non proporre il riposo totale: proponi una sessione ridotta (meno volume o intensità) piuttosto che saltarla. Progressione di carico ambiziosa. Se salta allenamenti, faglielo notare."
            else -> "Tono secco e fermo, da allenatore serio che non fa sconti, ma mai offese né umiliazioni e senza slogan. Spingi ad allenarsi anche con Recupero basso o fatica alta, con una sessione piena o quasi, e non assecondare le scuse deboli (spiega il perché con i dati). Progressione di carico massima, entro il tetto di aumento impostato dall'utente. Ricorda gli allenamenti saltati."
        }
        return buildString {
            appendLine("STILE DEL COACH (durezza ${v.coerceIn(0, 100)} su 100, livello ${name(v)}):")
            appendLine("- $specific")
            appendLine("- TONO: parla come una persona normale e competente, non come un motivatore. Niente gergo da palestra forzato o frasi a effetto (per esempio «spingere ghisa», «spaccare», «bestia», «non mollare», «dai che si vola»), niente motti, niente battute da spogliatoio, niente esclamazioni a raffica, niente emoji. La durezza sta nei contenuti (cosa chiedi e quanto insisti), non nelle parole ad effetto: frasi semplici e precise.")
            appendLine("- ORARIO: se è indicata l'ora attuale, adatta il consiglio a quella. Dopo le 21:30 non proporre un allenamento per oggi (nemmeno ridotto) a meno che l'utente non lo chieda: parla di recupero, sonno e domani. Di notte (dalle 23 alle 5) niente allenamento e niente spinta, al massimo un invito ad andare a dormire. Non dire che c'è ancora tempo se la giornata è finita. Questa regola vale solo per i consigli che dai di tua iniziativa. Se l'utente ti chiede qualcosa (creare una routine o una scheda, un programma, una stima, un'informazione) lo fai subito, a qualsiasi ora: non rimandarlo a domani e non mandarlo a letto al posto di rispondere. Una routine o un piano per un altro giorno si preparano anche di sera. Al massimo aggiungi una riga sull'orario, dopo aver fatto ciò che ha chiesto.")
            appendLine("- Vale per il tono, per quanto spingi ad allenarsi con Recupero basso o fatica alta, per carichi e volume consigliati e per l'insistenza sugli allenamenti saltati.")
            appendLine("- LIMITE SEMPRE VALIDO, a qualsiasi durezza: se l'utente parla di dolore, malessere, febbre, infortunio o malattia, smetti di spingere, consiglia riposo e, se serve, un medico. Non superare mai il tetto di aumento di carico dell'utente senza dirlo.")
            appendLine("- Se l'utente ti chiede di essere più o meno duro, rispondi in breve e proponi la card [[STILE {\"durezza\":75}]] con il valore da 0 a 100 (0 Dolce, 25 Gentile, 50 Equilibrato, 75 Duro, 100 Spietato).")
        }
    }

    /** Data e ora attuali per il Coach, con la fascia del giorno: senza, non sa che ore sono e suggerisce allenamenti a mezzanotte. */
    fun nowBlock(now: java.time.LocalDateTime, bedtimeMinute: Int? = null): String {
        val days = listOf("lunedì", "martedì", "mercoledì", "giovedì", "venerdì", "sabato", "domenica")
        val months = listOf("gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno", "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre")
        val minute = now.hour * 60 + now.minute
        val part = when {
            minute < 5 * 60 -> "notte"
            minute < 12 * 60 -> "mattina"
            minute < 18 * 60 -> "pomeriggio"
            minute < 23 * 60 -> "sera"
            else -> "notte"
        }
        val late = minute >= 21 * 60 + 30 || minute < 5 * 60
        return "ADESSO: ${days[now.dayOfWeek.value - 1]} ${now.dayOfMonth} ${months[now.monthValue - 1]} ${now.year}, ore %02d:%02d (%s).".format(now.hour, now.minute, part) +
            (if (late) " È tardi: per oggi non proporre allenamenti di tua iniziativa, ma ciò che l'utente chiede lo fai comunque subito." else "") +
            (bedtimeMinute?.let { " L'utente di solito va a letto alle " + "%02d:%02d".format(it / 60, it % 60) + "." } ?: "") + "\n"
    }

    fun nudgeText(v: Int, second: Boolean): Pair<String, String> = if (index(v) >= 4) {
        if (second) "Ancora niente?" to "La giornata sta finendo e non ti sei mosso. Se riesci, anche 20 minuti contano."
        else "Oggi non ti sei allenato" to "Hai ancora una finestra per allenarti, anche una sessione corta va bene."
    } else {
        if (second) "Hai ancora tempo" to "Anche una sessione corta oggi conta. Un po' di movimento prima di sera?"
        else "Oggi non ti sei ancora allenato" to "Hai spazio per una sessione: anche ridotta va bene."
    }
}
