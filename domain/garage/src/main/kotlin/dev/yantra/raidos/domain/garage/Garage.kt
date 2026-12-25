package dev.yantra.raidos.domain.garage

import dev.yantra.raidos.core.model.DocumentKind
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
import dev.yantra.raidos.core.model.VehicleDocument
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Fuel economy over the whole log.
 *
 * Attributes:
 *     kmPerLitre: Average over every fill after the first, or null with fewer than two fills.
 *     paisePerKm: Fuel cost per km over the same span, or null with fewer than two fills.
 *     perFill: km/l for each fill after the first, by fuel entry id.
 */
data class FuelEconomy(val kmPerLitre: Double?, val paisePerKm: Double?, val perFill: Map<String, Double>)

/**
 * Works out km/l and cost per km, assuming every fill tops the tank up to full.
 *
 * The first fill's fuel was burnt before the log starts, so it counts towards no span.
 *
 * Args:
 *     fills: Fuel entries in any order.
 *
 * Returns:
 *     The economy; fills whose odometer goes backwards are left out of the per-fill values.
 */
fun fuelEconomy(fills: List<FuelEntry>): FuelEconomy {
    val sorted = fills.sortedBy { it.odometerKm }
    if (sorted.size < 2) return FuelEconomy(null, null, emptyMap())
    val km = sorted.last().odometerKm - sorted.first().odometerKm
    val later = sorted.drop(1)
    val litres = later.sumOf { it.litres }
    val perFill =
        sorted.zipWithNext().mapNotNull { (a, b) ->
            val d = b.odometerKm - a.odometerKm
            if (d > 0 && b.litres > 0) b.meta.id to d / b.litres else null
        }.toMap()
    return FuelEconomy(
        kmPerLitre = if (km > 0 && litres > 0) km / litres else null,
        paisePerKm = if (km > 0) later.sumOf { it.costPaise } / km else null,
        perFill = perFill,
    )
}

/** First service after delivery; TVS lists it at 750–1,000 km or 30 days. */
const val FIRST_SERVICE_KM = 1_000.0
const val FIRST_SERVICE_DAYS = 30L

/** Later services; Raider 125 periodic service every 3,000 km or 120 days, whichever first. */
// shortcut: intervals from TVS's published Raider 125 schedule; check them against the owner's manual.
const val SERVICE_EVERY_KM = 3_000.0
const val SERVICE_EVERY_DAYS = 120L

/**
 * When the next service is due.
 *
 * Attributes:
 *     dueKm: Odometer reading it is due at.
 *     dueOn: Date it is due by, or null when no service is logged yet.
 */
data class ServiceDue(val dueKm: Double, val dueOn: LocalDate?)

/**
 * Next service from the log: the last scheduled visit's own "next due" if the centre wrote one,
 * else the TVS interval from that visit.
 *
 * Args:
 *     records: Service visits in any order.
 *     odometerKm: Current odometer, used when no scheduled visit is logged.
 *     zone: Time zone for dates.
 *
 * Returns:
 *     When the next service is due.
 */
fun nextService(records: List<ServiceRecord>, odometerKm: Double, zone: ZoneId = ZoneId.systemDefault()): ServiceDue {
    val last =
        records.filter { it.kind == ServiceKind.Scheduled }.maxByOrNull { it.atMs }
            ?: return ServiceDue(
                dueKm = if (odometerKm <
                    FIRST_SERVICE_KM
                ) {
                    FIRST_SERVICE_KM
                } else {
                    (odometerKm / SERVICE_EVERY_KM + 1).toInt() *
                        SERVICE_EVERY_KM
                },
                dueOn = null,
            )
    val on = Instant.ofEpochMilli(last.atMs).atZone(zone).toLocalDate()
    return ServiceDue(
        dueKm = last.nextDueKm ?: (last.odometerKm + SERVICE_EVERY_KM),
        dueOn =
            last.nextDueMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                ?: on.plusDays(SERVICE_EVERY_DAYS),
    )
}

/** Something the rider should act on soon. */
data class Reminder(val key: String, val text: String, val overdue: Boolean)

/** Remind about a document this many days before it expires. */
const val DOCUMENT_WARN_DAYS = 30L

/** Remind about a service this many km or days before it is due. */
const val SERVICE_WARN_KM = 300.0
const val SERVICE_WARN_DAYS = 7L

/**
 * Reminders for documents about to expire and a service coming up.
 *
 * Args:
 *     documents: Every document.
 *     service: When the next service is due.
 *     odometerKm: Current odometer.
 *     today: Today's date.
 *
 * Returns:
 *     Reminders, overdue ones first. [Reminder.key] stays the same while the cause does, so a
 *     notification can be shown once per cause.
 */
fun reminders(
    documents: List<VehicleDocument>,
    service: ServiceDue,
    odometerKm: Double,
    today: LocalDate,
): List<Reminder> {
    val docs =
        documents.mapNotNull { d ->
            val days = ChronoUnit.DAYS.between(today, d.expiresOn)
            when {
                days < 0 -> Reminder(
                    "doc:${d.meta.id}:${d.expiresOn}",
                    "${d.kind.label} expired on ${d.expiresOn}",
                    overdue = true,
                )

                days <= DOCUMENT_WARN_DAYS -> Reminder(
                    "doc:${d.meta.id}:${d.expiresOn}",
                    "${d.kind.label} expires in $days days",
                    overdue = false,
                )

                else -> null
            }
        }
    val kmLeft = service.dueKm - odometerKm
    val daysLeft = service.dueOn?.let { ChronoUnit.DAYS.between(today, it) }
    val key = "service:${service.dueKm.toInt()}:${service.dueOn}"
    val serviceReminder =
        when {
            kmLeft <= 0 || (daysLeft != null && daysLeft < 0) -> Reminder(key, "Service is overdue", overdue = true)

            kmLeft <= SERVICE_WARN_KM -> Reminder(key, "Service due in ${kmLeft.toInt()} km", overdue = false)

            daysLeft != null && daysLeft <= SERVICE_WARN_DAYS -> Reminder(
                key,
                "Service due in $daysLeft days",
                overdue = false,
            )

            else -> null
        }
    return (docs + listOfNotNull(serviceReminder)).sortedByDescending { it.overdue }
}

/** Name shown to the rider. */
val DocumentKind.label: String
    get() = when (this) {
        DocumentKind.Registration -> "Registration (RC)"
        DocumentKind.Insurance -> "Insurance"
        DocumentKind.Puc -> "PUC certificate"
        DocumentKind.DrivingLicence -> "Driving licence"
    }
