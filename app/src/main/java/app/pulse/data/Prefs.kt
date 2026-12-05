package app.pulse.data

import android.content.Context

class Prefs(context: Context) {
    private val appContext = context.applicationContext
    private val sp = appContext.getSharedPreferences("pulse", Context.MODE_PRIVATE)
    private val secureSp = appContext.getSharedPreferences("pulse_secure", Context.MODE_PRIVATE)
    private val apiKeyCipher = GeminiApiKeyCipher()

    var age: Int
        get() = sp.getInt("age", 30)
        set(v) = sp.edit().putInt("age", v).apply()

    var sleepTargetH: Float
        get() = sp.getFloat("sleepTargetH", 8f)
        set(v) = sp.edit().putFloat("sleepTargetH", v).apply()

    var waterGoalMl: Int
        get() = sp.getInt("waterGoalMl", 2500)
        set(v) = sp.edit().putInt("waterGoalMl", v).apply()

    var caffeineLimitMg: Int
        get() = sp.getInt("caffeineLimitMg", 400)
        set(v) = sp.edit().putInt("caffeineLimitMg", v).apply()

    /** Peso obiettivo in kg; 0 = nessun obiettivo. */
    var weightGoalKg: Float
        get() = sp.getFloat("weightGoalKg", 0f)
        set(v) = sp.edit().putFloat("weightGoalKg", v).apply()

    /** Avviso se il carico settimanale supera la media precedente di questa percentuale; 0 = nessun avviso. */
    var loadWarnPct: Int
        get() = sp.getInt("loadWarnPct", 50)
        set(v) = sp.edit().putInt("loadWarnPct", v.coerceIn(0, 300)).apply()

    var notifyWorkout: Boolean
        get() = sp.getBoolean("notifyWorkout", true)
        set(v) = sp.edit().putBoolean("notifyWorkout", v).apply()

    var notifyMorning: Boolean
        get() = sp.getBoolean("notifyMorning", true)
        set(v) = sp.edit().putBoolean("notifyMorning", v).apply()

    /** Orari in minuti dalla mezzanotte. */
    var morningMinute: Int
        get() = sp.getInt("morningMinute", 8 * 60)
        set(v) = sp.edit().putInt("morningMinute", v.coerceIn(0, 1439)).apply()

    var quietStartMinute: Int
        get() = sp.getInt("quietStartMinute", 23 * 60)
        set(v) = sp.edit().putInt("quietStartMinute", v.coerceIn(0, 1439)).apply()

    var quietEndMinute: Int
        get() = sp.getInt("quietEndMinute", 7 * 60)
        set(v) = sp.edit().putInt("quietEndMinute", v.coerceIn(0, 1439)).apply()

    var notifPermissionAsked: Boolean
        get() = sp.getBoolean("notifPermissionAsked", false)
        set(v) = sp.edit().putBoolean("notifPermissionAsked", v).apply()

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

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboardingDone", false)
        set(v) = sp.edit().putBoolean("onboardingDone", v).apply()

    /** "female", "male" oppure "unspecified". */
    var sex: String
        get() = sp.getString("sex", "unspecified") ?: "unspecified"
        set(v) = sp.edit().putString("sex", v).apply()

    /** 0 = non indicata. */
    var heightCm: Int
        get() = sp.getInt("heightCm", 0)
        set(v) = sp.edit().putInt("heightCm", v).apply()

    /** 0 = non indicato. */
    var weightKg: Float
        get() = sp.getFloat("weightKg", 0f)
        set(v) = sp.edit().putFloat("weightKg", v).apply()

    /** "health", "performance", "lose" oppure "gain". */
    var goal: String
        get() = sp.getString("goal", "health") ?: "health"
        set(v) = sp.edit().putString("goal", v).apply()

    /** Quanti giorni di storico importare da Health Connect. */
    var historyImportDays: Int
        get() = sp.getInt("historyImportDays", 90)
        set(v) = sp.edit().putInt("historyImportDays", v).apply()

    /** Giorno più vecchio già importato (l'importazione procede dal più recente al più vecchio). */
    var historyOldestDone: String?
        get() = sp.getString("historyOldestDone", null)
        set(v) = sp.edit().apply { if (v == null) remove("historyOldestDone") else putString("historyOldestDone", v) }.apply()

    /** "auto", "dark", "amoled", "light" oppure "dynamic". */
    var themeMode: String
        get() = when (val v = sp.getString("themeMode", "auto") ?: "auto") {
            "auto", "light", "dark" -> v
            "amoled" -> "dark"
            else -> "auto"
        }
        set(v) = sp.edit().putString("themeMode", v).apply()

    /** Nero puro nel modo scuro. Chi usava il vecchio tema "amoled" lo ritrova attivo. */
    var amoled: Boolean
        get() = sp.getBoolean("amoled", sp.getString("themeMode", "auto") == "amoled")
        set(v) = sp.edit().putBoolean("amoled", v).apply()

    /** Colore del tema (vedi Accents). */
    var accentKey: String
        get() = sp.getString("accentKey", "indigo") ?: "indigo"
        set(v) = sp.edit().putString("accentKey", v).apply()

    var calendarEnabled: Boolean
        get() = sp.getBoolean("calendarEnabled", false)
        set(v) = sp.edit().putBoolean("calendarEnabled", v).apply()

    var geminiKey: String
        get() = readGeminiKey()
        set(v) {
            setGeminiKey(v)
        }

    var geminiModel: String
        get() = sp.getString("geminiModel", "gemini-3.5-flash-lite") ?: "gemini-3.5-flash-lite"
        set(v) = sp.edit().putString("geminiModel", v).apply()

    private fun readGeminiKey(): String {
        val encrypted = secureSp.getString(ENCRYPTED_API_KEY, null)
        if (!encrypted.isNullOrBlank()) {
            val plaintext = runCatching { apiKeyCipher.decrypt(encrypted) }.getOrDefault("")
            if (plaintext.isNotEmpty()) sp.edit().remove(LEGACY_API_KEY).commit()
            return plaintext
        }

        // Upgrade path: encrypt the old SharedPreferences value before removing it.
        val legacy = sp.getString(LEGACY_API_KEY, null).orEmpty()
        if (legacy.isBlank()) return ""
        return runCatching {
            val saved = secureSp.edit().putString(ENCRYPTED_API_KEY, apiKeyCipher.encrypt(legacy)).commit()
            if (!saved) return ""
            sp.edit().remove(LEGACY_API_KEY).commit()
            legacy
        }.getOrDefault("")
    }

    /**
     * Returns false when Android Keystore cannot protect the key. In that case the
     * cleartext value is not written and any existing value remains untouched.
     */
    fun setGeminiKey(value: String): Boolean {
        if (value.isBlank()) {
            val removed = secureSp.edit().remove(ENCRYPTED_API_KEY).commit()
            sp.edit().remove(LEGACY_API_KEY).commit()
            return removed
        }
        val encrypted = runCatching { apiKeyCipher.encrypt(value) }.getOrNull() ?: return false
        if (!secureSp.edit().putString(ENCRYPTED_API_KEY, encrypted).commit()) return false
        sp.edit().remove(LEGACY_API_KEY).commit()
        return true
    }

    var maxHrOverride: Int?
        get() = sp.getInt("maxHrOverride", 0).takeIf { it in 100..240 }
        set(value) {
            if (value == null) {
                sp.edit().remove("maxHrOverride").apply()
            } else {
                sp.edit().putInt("maxHrOverride", value.coerceIn(100, 240)).apply()
            }
        }

    val maxHr: Int get() = maxHrOverride ?: Scores.estimatedMaxHr(age)

    private companion object {
        const val ENCRYPTED_API_KEY = "geminiKeyEncrypted"
        const val LEGACY_API_KEY = "geminiKey"
    }
}
