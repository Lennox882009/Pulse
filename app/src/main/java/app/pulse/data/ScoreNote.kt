package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId

/**
 * Il punteggio che Google Health ha dato a una notte, scritto a mano dall'utente, con accanto i dati che Pulse aveva
 * in quel momento. Serve solo a confrontare i due punteggi: non entra in nessun calcolo.
 */
data class ScoreNote(
    val date: LocalDate,
    val google: Int,
    val pulse: Int,
    val startMs: Long,
    val endMs: Long,
    val asleepMin: Int,
    val inBedMin: Int,
    val deepMin: Int,
    val remMin: Int,
    val awakeMin: Int,
    val brief: Int? = null,
    val briefSec: Int? = null,
    val fallMin: Int? = null,
) {
    /** Aggiunge i dati di Google Health arrivati dopo l'annotazione. */
    fun withGoogle(g: GoogleSleep?): ScoreNote =
        if (g == null) this
        else copy(
            brief = g.shortAwakenings ?: brief,
            briefSec = if (g.shortAwakenings != null) g.shortAwakeningSec else briefSec,
            fallMin = g.minutesToFallAsleep ?: fallMin,
        )

    private fun toJson(): JSONObject = JSONObject().put("d", date.toString()).put("g", google).put("p", pulse)
        .put("s", startMs).put("e", endMs).put("asleep", asleepMin).put("bed", inBedMin).put("deep", deepMin)
        .put("rem", remMin).put("awake", awakeMin).putOpt("brief", brief).putOpt("briefSec", briefSec).putOpt("fall", fallMin)

    companion object {
        fun parseScore(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it in 0..100 }

        fun of(google: Int, sleep: SleepSummary, night: GoogleSleep?, zone: ZoneId): ScoreNote = ScoreNote(
            sleep.end.atZone(zone).toLocalDate(), google, sleep.score, sleep.start.toEpochMilli(), sleep.end.toEpochMilli(),
            sleep.asleepMin, sleep.inBedMin, sleep.deepMin, sleep.remMin, sleep.awakeMin,
        ).withGoogle(night)

        /** Una notte, un solo voto: quello nuovo sostituisce il precedente. */
        fun put(list: List<ScoreNote>, note: ScoreNote): List<ScoreNote> = (list.filter { it.date != note.date } + note).sortedBy { it.date }

        fun encode(list: List<ScoreNote>): String = JSONArray().also { a -> list.forEach { a.put(it.toJson()) } }.toString()

        fun decode(s: String): List<ScoreNote> = runCatching {
            val a = JSONArray(s)
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                fun opt(key: String) = if (o.has(key)) o.getInt(key) else null
                ScoreNote(
                    LocalDate.parse(o.getString("d")), o.getInt("g"), o.getInt("p"), o.getLong("s"), o.getLong("e"),
                    o.getInt("asleep"), o.getInt("bed"), o.getInt("deep"), o.getInt("rem"), o.getInt("awake"),
                    opt("brief"), opt("briefSec"), opt("fall"),
                )
            }
        }.getOrDefault(emptyList())

        /**
         * Tabella da copiare e mandare: una riga per notte, campi vuoti se il dato manca.
         * [votes] è la risposta 1-5 a «Com'è stato il sonno?», per data di risveglio.
         * [sick] segna le notti dei giorni di malessere, da non usare per tarare il punteggio; [notes] è quello che
         * l'utente ha scritto sotto il voto, tutto su una riga e senza il separatore delle colonne.
         */
        fun table(
            list: List<ScoreNote>, votes: Map<LocalDate, Int> = emptyMap(), sick: SickDays = SickDays(),
            notes: Map<LocalDate, String> = emptyMap(),
        ): String =
            (listOf("data;google;pulse;dormito;a_letto;profondo;rem;sveglio;brevi_n;brevi_sec;addormentarsi;voto_sonno;malessere;nota_sonno") + list.map {
                listOf(it.date, it.google, it.pulse, it.asleepMin, it.inBedMin, it.deepMin, it.remMin, it.awakeMin, it.brief, it.briefSec, it.fallMin, votes[it.date], if (it.date in sick) "si" else null, notes[it.date]?.replace(';', ',')?.replace(Regex("\\s+"), " "))
                    .joinToString(";") { v -> v?.toString().orEmpty() }
            }).joinToString("\n")
    }
}
