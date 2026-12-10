package app.pulse.data

import org.json.JSONArray
import org.json.JSONObject

/** Un modello Live trovato con la chiave dell'utente. */
data class LiveModel(val id: String, val label: String)

/** Cosa può arrivare dal server Live, già interpretato. */
sealed class LiveEvent {
    object SetupComplete : LiveEvent()
    class Audio(val pcm: ByteArray) : LiveEvent()
    class InText(val text: String) : LiveEvent()
    class OutText(val text: String) : LiveEvent()
    object Interrupted : LiveEvent()
    object TurnComplete : LiveEvent()
    class ToolCall(val id: String, val name: String, val args: JSONObject) : LiveEvent()
    object GoAway : LiveEvent()
    class Handle(val handle: String) : LiveEvent()
}

/** Messaggi dell'API Live (WebSocket): costruzione e lettura, senza rete né audio, così si prova con i test. */
object LiveProtocol {
    const val ACTION_TOOL = "proponi_azione"
    const val CALENDAR_TOOL = "leggi_calendario"
    const val SLOT_TOOL = "leggi_fascia"
    const val IN_RATE = 16000
    const val OUT_RATE = 24000

    /** Sceglie il modello di conversazione: i Translate e i Transcribe non servono a chiacchierare. */
    fun pickModel(models: List<LiveModel>): LiveModel? {
        val usable = models.filter { m ->
            val s = (m.id + " " + m.label).lowercase()
            "translate" !in s && "transcribe" !in s
        }
        val order = listOf("4-live", "3.8-live", "3-flash-live", "native-audio")
        for (key in order) {
            usable.firstOrNull { it.id.lowercase().contains(key) && "thinking" !in it.id.lowercase() }?.let { return it }
        }
        return usable.firstOrNull() ?: models.firstOrNull()
    }

    fun setup(model: String, system: String, handle: String?, languageCode: String?): String {
        val gen = JSONObject().put("responseModalities", JSONArray().put("AUDIO"))
        if (languageCode != null) gen.put("speechConfig", JSONObject().put("languageCode", languageCode))
        val action = JSONObject()
            .put("name", ACTION_TOOL)
            .put("description", "Mostra all'utente una card con una proposta (pasto, peso, obiettivi, notifiche, ecc.) da confermare con un tocco. Usala al posto dei marcatori [[...]].")
            .put(
                "parameters",
                JSONObject().put("type", "OBJECT")
                    .put(
                        "properties",
                        JSONObject()
                            .put("tag", JSONObject().put("type", "STRING").put("description", "Il nome dell'azione, per esempio PASTO"))
                            .put("campi", JSONObject().put("type", "STRING").put("description", "Un oggetto JSON con i campi dell'azione, come nei marcatori")),
                    )
                    .put("required", JSONArray().put("tag").put("campi")),
            )
        val calendar = JSONObject()
            .put("name", CALENDAR_TOOL)
            .put("description", "Legge gli impegni del calendario dell'utente in un periodo, oltre ai 7 giorni che già conosci.")
            .put(
                "parameters",
                JSONObject().put("type", "OBJECT").put(
                    "properties",
                    JSONObject()
                        .put("da", JSONObject().put("type", "STRING").put("description", "Primo giorno, formato AAAA-MM-GG"))
                        .put("a", JSONObject().put("type", "STRING").put("description", "Ultimo giorno, formato AAAA-MM-GG, al massimo 120 giorni dopo")),
                ),
            )
        val slot = JSONObject()
            .put("name", SLOT_TOOL)
            .put("description", "Legge battito, calorie, zone e sforzo di una fascia oraria in cui l'utente si è allenato, e dice se esiste già un allenamento registrato in quell'intervallo.")
            .put(
                "parameters",
                JSONObject().put("type", "OBJECT").put(
                    "properties",
                    JSONObject()
                        .put("data", JSONObject().put("type", "STRING").put("description", "Giorno, formato AAAA-MM-GG (oggi se omesso)"))
                        .put("da", JSONObject().put("type", "STRING").put("description", "Ora di inizio, formato HH:MM"))
                        .put("a", JSONObject().put("type", "STRING").put("description", "Ora di fine, formato HH:MM")),
                ).put("required", JSONArray().put("da").put("a")),
            )
        val resume = JSONObject().also { if (!handle.isNullOrEmpty()) it.put("handle", handle) }
        val setup = JSONObject()
            .put("model", "models/" + model.removePrefix("models/"))
            .put("generationConfig", gen)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("tools", JSONArray().put(JSONObject().put("functionDeclarations", JSONArray().put(action).put(calendar).put(slot))))
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put("sessionResumption", resume)
            .put(
                "realtimeInputConfig",
                JSONObject().put("automaticActivityDetection", JSONObject().put("silenceDurationMs", 700)),
            )
        return JSONObject().put("setup", setup).toString()
    }

    fun audioChunk(base64: String): String =
        JSONObject().put("realtimeInput", JSONObject().put("audio", JSONObject().put("mimeType", "audio/pcm;rate=$IN_RATE").put("data", base64))).toString()

    /** Una foto (JPEG in base64) da far vedere al coach durante la conversazione. */
    fun imageChunk(base64: String): String =
        JSONObject().put("realtimeInput", JSONObject().put("video", JSONObject().put("mimeType", "image/jpeg").put("data", base64))).toString()

    /** Un testo breve dato come se lo dicessi tu: fa guardare la foto e rispondere. */
    fun textInput(text: String): String =
        JSONObject().put("realtimeInput", JSONObject().put("text", text)).toString()

    fun toolResponse(id: String, name: String, result: String): String =
        JSONObject().put(
            "toolResponse",
            JSONObject().put(
                "functionResponses",
                JSONArray().put(JSONObject().put("id", id).put("name", name).put("response", JSONObject().put("result", result))),
            ),
        ).toString()

    /** Trasforma un messaggio del server in eventi; ciò che non serve all'app viene ignorato. */
    fun parse(json: String, decode: (String) -> ByteArray): List<LiveEvent> {
        val out = mutableListOf<LiveEvent>()
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return out
        if (root.has("setupComplete")) out += LiveEvent.SetupComplete
        root.optJSONObject("serverContent")?.let { sc ->
            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val data = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data").orEmpty()
                    if (data.isNotEmpty()) out += LiveEvent.Audio(decode(data))
                }
            }
            sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { out += LiveEvent.InText(it) }
            sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { out += LiveEvent.OutText(it) }
            if (sc.optBoolean("interrupted")) out += LiveEvent.Interrupted
            if (sc.optBoolean("turnComplete")) out += LiveEvent.TurnComplete
        }
        root.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            for (i in 0 until calls.length()) {
                val c = calls.getJSONObject(i)
                out += LiveEvent.ToolCall(c.optString("id"), c.optString("name"), c.optJSONObject("args") ?: JSONObject())
            }
        }
        if (root.has("goAway")) out += LiveEvent.GoAway
        root.optJSONObject("sessionResumptionUpdate")?.let { u ->
            if (u.optBoolean("resumable") && u.optString("newHandle").isNotEmpty()) out += LiveEvent.Handle(u.getString("newHandle"))
        }
        return out
    }

    /** Il marcatore testuale che il resto dell'app già sa leggere, ricavato dalla chiamata della funzione. */
    fun markerFor(tag: String, campi: String): String? {
        val t = tag.trim().uppercase()
        if (t.isEmpty() || !t.all { it.isLetter() || it == '_' }) return null
        val body = runCatching { JSONObject(campi).toString() }.getOrNull() ?: return null
        return "[[$t $body]]"
    }
}
