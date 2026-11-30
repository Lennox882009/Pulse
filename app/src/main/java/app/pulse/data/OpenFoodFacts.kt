package app.pulse.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

/** Un prodotto con i valori per 100 g, come li dà Open Food Facts. */
data class FoodProduct(
    val code: String,
    val name: String,
    val kcal100: Double,
    val protein100: Double,
    val carbs100: Double,
    val fat100: Double,
) {
    fun forGrams(grams: Double): Portion {
        val f = grams / 100.0
        return Portion(
            (kcal100 * f).roundToInt(),
            (protein100 * f).roundToInt(),
            (carbs100 * f).roundToInt(),
            (fat100 * f).roundToInt(),
        )
    }
}

data class Portion(val kcal: Int, val protein: Int, val carbs: Int, val fat: Int)

/** Client minimale di Open Food Facts (database aperto, senza chiave). */
object OpenFoodFacts {
    private const val FIELDS = "code,product_name,brands,nutriments"

    /** Restituisce null se mancano il nome o le calorie: un prodotto senza dati non serve a nulla. */
    fun parseProduct(o: JSONObject): FoodProduct? {
        val n = o.optJSONObject("nutriments") ?: return null
        if (!n.has("energy-kcal_100g")) return null
        val title = o.optString("product_name").trim()
        if (title.isEmpty()) return null
        val brand = o.optString("brands").substringBefore(',').trim()
        return FoodProduct(
            code = o.optString("code"),
            name = if (brand.isEmpty() || title.contains(brand, ignoreCase = true)) title else "$title ($brand)",
            kcal100 = n.optDouble("energy-kcal_100g"),
            protein100 = n.optDouble("proteins_100g", 0.0),
            carbs100 = n.optDouble("carbohydrates_100g", 0.0),
            fat100 = n.optDouble("fat_100g", 0.0),
        )
    }

    suspend fun search(query: String): Result<List<FoodProduct>> = runCatching {
        val q = URLEncoder.encode(query.trim(), "UTF-8")
        val json = get("https://it.openfoodfacts.org/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=20&fields=$FIELDS")
        val arr = JSONObject(json).optJSONArray("products")
        if (arr == null) emptyList() else (0 until arr.length()).mapNotNull { parseProduct(arr.getJSONObject(it)) }
    }

    suspend fun byBarcode(code: String): Result<FoodProduct?> = runCatching {
        val json = get("https://world.openfoodfacts.org/api/v2/product/${code.filter(Char::isDigit)}.json?fields=$FIELDS")
        JSONObject(json).optJSONObject("product")?.let { parseProduct(it) }
    }

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15000
            conn.readTimeout = 25000
            conn.setRequestProperty("User-Agent", "Pulse/1.0 (app personale Android)")
            val code = conn.responseCode
            if (code == 404) return@withContext "{}"
            check(code in 200..299) { "Open Food Facts ha risposto $code" }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
