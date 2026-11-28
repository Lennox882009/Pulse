package app.pulse.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class FoodEntry(
    val id: Long,
    val name: String,
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val time: Long,
)

/** Diario alimentare salvato in locale come file JSON. */
class NutritionStore(context: Context) {
    private val file = File(context.filesDir, "nutrition.json")

    fun all(): List<FoodEntry> = try {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            FoodEntry(
                id = o.getLong("id"),
                name = o.getString("name"),
                kcal = o.getInt("kcal"),
                protein = o.getInt("protein"),
                carbs = o.getInt("carbs"),
                fat = o.getInt("fat"),
                time = o.getLong("time"),
            )
        }
    } catch (e: Exception) {
        emptyList()
    }

    private fun save(list: List<FoodEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("kcal", e.kcal)
                    .put("protein", e.protein)
                    .put("carbs", e.carbs)
                    .put("fat", e.fat)
                    .put("time", e.time)
            )
        }
        file.writeText(arr.toString())
    }

    fun add(entry: FoodEntry): List<FoodEntry> {
        val list = all() + entry
        save(list)
        return list
    }

    fun remove(id: Long): List<FoodEntry> {
        val list = all().filter { it.id != id }
        save(list)
        return list
    }
}
