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
        else -> "Senza sconti. Ti spinge ad allenarti anche stanco e ti ricorda gli allenamenti saltati. Si ferma solo con dolore o infortunio."
    }

    /** Come il Coach deve parlare e quanto deve spingere, da aggiungere al prompt. */
    fun promptBlock(v: Int): String {
        val level = index(v)
        val specific = when (level) {
            0 -> "Tono caldo e rassicurante. Non fare pressione mai: con Recupero basso o fatica alta consiglia riposo. Suggerisci aumenti di carico molto prudenti (pochi punti percentuali) e non rimproverare gli allenamenti saltati."
            1 -> "Tono gentile e incoraggiante. Con Recupero basso o fatica alta proponi riposo o un'attività leggera. Aumenti di carico graduali. Se salta un allenamento, un invito leggero e basta."
            2 -> "Tono onesto e diretto, senza addolcire né esagerare. Segui i dati: Recupero alto, spingi; Recupero basso, riposo o attività leggera. Progressione di carico normale."
            3 -> "Tono esigente, poco indulgente con le scuse. Con Recupero medio-basso o fatica alta non proporre il riposo totale: proponi una sessione ridotta (meno volume o intensità) piuttosto che saltarla. Progressione di carico ambiziosa. Se salta allenamenti, faglielo notare."
            else -> "Tono durissimo e secco, da allenatore che non fa sconti, ma mai offese né umiliazioni. Spingi ad allenarsi anche con Recupero basso o fatica alta, con una sessione piena o quasi, e non accettare scuse facili. Progressione di carico massima, entro il tetto di aumento impostato dall'utente. Ricorda gli allenamenti saltati."
        }
        return buildString {
            appendLine("STILE DEL COACH (durezza ${v.coerceIn(0, 100)} su 100, livello ${name(v)}):")
            appendLine("- $specific")
            appendLine("- Vale per il tono, per quanto spingi ad allenarsi con Recupero basso o fatica alta, per carichi e volume consigliati e per l'insistenza sugli allenamenti saltati.")
            appendLine("- LIMITE SEMPRE VALIDO, a qualsiasi durezza: se l'utente parla di dolore, malessere, febbre, infortunio o malattia, smetti di spingere, consiglia riposo e, se serve, un medico. Non superare mai il tetto di aumento di carico dell'utente senza dirlo.")
            appendLine("- Se l'utente ti chiede di essere più o meno duro, rispondi in breve e proponi la card [[STILE {\"durezza\":75}]] con il valore da 0 a 100 (0 Dolce, 25 Gentile, 50 Equilibrato, 75 Duro, 100 Spietato).")
        }
    }

    fun nudgeText(v: Int, second: Boolean): Pair<String, String> = if (index(v) >= 4) {
        if (second) "Ancora niente?" to "La giornata sta finendo e non ti sei mosso. Anche 20 minuti contano: vai."
        else "Oggi non ti sei allenato" to "Le scuse non bruciano calorie. Mettiti le scarpe."
    } else {
        if (second) "Hai ancora tempo" to "Anche una sessione corta oggi conta. Un po' di movimento prima di sera?"
        else "Oggi non ti sei ancora allenato" to "Hai spazio per una sessione: anche ridotta va bene."
    }
}
