package app.pulse.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Richieste fatte con una chiave su un modello: per giorno, ultimo minuto e blocchi per limite raggiunto. */
data class UsageEntry(
    val perDay: Map<LocalDate, Int> = emptyMap(),
    /** (istante, token) delle richieste dell'ultimo minuto. */
    val recent: List<Pair<Long, Int>> = emptyList(),
    val blockedUntil: Long = 0L,
)

class UsageSnapshot(val entries: Map<Pair<String, String>, UsageEntry> = emptyMap()) {
    private fun e(keyId: String, modelId: String) = entries[keyId to modelId] ?: UsageEntry()

    fun usedToday(keyId: String, modelId: String, now: Long): Int = e(keyId, modelId).perDay[QuotaClock.day(now)] ?: 0
    fun usedLastMinute(keyId: String, modelId: String, now: Long): Int = e(keyId, modelId).recent.count { it.first > now - 60_000 }
    fun tokensLastMinute(keyId: String, modelId: String, now: Long): Int = e(keyId, modelId).recent.filter { it.first > now - 60_000 }.sumOf { it.second }
    fun blockedUntil(keyId: String, modelId: String): Long = e(keyId, modelId).blockedUntil
    fun lastDays(keyId: String, modelId: String, days: Int, now: Long): Int {
        val today = QuotaClock.day(now)
        return e(keyId, modelId).perDay.filterKeys { !it.isAfter(today) && !it.isBefore(today.minusDays(days - 1L)) }.values.sum()
    }
}

class UsageStore(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("pulse_usage", Context.MODE_PRIVATE)
    private var cache: MutableMap<Pair<String, String>, UsageEntry> = load()

    @Synchronized
    fun snapshot(): UsageSnapshot = UsageSnapshot(cache.toMap())

    @Synchronized
    fun record(keyId: String, modelId: String, tokens: Int, now: Long = System.currentTimeMillis()) {
        val k = keyId to modelId
        val old = cache[k] ?: UsageEntry()
        val day = QuotaClock.day(now)
        val perDay = (old.perDay + (day to ((old.perDay[day] ?: 0) + 1))).filterKeys { !it.isBefore(day.minusDays(28)) }
        val recent = old.recent.filter { it.first > now - 60_000 } + (now to tokens)
        cache[k] = old.copy(perDay = perDay, recent = recent)
        save()
    }

    @Synchronized
    fun block(keyId: String, modelId: String, untilMs: Long) {
        val k = keyId to modelId
        cache[k] = (cache[k] ?: UsageEntry()).copy(blockedUntil = untilMs)
        save()
    }

    @Synchronized
    fun clear() {
        cache = mutableMapOf()
        save()
    }

    @Synchronized
    fun forgetKey(keyId: String) {
        cache = cache.filterKeys { it.first != keyId }.toMutableMap()
        save()
    }

    private fun save() {
        val root = JSONArray()
        cache.forEach { (k, v) ->
            root.put(
                JSONObject().put("key", k.first).put("model", k.second).put("blocked", v.blockedUntil)
                    .put("days", JSONObject().also { o -> v.perDay.forEach { (d, c) -> o.put(d.toString(), c) } })
                    .put("recent", JSONArray().also { a -> v.recent.forEach { a.put(JSONArray().put(it.first).put(it.second)) } }),
            )
        }
        sp.edit().putString("usage", root.toString()).apply()
    }

    private fun load(): MutableMap<Pair<String, String>, UsageEntry> = runCatching {
        val arr = JSONArray(sp.getString("usage", "[]"))
        val out = mutableMapOf<Pair<String, String>, UsageEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val days = o.optJSONObject("days")?.let { d -> d.keys().asSequence().associate { LocalDate.parse(it) to d.getInt(it) } } ?: emptyMap()
            val rec = o.optJSONArray("recent")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getLong(0) to p.getInt(1) } } } ?: emptyList()
            out[o.getString("key") to o.getString("model")] = UsageEntry(days, rec, o.optLong("blocked"))
        }
        out
    }.getOrDefault(mutableMapOf())
}
