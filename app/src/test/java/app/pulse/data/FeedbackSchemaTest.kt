package app.pulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Le migrazioni di Room sono scritte a mano: se differiscono dallo schema che Room si aspetta, l'app si blocca
 * all'avvio dopo l'aggiornamento. Qui si confronta l'SQL con lo schema esportato da Room durante la compilazione.
 */
class FeedbackSchemaTest {
    private fun schema(): JSONObject {
        val f = File("schemas/app.pulse.data.PulseDatabase/11.json")
        assertTrue("Schema di Room non trovato: ${f.absolutePath}", f.exists())
        return JSONObject(f.readText()).getJSONObject("database")
    }

    private fun norm(s: String) = s.replace(Regex("\\s+"), " ").trim()

    private fun entity(name: String): JSONObject {
        val arr = schema().getJSONArray("entities")
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getString("tableName") == name) return arr.getJSONObject(i)
        throw AssertionError("Tabella $name assente dallo schema")
    }

    private fun createSql(e: JSONObject) = norm(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))

    private fun indexSql(e: JSONObject, name: String): String {
        val arr = e.getJSONArray("indices")
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("name") == name) return norm(o.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
        }
        throw AssertionError("Indice $name assente dallo schema")
    }

    @Test fun feedbackItemsTableMatchesRoom() {
        val e = entity("feedback_items")
        assertEquals(createSql(e), norm(FeedbackSql.ITEMS))
        assertEquals(indexSql(e, "index_feedback_items_status_expiresAt"), norm(FeedbackSql.ITEMS_INDEX_STATUS))
        assertEquals(indexSql(e, "index_feedback_items_dedupeKey"), norm(FeedbackSql.ITEMS_INDEX_DEDUPE))
    }

    @Test fun feedbackBudgetTableMatchesRoom() {
        assertEquals(createSql(entity("feedback_daily_budget")), norm(FeedbackSql.BUDGET))
    }

    @Test fun databaseVersionIsEleven() {
        assertEquals(11, schema().getInt("version"))
    }
}
