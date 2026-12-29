package app.pulse.data

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class TodayHeadlineTest {
    private fun h(recovery: Int?, strain: Double = 0.0, isToday: Boolean = true, phase: SickPhase? = null, calibrating: Boolean = false) =
        TodayHeadline.compute(recovery, calibrating, isToday, strain, phase)

    @Test fun recuperoAlto_dice_quanti_punti_mancano() {
        assertEquals("Puoi spingere. Sei recuperato e ti mancano ancora 6 punti di sforzo.", h(80, 7.1))
        assertEquals("Puoi spingere. Sei recuperato e ti manca ancora 1 punto di sforzo.", h(80, 12.95))
    }

    @Test fun obiettivo_raggiunto_o_superato() {
        assertEquals("Obiettivo di sforzo raggiunto. Bel lavoro.", h(80, 14.0))
        assertEquals("Sei oltre l'obiettivo di sforzo: ora recupera.", h(80, 19.0))
        assertEquals("Sei oltre l'obiettivo di sforzo: ora recupera.", h(20, 9.0))
    }

    @Test fun recupero_medio_e_basso() {
        assertEquals("Vai con equilibrio. Ti mancano ancora 8 punti di sforzo.", h(50, 0.0))
        assertEquals("Oggi punta a recuperare. Il Recupero è basso.", h(20, 1.0))
    }

    @Test fun malessere_vince_sul_recupero() {
        assertEquals("Stai poco bene: riposa.", h(95, phase = SickPhase.ILL))
        assertEquals("Riprendi con calma.", h(95, phase = SickPhase.RECOVERING))
    }

    @Test fun senza_recupero_o_in_calibrazione() {
        assertEquals("Servono ancora dati.", h(null))
        assertEquals("Servono ancora dati.", h(80, calibrating = true))
        assertEquals("Recupero non disponibile.", h(null, isToday = false))
    }

    @Test fun giorni_passati_senza_consigli() {
        assertEquals("Recupero alto.", h(80, 2.0, isToday = false))
    }

    @Test fun traccia_del_battito_solo_dove_ci_sono_dati() {
        val start = Instant.parse("2026-12-29T10:00:00Z")
        val end = start.plusSeconds(600)
        val samples = listOf(
            start.minusSeconds(5) to 200,
            start.plusSeconds(10) to 100,
            start.plusSeconds(20) to 120,
            start.plusSeconds(590) to 90,
            end.plusSeconds(5) to 200,
        )
        val points = HrTrace.points(samples, start, end, buckets = 10)
        assertEquals(2, points.size)
        assertEquals(110f, points[0].bpm, 0.01f)
        assertEquals(0.025f, points[0].x, 0.001f)
        assertEquals(90f, points[1].bpm, 0.01f)
    }
}
