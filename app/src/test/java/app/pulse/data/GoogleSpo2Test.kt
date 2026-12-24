package app.pulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class GoogleSpo2Test {
    private val page = JSONObject(
        """{"dataPoints":[
          {"oxygenSaturation":{"sampleTime":{"physicalTime":"2026-12-23T23:00:00Z","utcOffset":"3600s"},"percentage":96.5}},
          {"oxygenSaturation":{"sampleTime":{"physicalTime":"2026-12-23T22:59:00Z"},"percentage":97}},
          {"oxygenSaturation":{"sampleTime":{"physicalTime":"2026-12-23T23:01:00Z"},"percentage":0}},
          {"oxygenSaturation":{"percentage":95}},
          {"sleep":{}}]}""",
    )

    @Test fun parsesOnlyValidSamples() {
        val list = GoogleSpo2.parse(page)
        assertEquals(listOf(96.5, 97.0), list.map { it.value })
        assertEquals(Instant.parse("2026-12-23T23:00:00Z"), list[0].time)
        assertEquals("percentage, sampleTime, sampleTime.physicalTime, sampleTime.utcOffset", GoogleSpo2.fieldNames(page))
    }

    @Test fun keepsSamplesSortedAndFiltersByNight() {
        val saved = GoogleSpo2.decode(GoogleSpo2.encode(GoogleSpo2.parse(page)))
        assertEquals(listOf(97.0, 96.5), saved.map { it.value })
        val start = Instant.parse("2026-12-23T23:00:00Z")
        assertEquals(listOf(96.5), GoogleSpo2.between(saved, start, start.plusSeconds(3600)).map { it.value })
        assertEquals(0, GoogleSpo2.decode("").size)
    }
}
