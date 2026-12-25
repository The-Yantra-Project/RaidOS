package dev.yantra.raidos.domain.garage

import java.time.Period

/**
 * One service in the TVS Raider 125 schedule.
 *
 * Attributes:
 *     number: 1-based; services 1 to 3 are the free ones.
 *     dueKm: Odometer reading it is due at.
 *     afterSale: Time from the date of sale it is due by.
 */
data class ServiceSlot(val number: Int, val dueKm: Int, val afterSale: Period) {
    /** Whether labour is free for this service. */
    val free: Boolean get() = number <= 3
}

/**
 * One line of a service checklist.
 *
 * Attributes:
 *     item: What is serviced.
 *     action: What the service centre does to it.
 */
data class ChecklistItem(val item: String, val action: String) {
    /** The line as stored with a logged service. */
    override fun toString() = "$item: $action"
}

/**
 * The [n]th service, from the periodic maintenance schedule in the TVS Raider 125 owner's manual:
 * 750–1,000 km or 30–45 days, then 6,000 km or 6 months, 12,000 km or 12 months, and every
 * 6,000 km or 6 months after that, whichever comes first.
 *
 * Args:
 *     n: Service number, from 1.
 *
 * Returns:
 *     The service.
 */
fun serviceSlot(n: Int): ServiceSlot = when (n) {
    1 -> ServiceSlot(1, 1_000, Period.ofDays(45))
    2 -> ServiceSlot(2, 6_000, Period.ofMonths(6))
    else -> ServiceSlot(n, 12_000 + (n - 3) * 6_000, Period.ofMonths(12 + (n - 3) * 6))
}

/**
 * A row of the manual's maintenance table.
 *
 * Args:
 *     actions: Action at services 1, 2 and 3, and at every later one; null where the table has "–".
 *     everyKm: Also due at the first service on or after each multiple of this many km.
 *     everyMonths: Also due at the first service on or after each multiple of this many months.
 */
private class Row(
    val item: String,
    val actions: List<String?>,
    val everyKm: Int? = null,
    val everyMonths: Int? = null,
    val periodicAction: String? = null,
)

private const val I = "Inspect"
private const val IA = "Inspect and adjust"

private fun all(action: String) = listOf(action, action, action, action)

// From the owner's manual, pages 52–53 (tvsmotor.com TVS-Raider.pdf, 2026 edition).
private val TABLE =
    listOf(
        Row("Malfunction indicator lamp", all("Check with diagnostic tool")),
        Row("Engine oil", all("Replace")),
        Row("Centrifugal filter", listOf(null, null, "Clean", null), everyKm = 12_000, periodicAction = "Clean"),
        Row("Spark plug", listOf(I, null, "Replace", null), everyKm = 12_000, periodicAction = "Replace"),
        Row("Air filter", listOf(null, null, "Replace", null), everyKm = 12_000, periodicAction = "Replace"),
        Row("Tappet clearance", listOf(I, IA, IA, IA)),
        Row(
            "Fuel hose",
            listOf(null, null, null, null),
            everyMonths = 48,
            periodicAction = "Inspect, replace if needed",
        ),
        Row("Clutch and throttle play", all(IA)),
        Row("Throttle grip", listOf(null, null, "Lubricate", null)),
        Row("Steering", all("Inspect, adjust and lubricate")),
        Row("Front fork oil", listOf(null, null, null, null), everyKm = 30_000, periodicAction = "Replace"),
        Row("Front and rear suspension", all(I)),
        Row("All fasteners", all("Inspect and tighten")),
        Row("Drive chain", all("Clean, lubricate and adjust")),
        Row("Bulbs, horn and switches", all(I)),
        Row("Head lamp beam", all(IA)),
        Row("Battery voltage", all("Inspect, charge if needed")),
        Row("Brakes", all(IA)),
        Row(
            "Brake fluid",
            listOf(null, null, null, null),
            everyKm = 21_000,
            everyMonths = 24,
            periodicAction = "Replace",
        ),
        Row("Master cylinder cups", listOf(null, null, null, null), everyKm = 24_000, periodicAction = "Replace"),
        Row("Wheels and tyres", all("Inspect, set tyre pressure")),
        Row("Centre and side stand pivot", all("Lubricate")),
        Row("Evaporative emission system", all(I)),
    )

/**
 * What the [n]th service covers.
 *
 * Args:
 *     n: Service number, from 1.
 *
 * Returns:
 *     The checklist, in the manual's order.
 */
fun checklist(n: Int): List<ChecklistItem> {
    val slot = serviceSlot(n)
    val prev = if (n > 1) serviceSlot(n - 1) else null
    fun crosses(every: Int, now: Int, before: Int) = now / every > before / every
    return TABLE.mapNotNull { row ->
        val periodic =
            (row.everyKm != null && crosses(row.everyKm, slot.dueKm, prev?.dueKm ?: 0)) ||
                (
                    row.everyMonths != null &&
                        crosses(
                            row.everyMonths,
                            slot.afterSale.toTotalMonths().toInt(),
                            prev?.afterSale?.toTotalMonths()?.toInt() ?: 0,
                        )
                    )
        val action = row.actions[minOf(n, 4) - 1] ?: row.periodicAction.takeIf { periodic }
        action?.let { ChecklistItem(row.item, it) }
    }
}
