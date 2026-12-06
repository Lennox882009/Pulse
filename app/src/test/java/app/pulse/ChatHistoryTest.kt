package app.pulse

import app.pulse.data.ChatHistory
import app.pulse.data.ChatStore
import app.pulse.data.ChatThread
import app.pulse.data.CoachAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ChatHistoryTest {
    private val zone = ZoneId.of("Europe/Rome")
    private val now = ZonedDateTime.of(2026, 12, 6, 18, 0, 0, 0, zone).toInstant().toEpochMilli()
    private fun t(id: Long, daysAgo: Long, hour: Int = 10) = ChatThread(
        id, "chat $id", 0,
        ZonedDateTime.of(2026, 12, 6, hour, 0, 0, 0, zone).minusDays(daysAgo).toInstant().toEpochMilli(),
    )

    @Test fun groupsByDay() {
        val g = ChatHistory.group(listOf(t(1, 0), t(2, 1), t(3, 4), t(4, 7), t(5, 8), t(6, 0, 12)), now, zone)
        assertEquals(listOf("Oggi", "Ieri", "Ultimi 7 giorni", "Più vecchie"), g.map { it.first })
        assertEquals(listOf(6L, 1L), g[0].second.map { it.id })
        assertEquals(listOf(3L, 4L), g[2].second.map { it.id })
        assertEquals(listOf(5L), g[3].second.map { it.id })
    }

    @Test fun emptyGroupsAreHidden() {
        assertEquals(listOf("Ieri"), ChatHistory.group(listOf(t(1, 1)), now, zone).map { it.first })
    }

    @Test fun titles() {
        assertEquals("Ciao", ChatHistory.titleFrom("  Ciao  "))
        assertEquals("Nuova chat", ChatHistory.titleFrom("   "))
        val long = ChatHistory.titleFrom("Perché il mio recupero è così basso dopo tre giorni di sonno corto e caffè?")
        assertTrue(long.endsWith("…") && long.length <= 41)
    }

    @Test fun actionsRoundTrip() {
        val a = listOf(CoachAction("OBIETTIVI", mapOf("sonno" to "8", "x" to "y"), saved = true))
        assertEquals(a, ChatStore.actionsFromJson(ChatStore.actionsToJson(a)))
        assertEquals(emptyList<CoachAction>(), ChatStore.actionsFromJson("not json"))
    }
}
