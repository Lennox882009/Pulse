package app.pulse.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Le richieste al giorno di Google si azzerano a mezzanotte, ora del Pacifico. */
object QuotaClock {
    private val pacific: ZoneId = ZoneId.of("America/Los_Angeles")

    fun day(nowMs: Long): LocalDate = Instant.ofEpochMilli(nowMs).atZone(pacific).toLocalDate()

    fun nextReset(nowMs: Long): Long =
        day(nowMs).plusDays(1).atStartOfDay(pacific).toInstant().toEpochMilli()
}
