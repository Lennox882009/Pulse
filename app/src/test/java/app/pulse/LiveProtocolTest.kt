package app.pulse

import app.pulse.data.LiveEvent
import app.pulse.data.LiveModel
import app.pulse.data.LiveProtocol
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveProtocolTest {
    private val models = listOf(
        LiveModel("gemini-4-live-translate", "Gemini 4 Live Translate"),
        LiveModel("gemini-3.8-live-extended-thinking", "Gemini 3.8 Live Extended Thinking"),
        LiveModel("gemini-3.5-transcribe-live", "Gemini 3.5 Transcribe Live"),
        LiveModel("gemini-3.8-live", "Gemini 3.8 Live"),
        LiveModel("gemini-4-live", "Gemini 4 Live"),
    )

    @Test fun picksTheConversationalModel() {
        assertEquals("gemini-4-live", LiveProtocol.pickModel(models)?.id)
        assertEquals("gemini-3.8-live", LiveProtocol.pickModel(models.filter { it.id != "gemini-4-live" })?.id)
    }

    @Test fun neverPicksTranslateOrTranscribeWhenThereIsAChoice() {
        val only = models.filter { "translate" in it.id || "transcribe" in it.id || "thinking" in it.id }
        assertEquals("gemini-3.8-live-extended-thinking", LiveProtocol.pickModel(only)?.id)
    }

    @Test fun noModelsMeansNull() {
        assertNull(LiveProtocol.pickModel(emptyList()))
    }

    @Test fun setupHasWhatTheServerNeeds() {
        val o = JSONObject(LiveProtocol.setup("gemini-4-live", "Ciao", "h1", "it-IT")).getJSONObject("setup")
        assertEquals("models/gemini-4-live", o.getString("model"))
        assertEquals("AUDIO", o.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
        assertEquals("it-IT", o.getJSONObject("generationConfig").getJSONObject("speechConfig").getString("languageCode"))
        assertTrue(o.has("inputAudioTranscription") && o.has("outputAudioTranscription"))
        assertEquals("h1", o.getJSONObject("sessionResumption").getString("handle"))
        assertEquals(LiveProtocol.ACTION_TOOL, o.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0).getString("name"))
    }

    @Test fun setupDeclaresTheWorkoutSlotTool() {
        val o = JSONObject(LiveProtocol.setup("gemini-4-live", "Ciao", null, null)).getJSONObject("setup")
        val names = o.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        val all = (0 until names.length()).map { names.getJSONObject(it).getString("name") }
        assertTrue(LiveProtocol.SLOT_TOOL in all)
    }

    @Test fun setupWithoutLanguageOrHandle() {
        val o = JSONObject(LiveProtocol.setup("models/x", "s", null, null)).getJSONObject("setup")
        assertEquals("models/x", o.getString("model"))
        assertTrue(!o.getJSONObject("generationConfig").has("speechConfig"))
        assertTrue(!o.getJSONObject("sessionResumption").has("handle"))
    }

    @Test fun photoAndTextAreRealtimeInput() {
        val v = JSONObject(LiveProtocol.imageChunk("QUJD")).getJSONObject("realtimeInput").getJSONObject("video")
        assertEquals("image/jpeg", v.getString("mimeType"))
        assertEquals("QUJD", v.getString("data"))
        assertEquals("ciao", JSONObject(LiveProtocol.textInput("ciao")).getJSONObject("realtimeInput").getString("text"))
    }

    @Test fun audioChunkIsRealtimeInput() {
        val a = JSONObject(LiveProtocol.audioChunk("QUJD")).getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", a.getString("mimeType"))
        assertEquals("QUJD", a.getString("data"))
    }

    @Test fun parsesServerMessages() {
        val json = """{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm","data":"AAAA"}}]},
            "inputTranscription":{"text":"ciao"},"outputTranscription":{"text":"ehi"},"interrupted":true,"turnComplete":true},
            "sessionResumptionUpdate":{"newHandle":"abc","resumable":true},"goAway":{"timeLeft":"5s"}}"""
        val ev = LiveProtocol.parse(json) { byteArrayOf(1, 2, 3) }
        assertTrue(ev.any { it is LiveEvent.Audio && it.pcm.size == 3 })
        assertEquals("ciao", ev.filterIsInstance<LiveEvent.InText>().single().text)
        assertEquals("ehi", ev.filterIsInstance<LiveEvent.OutText>().single().text)
        assertTrue(ev.any { it is LiveEvent.Interrupted })
        assertTrue(ev.any { it is LiveEvent.TurnComplete })
        assertTrue(ev.any { it is LiveEvent.GoAway })
        assertEquals("abc", ev.filterIsInstance<LiveEvent.Handle>().single().handle)
    }

    @Test fun nonResumableHandleIsIgnored() {
        val ev = LiveProtocol.parse("""{"sessionResumptionUpdate":{"newHandle":"","resumable":false}}""") { ByteArray(0) }
        assertTrue(ev.isEmpty())
    }

    @Test fun parsesSetupCompleteAndToolCalls() {
        assertTrue(LiveProtocol.parse("""{"setupComplete":{}}""") { ByteArray(0) }.single() is LiveEvent.SetupComplete)
        val call = LiveProtocol.parse(
            """{"toolCall":{"functionCalls":[{"id":"f1","name":"proponi_azione","args":{"tag":"PASTO","campi":"{}"}}]}}""",
        ) { ByteArray(0) }.single() as LiveEvent.ToolCall
        assertEquals("f1", call.id)
        assertEquals("PASTO", call.args.getString("tag"))
    }

    @Test fun garbageIsIgnored() {
        assertTrue(LiveProtocol.parse("non è json") { ByteArray(0) }.isEmpty())
    }

    @Test fun markerFromToolCall() {
        assertEquals("[[PASTO {\"nome\":\"Pasta\"}]]", LiveProtocol.markerFor("pasto", """{"nome":"Pasta"}"""))
        assertNull(LiveProtocol.markerFor("PASTO", "non json"))
        assertNull(LiveProtocol.markerFor("PA STO]]", "{}"))
        assertNotNull(LiveProtocol.markerFor("CHI_SEI", """{"azione":"aggiungi"}"""))
    }

    @Test fun toolResponseCarriesTheId() {
        val r = JSONObject(LiveProtocol.toolResponse("f1", "proponi_azione", "ok")).getJSONObject("toolResponse").getJSONArray("functionResponses").getJSONObject(0)
        assertEquals("f1", r.getString("id"))
        assertEquals("ok", r.getJSONObject("response").getString("result"))
    }
}
