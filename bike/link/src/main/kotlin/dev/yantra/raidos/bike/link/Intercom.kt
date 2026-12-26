package dev.yantra.raidos.bike.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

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

    /**
     * Whether the chosen intercom is connected to the phone, updated as it connects and drops.
     *
     * Returns:
     *     A flow that emits false when no intercom is chosen or Bluetooth access is missing.
     */
    @SuppressLint("MissingPermission") // checked by canList
    fun connected(context: Context): Flow<Boolean> = callbackFlow {
        val address = chosen(context)?.address
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (address == null || adapter == null || !canList(context)) {
            trySend(false)
            awaitClose()
            return@callbackFlow
        }
        var headset: BluetoothProfile? = null
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                headset = proxy
                trySend(proxy.connectedDevices.any { it.address == address })
            }

            override fun onServiceDisconnected(profile: Int) = Unit
        }
        adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                if (device?.address == address) trySend(intent.action == BluetoothDevice.ACTION_ACL_CONNECTED)
            }
        }
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        awaitClose {
            context.unregisterReceiver(receiver)
            headset?.let { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        }
    }.distinctUntilChanged()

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
