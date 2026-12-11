package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitsImportTest {
    private val models = listOf(
        ModelEntry("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite", ModelLimits(15, 250_000, 500), 0),
        ModelEntry("gemma-4-31b-it", "Gemma 4 31B", ModelLimits(30, 16_000, 14_400), 0),
    )

    @Test fun countReadsSuffixesAndThousands() {
        assertEquals(250_000, LimitsImport.count("250K"))
        assertEquals(1_500_000, LimitsImport.count("1,5M"))
        assertEquals(14_400, LimitsImport.count("14.400"))
        assertEquals(15, LimitsImport.count(15))
        assertEquals(0, LimitsImport.count("—"))
    }

    @Test fun parsesJsonAroundExtraText() {
        val r = LimitsImport.parse("""Ecco:
            [{"modello":"Gemini 3.5 Flash Lite","rpm":10,"tpm":"250K","rpd":20},{"modello":"Gemma 4 31B","rpm":30,"tpm":16000,"rpd":14400},{"modello":"Altro","rpm":1,"tpm":1,"rpd":1}]""", models)
        assertEquals(1, r.changes.size)
        assertEquals(ModelLimits(10, 250_000, 20), r.changes[0].new)
        assertEquals(listOf("Altro"), r.unknown)
    }

    @Test fun matchesByIdAndIgnoresGarbage() {
        val r = LimitsImport.parse("""[{"modello":"gemma-4-31b-it","rpm":5,"tpm":1000,"rpd":100}]""", models)
        assertEquals("gemma-4-31b-it", r.changes.single().modelId)
        assertTrue(LimitsImport.parse("nessun json", models).changes.isEmpty())
    }

    @Test fun modelCheckFlagsMissingIds() {
        val c = ModelChecker.compare(models, listOf("models/gemini-3.5-flash-lite"))
        assertTrue(c[0].available && !c[1].available)
    }
}
