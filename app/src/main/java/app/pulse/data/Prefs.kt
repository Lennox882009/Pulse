package app.pulse.data

import android.content.Context

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("pulse", Context.MODE_PRIVATE)

    var age: Int
        get() = sp.getInt("age", 30)
        set(v) = sp.edit().putInt("age", v).apply()

    var sleepTargetH: Float
        get() = sp.getFloat("sleepTargetH", 8f)
        set(v) = sp.edit().putFloat("sleepTargetH", v).apply()

    var kcalGoal: Int
        get() = sp.getInt("kcalGoal", 2200)
        set(v) = sp.edit().putInt("kcalGoal", v).apply()

    var proteinGoal: Int
        get() = sp.getInt("proteinGoal", 150)
        set(v) = sp.edit().putInt("proteinGoal", v).apply()

    var carbsGoal: Int
        get() = sp.getInt("carbsGoal", 250)
        set(v) = sp.edit().putInt("carbsGoal", v).apply()

    var fatGoal: Int
        get() = sp.getInt("fatGoal", 70)
        set(v) = sp.edit().putInt("fatGoal", v).apply()

    var calendarEnabled: Boolean
        get() = sp.getBoolean("calendarEnabled", false)
        set(v) = sp.edit().putBoolean("calendarEnabled", v).apply()

    var geminiKey: String
        get() = sp.getString("geminiKey", "") ?: ""
        set(v) = sp.edit().putString("geminiKey", v).apply()

    var geminiModel: String
        get() = sp.getString("geminiModel", "gemini-flash-latest") ?: "gemini-flash-latest"
        set(v) = sp.edit().putString("geminiModel", v).apply()

    val maxHr: Int get() = 220 - age
}
