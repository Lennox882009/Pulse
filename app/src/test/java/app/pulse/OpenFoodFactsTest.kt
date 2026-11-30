package app.pulse

import app.pulse.data.OpenFoodFacts
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OpenFoodFactsTest {
    private val sample = """{"code":"123","product_name":"Biscotti","brands":"Mulino, Altro",
        "nutriments":{"energy-kcal_100g":450,"proteins_100g":7.5,"carbohydrates_100g":70,"fat_100g":15}}"""

    @Test
    fun parsesNameBrandAndValues() {
        val p = OpenFoodFacts.parseProduct(JSONObject(sample))
        assertNotNull(p)
        assertEquals("Biscotti (Mulino)", p!!.name)
        assertEquals(450.0, p.kcal100, 0.0)
    }

    @Test
    fun scalesByGrams() {
        val p = OpenFoodFacts.parseProduct(JSONObject(sample))!!
        val portion = p.forGrams(40.0)
        assertEquals(180, portion.kcal)
        assertEquals(3, portion.protein)
        assertEquals(28, portion.carbs)
        assertEquals(6, portion.fat)
    }

    @Test
    fun skipsProductsWithoutCaloriesOrName() {
        assertNull(OpenFoodFacts.parseProduct(JSONObject("""{"product_name":"X","nutriments":{}}""")))
        assertNull(OpenFoodFacts.parseProduct(JSONObject("""{"product_name":"","nutriments":{"energy-kcal_100g":10}}""")))
    }
}
