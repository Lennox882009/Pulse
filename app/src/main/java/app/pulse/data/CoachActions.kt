package app.pulse.data

import org.json.JSONObject

/** Un pasto proposto dal coach: l'utente lo registra (anche dopo averlo corretto) con un tocco. */
data class MealProposal(
    val name: String,
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val saved: Boolean = false,
)

/**
 * Il coach propone azioni scrivendo nel testo un blocco come
 * `[[PASTO {"nome":"Pasta al pomodoro","kcal":420,"proteine":14,"carboidrati":86,"grassi":5}]]`.
 * Qui i blocchi vengono tolti dal testo e trasformati in card; un blocco malformato viene ignorato.
 */
object CoachActions {
    private val mealTag = Regex("""\[\[\s*PASTO\s*(\{.*?\})\s*\]\]""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun parse(raw: String): Pair<String, List<MealProposal>> {
        val meals = mutableListOf<MealProposal>()
        for (m in mealTag.findAll(raw)) {
            runCatching {
                val o = JSONObject(m.groupValues[1])
                meals += MealProposal(
                    name = o.optString("nome").trim().ifBlank { "Pasto" },
                    kcal = o.optDouble("kcal", 0.0).toInt().coerceAtLeast(0),
                    protein = o.optDouble("proteine", 0.0).toInt().coerceAtLeast(0),
                    carbs = o.optDouble("carboidrati", 0.0).toInt().coerceAtLeast(0),
                    fat = o.optDouble("grassi", 0.0).toInt().coerceAtLeast(0),
                )
            }
        }
        val text = mealTag.replace(raw, "").replace(Regex("\n{3,}"), "\n\n").trim()
        return text to meals
    }
}
