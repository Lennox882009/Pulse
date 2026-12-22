package app.pulse.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GoogleSleepTest {
    // Forma documentata: i minuti del riepilogo sono stringhe (int64).
    private val page = JSONObject(
        """{"dataPoints":[{"sleep":{
          "interval":{"startTime":"2026-12-21T21:48:00Z","endTime":"2026-12-22T05:24:00Z"},
          "shortAwakenings":[
            {"startTime":"2026-12-21T23:00:00Z","endTime":"2026-12-21T23:01:30Z","type":"AWAKE"},
            {"startTime":"2026-12-22T01:00:00Z","endTime":"2026-12-22T01:02:00Z","type":"AWAKE"}],
          "summary":{"minutesToFallAsleep":"5","minutesAfterWakeUp":"0"}
        }},{"sleep":{"interval":{"startTime":"2026-12-20T22:00:00Z","endTime":"2026-12-21T05:00:00Z"}}},
        {"sleep":{}}]}""",
    )

    @Test fun parsesBriefAwakeningsAndSummary() {
        val list = GoogleSleep.parse(page)
        assertEquals(2, list.size)
        assertEquals(2, list[0].shortAwakenings)
        assertEquals(210, list[0].shortAwakeningSec)
        assertEquals(4, list[0].shortAwakeningMin)
        assertEquals(5, list[0].minutesToFallAsleep)
        assertEquals(0, list[0].minutesAfterWakeUp)
        // Elenco assente: non si sa, non zero.
        assertNull(list[1].shortAwakenings)
        assertNull(list[1].minutesToFallAsleep)
    }

    @Test fun cacheRoundTripAndNightMatch() {
        val list = GoogleSleep.parse(page)
        assertEquals(list, GoogleSleep.decode(GoogleSleep.encode(list)))
        val night = GoogleSleep.forNight(list, Instant.parse("2026-12-21T22:00:00Z"), Instant.parse("2026-12-22T05:00:00Z"))
        assertEquals(list[0], night)
        assertNull(GoogleSleep.forNight(list, Instant.parse("2026-12-01T22:00:00Z"), Instant.parse("2026-12-02T05:00:00Z")))
        assertTrue(GoogleSleep.fieldNames(page).contains("summary.minutesToFallAsleep"))
    }

    @Test fun emptyResponse() {
        assertTrue(GoogleSleep.parse(JSONObject()).isEmpty())
        assertTrue(GoogleSleep.decode("").isEmpty())
    }
}
