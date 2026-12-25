package dev.yantra.raidos.bike.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager

/**
 * A paired Bluetooth device the rider can pick as the helmet intercom.
 *
 * Attributes:
 *     address: MAC address.
 *     name: Name Android shows for it.
 */
data class PairedDevice(val address: String, val name: String)

/** The helmet intercom: chosen from the phone's paired devices; Android itself keeps it connected. */
object Intercom {
    private const val PREFS = "intercom"
    private const val KEY_ADDRESS = "address"
    private const val KEY_NAME = "name"

    /** The chosen intercom, or null before setup picks one. */
    fun chosen(context: Context): PairedDevice? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val address = p.getString(KEY_ADDRESS, null) ?: return null
        return PairedDevice(address, p.getString(KEY_NAME, null) ?: address)
    }

    /** Remembers [device] as the intercom. */
    fun choose(context: Context, device: PairedDevice) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ADDRESS, device.address)
            .putString(KEY_NAME, device.name)
            .apply()

    /** Whether the Nearby devices permission that listing needs is granted. */
    fun canList(context: Context) =
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Devices paired with the phone, by name; empty without permission. */
    @SuppressLint("MissingPermission") // checked by canList
    fun paired(context: Context): List<PairedDevice> {
        if (!canList(context)) return emptyList()
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.orEmpty().map {
            PairedDevice(it.address, it.name ?: it.address)
        }.sortedBy { it.name }
    }
}
