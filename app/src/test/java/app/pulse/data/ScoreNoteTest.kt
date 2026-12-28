package app.pulse.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ScoreNoteTest {
    private val note = ScoreNote(LocalDate.of(2026, 12, 22), 64, 89, 1L, 2L, 448, 456, 44, 89, 8)

    @Test fun onlyZeroToHundred() {
        assertEquals(64, ScoreNote.parseScore(" 64 "))
        assertEquals(0, ScoreNote.parseScore("0"))
        assertNull(ScoreNote.parseScore("101"))
        assertNull(ScoreNote.parseScore("-1"))
        assertNull(ScoreNote.parseScore("sessanta"))
    }

    @Test fun oneScorePerNightAndRoundTrip() {
        val list = ScoreNote.put(ScoreNote.put(emptyList(), note), note.copy(google = 70))
        assertEquals(listOf(note.copy(google = 70)), list)
        assertEquals(list, ScoreNote.decode(ScoreNote.encode(list)))
        assertEquals(emptyList<ScoreNote>(), ScoreNote.decode(""))
    }

    @Test fun tableLeavesMissingDataEmpty() {
        assertEquals("2026-12-22;64;89;448;456;44;89;8;;;;;;", ScoreNote.table(listOf(note)).lines()[1])
    }

    @Test fun tableKeepsTheSleepNoteOnOneRow() {
        val notes = mapOf(note.date to "caldo; mi sono\nsvegliato due volte")
        val lines = ScoreNote.table(listOf(note), notes = notes).lines()
        assertEquals(2, lines.size)
        assertEquals("2026-12-22;64;89;448;456;44;89;8;;;;;;caldo, mi sono svegliato due volte", lines[1])
    }

    @Test fun answerKeepsTheNoteOnlyWhenWritten() {
        assertEquals("russava \"qualcuno\"", FeedbackQueue.noteOf(FeedbackQueue.answerJson(2, "  russava \"qualcuno\" ")))
        assertEquals(null, FeedbackQueue.noteOf(FeedbackQueue.answerJson(2, "   ")))
        assertEquals(null, FeedbackQueue.noteOf("{\"rating\":3}"))
        assertEquals(null, FeedbackQueue.noteOf(null))
    }

    @Test fun tableAddsTheSleepVoteOfThatMorning() {
        val votes = mapOf(note.date to 2, note.date.minusDays(1) to 5)
        assertEquals("2026-12-22;64;89;448;456;44;89;8;;;;2;;", ScoreNote.table(listOf(note), votes).lines()[1])
    }
}
