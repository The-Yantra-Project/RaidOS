package dev.yantra.raidos.bridge.sos

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.yantra.raidos.core.designsystem.IconTile
import dev.yantra.raidos.core.designsystem.RaidCard
import dev.yantra.raidos.core.designsystem.RaidColors
import dev.yantra.raidos.core.designsystem.RaidIcons
import dev.yantra.raidos.data.repo.DataLayer
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val ROW_HEIGHT = 64.dp
private val SOS_PERMISSIONS = arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE)

private data class Contact(val name: String, val phone: String)

/**
 * Emergency contacts: one row each with delete and a drag handle, the first row first in line;
 * add from the contact book, or type a number. Every change is saved at once; used in Settings and setup.
 *
 * Args:
 *     data: Storage.
 */
@Composable
fun EmergencyContactsCard(data: DataLayer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts = remember { mutableStateListOf<Contact>() }
    var typing by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf<Contact?>(null) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }

    LaunchedEffect(Unit) { contacts.addAll(data.emergencyContacts().map { Contact(it.name, it.phone) }) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        note =
            if (granted.values.all { it }) null else "Without SMS and Phone permission SOS cannot text your contacts."
    }
    val save = {
        scope.launch {
            data.setEmergencyContacts(contacts.map { it.name to it.phone })
            val saved = data.emergencyContacts().map { Contact(it.name, it.phone) }
            contacts.clear()
            contacts.addAll(saved)
        }
    }
    val add = { name: String, phone: String ->
        if (phone.any { it.isDigit() }) {
            contacts.add(Contact(name.trim(), phone))
            save()
            if (SOS_PERMISSIONS.any { context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
                ask.launch(SOS_PERMISSIONS)
            }
        }
    }
    // The phone picker grants read access to the one number picked, so no contacts permission is needed.
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val uri = r.data?.data ?: return@rememberLauncherForActivityResult
        context.contentResolver.query(uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
            if (it.moveToFirst()) add(it.getString(0).orEmpty(), it.getString(1).orEmpty())
        }
    }
    val move = { from: Int, to: Int ->
        if (to in contacts.indices && from != to) {
            contacts.add(to, contacts.removeAt(from))
            true
        } else {
            false
        }
    }

    RaidCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(RaidIcons.Phone, RaidColors.Sos)
            Text(
                "SOS texts your location to these contacts, top first. Drag to change the order.",
                color = RaidColors.TextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Column(Modifier.padding(top = 10.dp)) {
            if (contacts.isEmpty()) {
                Text("No contacts yet.", color = RaidColors.TextMuted, fontSize = 14.sp)
            }
            contacts.forEachIndexed { i, c ->
                key(c.phone) {
                    val lifted = dragging == c
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(ROW_HEIGHT)
                            .zIndex(if (lifted) 1f else 0f)
                            .graphicsLayer { translationY = if (lifted) dragY else 0f }
                            .background(
                                if (lifted) RaidColors.SurfaceRaised else RaidColors.Surface,
                                RoundedCornerShape(12.dp),
                            )
                            .semantics(mergeDescendants = true) {
                                customActions = listOf(
                                    CustomAccessibilityAction("Move up") { move(i, i - 1).also { if (it) save() } },
                                    CustomAccessibilityAction("Move down") { move(i, i + 1).also { if (it) save() } },
                                )
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            RaidIcons.Drag,
                            contentDescription = "Drag to reorder",
                            tint = RaidColors.TextMuted,
                            modifier = Modifier
                                .size(48.dp)
                                .padding(12.dp)
                                .pointerInput(c.phone) {
                                    detectDragGestures(
                                        onDragStart = {
                                            dragging = c
                                            dragY = 0f
                                        },
                                        onDrag = { change, amount ->
                                            change.consume()
                                            dragY += amount.y
                                            val from = contacts.indexOf(c)
                                            val to = (from + (dragY / rowPx).roundToInt()).coerceIn(
                                                0,
                                                contacts.lastIndex,
                                            )
                                            if (move(from, to)) dragY -= (to - from) * rowPx
                                        },
                                        onDragEnd = {
                                            dragging = null
                                            dragY = 0f
                                            save()
                                        },
                                        onDragCancel = {
                                            dragging = null
                                            dragY = 0f
                                        },
                                    )
                                },
                        )
                        Text(
                            "${i + 1}",
                            color = if (i == 0) RaidColors.Sos else RaidColors.TextMuted,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(end = 10.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = RaidColors.Text, fontSize = 15.sp, maxLines = 1)
                            if (c.name != c.phone) Text(c.phone, color = RaidColors.TextMuted, fontSize = 13.sp)
                        }
                        IconButton(onClick = {
                            contacts.remove(c)
                            save()
                        }) {
                            Icon(RaidIcons.Trash, contentDescription = "Remove ${c.name}", tint = RaidColors.Sos)
                        }
                    }
                }
            }
        }
        typing?.let { number ->
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { typing = it },
                    label = { Text("Phone number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        add("", number)
                        typing = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RaidColors.Accent,
                        contentColor = RaidColors.OnAccent,
                    ),
                    modifier = Modifier.padding(start = 8.dp).heightIn(min = 48.dp),
                ) { Text("Add") }
            }
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    try {
                        pick.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI))
                    } catch (_: ActivityNotFoundException) {
                        note = "No contacts app found. Type the number instead."
                        typing = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = RaidColors.Accent,
                    contentColor = RaidColors.OnAccent,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(RaidIcons.Contacts, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("From contacts", modifier = Modifier.padding(start = 6.dp))
            }
            OutlinedButton(onClick = { typing = "" }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Type a number")
            }
        }
        note?.let { Text(it, color = RaidColors.TextMuted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}
