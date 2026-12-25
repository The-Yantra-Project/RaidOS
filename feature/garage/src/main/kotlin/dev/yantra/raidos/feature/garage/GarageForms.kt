package dev.yantra.raidos.feature.garage

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.yantra.raidos.core.model.Expense
import dev.yantra.raidos.core.model.ExpenseCategory
import dev.yantra.raidos.core.model.FuelEntry
import dev.yantra.raidos.core.model.ServiceKind
import dev.yantra.raidos.core.model.ServiceRecord
import dev.yantra.raidos.data.repo.GarageStore

/**
 * Add a fill-up, or edit [initial].
 *
 * Args:
 *     knownKm: Odometer to use when the field is left empty (the bike's or the highest logged).
 *     fromBike: Whether [knownKm] is the bike's own reading.
 *     onDelete: Asks to delete [initial]; null when adding.
 */
@Composable
internal fun FuelForm(
    garage: GarageStore,
    initial: FuelEntry?,
    knownKm: Double?,
    fromBike: Boolean,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    launch: (suspend () -> Unit) -> Unit,
) {
    var litres by remember { mutableStateOf(initial?.let { plain(it.litres) }.orEmpty()) }
    var cost by remember { mutableStateOf(initial?.let { plainRupees(it.costPaise) }.orEmpty()) }
    var odo by remember { mutableStateOf(initial?.let { plain(it.odometerKm) }.orEmpty()) }
    val hint = knownKm.takeIf { initial == null }
    val km = number(odo) ?: hint.takeIf { odo.isBlank() }
    val l = number(litres)?.takeIf { it > 0 }
    val p = paise(cost)
    FormDialog(
        if (initial == null) "Log fuel" else "Edit fill-up",
        l != null && p != null && km != null,
        onDismiss,
        onSave = {
            val bike = odo.isBlank() && fromBike
            launch {
                if (initial == null) {
                    garage.addFuel(l!!, p!!, km!!, bike)
                } else {
                    garage.updateFuel(
                        initial.copy(
                            litres = l!!,
                            costPaise = p!!,
                            odometerKm = km!!,
                            odometerFromBike =
                                bike && initial.odometerFromBike,
                        ),
                    )
                }
            }
        },
        onDelete = onDelete,
    ) {
        NumberField("Litres", litres) { litres = it }
        NumberField("Amount paid (₹)", cost) { cost = it }
        NumberField("Odometer (km)", odo, placeholder = hint?.let { "${plain(Math.round(it).toDouble())} km" }) {
            odo =
                it
        }
    }
}

/** Add an expense, or edit [initial]. */
@Composable
internal fun ExpenseForm(
    garage: GarageStore,
    initial: Expense?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    launch: (suspend () -> Unit) -> Unit,
) {
    var category by remember { mutableStateOf(initial?.category ?: ExpenseCategory.Insurance) }
    var amount by remember { mutableStateOf(initial?.let { plainRupees(it.amountPaise) }.orEmpty()) }
    var note by remember { mutableStateOf(initial?.note.orEmpty()) }
    val p = paise(amount)
    FormDialog(
        if (initial == null) "Add expense" else "Edit expense",
        p != null,
        onDismiss,
        onSave = {
            val n = note
            val c = category
            launch {
                if (initial ==
                    null
                ) {
                    garage.addExpense(c, p!!, n)
                } else {
                    garage.updateExpense(initial.copy(category = c, amountPaise = p!!, note = n))
                }
            }
        },
        onDelete = onDelete,
    ) {
        Chips(ExpenseCategory.entries, category) { category = it }
        NumberField("Amount (₹)", amount) { amount = it }
        OutlinedTextField(note, {
            note = it
        }, label = { Text("Note") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

/**
 * Log a repair or other visit, or edit any logged visit [initial]; a scheduled visit also shows
 * its checklist.
 */
@Composable
internal fun VisitForm(
    garage: GarageStore,
    initial: ServiceRecord?,
    knownKm: Double?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    launch: (suspend () -> Unit) -> Unit,
) {
    var kind by remember { mutableStateOf(initial?.kind ?: ServiceKind.Repair) }
    var odo by remember { mutableStateOf(initial?.let { plain(it.odometerKm) }.orEmpty()) }
    var cost by remember { mutableStateOf(initial?.let { plainRupees(it.costPaise) }.orEmpty()) }
    val hint = knownKm.takeIf { initial == null }
    val km = number(odo) ?: hint.takeIf { odo.isBlank() }
    val p = paise(cost)
    FormDialog(
        if (initial == null) "Log a visit" else "Edit visit",
        km != null && p != null,
        onDismiss,
        onSave = {
            val k = kind
            launch {
                if (initial == null) {
                    garage.addService(k, km!!, p!!, System.currentTimeMillis(), null)
                } else {
                    garage.updateService(initial.copy(kind = k, odometerKm = km!!, costPaise = p!!))
                }
            }
        },
        onDelete = onDelete,
    ) {
        Chips(
            if (initial ==
                null
            ) {
                ServiceKind.entries.filter { it != ServiceKind.Scheduled }
            } else {
                ServiceKind.entries
            },
            kind,
        ) { kind = it }
        NumberField("Odometer (km)", odo, placeholder = hint?.let { "${plain(Math.round(it).toDouble())} km" }) {
            odo =
                it
        }
        NumberField("Amount paid (₹)", cost) { cost = it }
        initial?.notes?.let { Muted(it, Modifier.padding(top = 8.dp)) }
    }
}
