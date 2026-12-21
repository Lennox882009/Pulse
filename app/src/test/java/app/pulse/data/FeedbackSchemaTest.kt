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
        val f = File("schemas/app.pulse.data.PulseDatabase/12.json")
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

    @Test fun diaryFlagsTableMatchesRoom() {
        assertEquals(createSql(entity("diary_day_flags")), norm(DiarySql.FLAGS))
    }

    @Test fun dailySensorColumnsMatchRoom() {
        SensorSql.ADD_COLUMNS.forEach { sql ->
            val table = Regex("ALTER TABLE `(\\w+)`").find(sql)!!.groupValues[1]
            val create = createSql(entity(table))
            // «ALTER TABLE `daily_metrics` ADD COLUMN `x` REAL»: la colonna esiste in Room con lo stesso tipo e nulla
            val col = Regex("ADD COLUMN (`\\w+`) (\\w+)").find(sql)!!.groupValues
            assertTrue("Colonna ${col[1]} assente dallo schema: $create", Regex(Regex.escape(col[1]) + " " + col[2] + "(,|\\))").containsMatchIn(create))
        }
        assertEquals(4, SensorSql.ADD_COLUMNS.size)
    }

    @Test fun databaseVersionIsTwelve() {
        assertEquals(12, schema().getInt("version"))
    }

    @Test fun napColumnMatchesRoom() {
        val create = createSql(entity("daily_metrics"))
        assertTrue(create, create.contains("`napMin` INTEGER NOT NULL DEFAULT 0"))
        assertTrue(NapSql.ADD_COLUMN, NapSql.ADD_COLUMN.endsWith("`napMin` INTEGER NOT NULL DEFAULT 0"))
    }
}
