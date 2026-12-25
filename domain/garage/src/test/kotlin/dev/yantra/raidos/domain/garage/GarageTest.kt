package dev.yantra.raidos.domain.garage

import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
import dev.yantra.raidos.core.model.SyncMeta
import dev.yantra.raidos.core.model.VehicleDocument
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GarageTest {
    private fun meta(id: String) = SyncMeta(id, 0, "phone")

    private fun fill(id: String, odo: Double, litres: Double, rupees: Long) = FuelEntry(
        meta(id),
        0,
        litres,
        rupees * 100,
        odo,
        false,
    )

    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 25)

    private fun ms(d: LocalDate) = d.atStartOfDay(utc).toInstant().toEpochMilli()

    @Test
    fun `economy skips the first fill and drops a backwards odometer`() {
        val e =
            fuelEconomy(
                listOf(fill("b", 1_300.0, 5.0, 525), fill("a", 1_000.0, 4.0, 420), fill("c", 1_600.0, 6.0, 630)),
            )
        assertEquals(600.0 / 11.0, e.kmPerLitre!!, 1e-9)
        assertEquals(115_500.0 / 600.0, e.paisePerKm!!, 1e-9)
        assertEquals(mapOf("b" to 60.0, "c" to 50.0), e.perFill)
        assertNull(fuelEconomy(listOf(fill("a", 1_000.0, 4.0, 420))).kmPerLitre)
    }

    @Test
    fun `next service uses the centre's date, else the interval, else the odometer`() {
        val visit = ServiceRecord(meta("s"), ms(today.minusDays(10)), ServiceKind.Scheduled, 4_000.0, 90_000)
        assertEquals(ServiceDue(7_000.0, today.plusDays(110)), nextService(listOf(visit), 4_100.0, utc))
        val written = visit.copy(nextDueKm = 6_500.0, nextDueMs = ms(today.plusDays(60)))
        assertEquals(ServiceDue(6_500.0, today.plusDays(60)), nextService(listOf(written), 4_100.0, utc))
        assertEquals(ServiceDue(1_000.0, null), nextService(emptyList(), 400.0, utc))
        assertEquals(ServiceDue(6_000.0, null), nextService(emptyList(), 4_100.0, utc))
    }

    @Test
    fun `reminders for expiring documents and a service coming up`() {
        val docs =
            listOf(
                VehicleDocument(meta("puc"), DocumentKind.Puc, today.plusDays(12)),
                VehicleDocument(meta("ins"), DocumentKind.Insurance, today.minusDays(1)),
                VehicleDocument(meta("rc"), DocumentKind.Registration, today.plusYears(5)),
            )
        val r = reminders(docs, ServiceDue(7_000.0, today.plusDays(90)), odometerKm = 6_800.0, today = today)
        assertEquals(
            listOf("Insurance expired on 2026-12-24", "PUC certificate expires in 12 days", "Service due in 200 km"),
            r.map { it.text },
        )
        assertEquals(listOf(true, false, false), r.map { it.overdue })
        assertEquals(emptyList(), reminders(emptyList(), ServiceDue(7_000.0, today.plusDays(90)), 3_000.0, today))
    }
}
