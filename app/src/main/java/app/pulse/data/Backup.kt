package app.pulse.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import app.pulse.MainActivity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup completo in un solo file .zip: il database (cibo, storico, allenamenti, chat, voti, Hevy…) e le impostazioni.
 * Le chiavi API (Gemini e Hevy) NON sono incluse: vanno reinserite dopo il ripristino.
 */
object Backup {
    const val FORMAT = 1
    private const val DB = "pulse.db"

    // ---- impostazioni: tipi preservati ----
    fun encodePrefs(all: Map<String, *>): JSONObject {
        val out = JSONObject()
        all.forEach { (k, v) ->
            val o = JSONObject()
            when (v) {
                is Boolean -> o.put("t", "b").put("v", v)
                is Int -> o.put("t", "i").put("v", v)
                is Long -> o.put("t", "l").put("v", v)
                is Float -> o.put("t", "f").put("v", v.toDouble())
                is String -> o.put("t", "s").put("v", v)
                is Set<*> -> o.put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> return@forEach
            }
            out.put(k, o)
        }
        return out
    }

    /** Valori già tipizzati: Boolean, Int, Long, Float, String o Set<String>. */
    fun decodePrefs(json: JSONObject): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        json.keys().forEach { k ->
            val o = json.optJSONObject(k) ?: return@forEach
            when (o.optString("t")) {
                "b" -> out[k] = o.getBoolean("v")
                "i" -> out[k] = o.getInt("v")
                "l" -> out[k] = o.getLong("v")
                "f" -> out[k] = o.getDouble("v").toFloat()
                "s" -> out[k] = o.getString("v")
                "set" -> o.getJSONArray("v").let { a -> out[k] = (0 until a.length()).map { a.getString(it) }.toSet() }
            }
        }
        return out
    }

    fun manifest(dbVersion: Int, createdMs: Long, appVersion: String): JSONObject =
        JSONObject().put("app", "Pulse").put("format", FORMAT).put("dbVersion", dbVersion).put("createdMs", createdMs).put("appVersion", appVersion)

    /** Controlla un manifest letto da un file: null se va bene, altrimenti il motivo in italiano. */
    fun check(manifest: JSONObject?, currentDbVersion: Int): String? = when {
        manifest == null || manifest.optString("app") != "Pulse" -> "Questo file non è un backup di Pulse."
        manifest.optInt("format", 0) != FORMAT -> "Il formato del backup non è riconosciuto."
        manifest.optInt("dbVersion", 0) > currentDbVersion -> "Il backup è stato fatto con una versione più recente di Pulse: aggiorna l'app e riprova."
        manifest.optInt("dbVersion", 0) < 1 -> "Il backup è danneggiato."
        else -> null
    }

    /** Deve coincidere con la versione di PulseDatabase (c'è un test che lo controlla). */
    internal const val DB_VERSION = 11

    fun export(context: Context, out: OutputStream) {
        val tmp = File(context.cacheDir, "backup-export.db").also { it.delete() }
        try {
            PulseDatabaseProvider.get(context).openHelper.writableDatabase.execSQL("VACUUM INTO '${tmp.absolutePath.replace("'", "''")}'")
            val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            ZipOutputStream(out.buffered()).use { zip ->
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest(DB_VERSION, System.currentTimeMillis(), version).toString().toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("prefs.json"))
                zip.write(encodePrefs(context.getSharedPreferences("pulse", Context.MODE_PRIVATE).all).toString().toByteArray())
                zip.closeEntry()
                zip.putNextEntry(ZipEntry(DB))
                tmp.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        } finally {
            tmp.delete()
        }
    }

    /** Legge il backup e sostituisce database e impostazioni; restituisce il motivo se qualcosa non va. L'app va poi riavviata. */
    fun import(context: Context, input: InputStream): String? {
        val dir = File(context.cacheDir, "backup-import").also { it.deleteRecursively(); it.mkdirs() }
        try {
            var manifest: JSONObject? = null; var prefs: JSONObject? = null; var dbFile: File? = null
            ZipInputStream(input.buffered()).use { zip ->
                while (true) {
                    val e = zip.nextEntry ?: break
                    when (e.name) {
                        "manifest.json" -> manifest = runCatching { JSONObject(String(zip.readBytes())) }.getOrNull()
                        "prefs.json" -> prefs = runCatching { JSONObject(String(zip.readBytes())) }.getOrNull()
                        DB -> dbFile = File(dir, DB).also { f -> f.outputStream().use { zip.copyTo(it) } }
                    }
                }
            }
            check(manifest, DB_VERSION)?.let { return it }
            val db = dbFile ?: return "Nel backup manca il database."
            val header = db.inputStream().use { s -> ByteArray(15).also { s.read(it) } }
            if (String(header) != "SQLite format 3") return "Il database nel backup è danneggiato."
            val version = runCatching { SQLiteDatabase.openDatabase(db.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { it.version } }.getOrDefault(0)
            if (version < 1 || version > DB_VERSION) return "Il database nel backup ha una versione non supportata."
            val p = prefs ?: return "Nel backup mancano le impostazioni."
            PulseDatabaseProvider.close()
            val target = context.getDatabasePath(DB)
            listOf(target, File(target.path + "-wal"), File(target.path + "-shm")).forEach { it.delete() }
            db.copyTo(target, overwrite = true)
            val edit = context.getSharedPreferences("pulse", Context.MODE_PRIVATE).edit().clear()
            decodePrefs(p).forEach { (k, v) ->
                @Suppress("UNCHECKED_CAST")
                when (v) {
                    is Boolean -> edit.putBoolean(k, v); is Int -> edit.putInt(k, v); is Long -> edit.putLong(k, v)
                    is Float -> edit.putFloat(k, v); is String -> edit.putString(k, v); is Set<*> -> edit.putStringSet(k, v as Set<String>)
                }
            }
            edit.commit()
            return null
        } finally {
            dir.deleteRecursively()
        }
    }

    /** Riapre l'app da zero (dopo un ripristino i dati in memoria non sono più validi). */
    fun restart(context: Context) {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        android.os.Process.killProcess(android.os.Process.myPid())
    }
}
