package dev.yantra.raidos.bike.link

import android.companion.AssociationInfo
import android.companion.AssociationRequest
import android.companion.BluetoothLeDeviceFilter
import android.companion.CompanionDeviceManager
import android.companion.ObservingDevicePresenceRequest
import android.content.Context
import android.content.IntentSender
import android.os.Build

/**
 * Pairs the bike through Companion Device Manager and remembers its address.
 *
 * The association lets Android wake the app when the bike comes into range, and exempts the ride
 * service from the background start limits.
 */
object BikePairing {
    private const val PREFS = "bike"
    private const val KEY_ADDRESS = "address"

    /**
     * The paired bike's Bluetooth address.
     *
     * Args:
     *     context: Any context.
     *
     * Returns:
     *     The address, or null before pairing.
     */
    fun address(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ADDRESS, null)

    /**
     * Shows the system's device picker.
     *
     * Args:
     *     context: An activity context.
     *     onChooser: Launch this with an activity result launcher to show the picker.
     *     onPaired: Called with the bike's address once the user picks it.
     *     onFailed: Called with a reason when pairing cannot start.
     */
    fun pair(
        context: Context,
        onChooser: (IntentSender) -> Unit,
        onPaired: (String) -> Unit,
        onFailed: (String) -> Unit,
    ) {
        // No service UUID filter: whether the cluster advertises it is not known yet, so the
        // picker lists nearby BLE devices and the rider picks the bike by name.
        val request =
            AssociationRequest
                .Builder()
                .addDeviceFilter(BluetoothLeDeviceFilter.Builder().build())
                .build()
        manager(context).associate(
            request,
            context.mainExecutor,
            object : CompanionDeviceManager.Callback() {
                override fun onAssociationPending(chooser: IntentSender) = onChooser(chooser)

                override fun onAssociationCreated(info: AssociationInfo) {
                    val address = info.deviceMacAddress?.toString()?.uppercase() ?: return onFailed("no device address")
                    context.getSharedPreferences(
                        PREFS,
                        Context.MODE_PRIVATE,
                    ).edit().putString(KEY_ADDRESS, address).apply()
                    observe(context, info)
                    onPaired(address)
                }

                override fun onFailure(error: CharSequence?) = onFailed(error?.toString() ?: "pairing failed")
            },
        )
    }

    private fun observe(context: Context, info: AssociationInfo) {
        val cdm = manager(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            cdm.startObservingDevicePresence(ObservingDevicePresenceRequest.Builder().setAssociationId(info.id).build())
        } else {
            @Suppress("DEPRECATION")
            cdm.startObservingDevicePresence(info.deviceMacAddress.toString())
        }
    }

    private fun manager(context: Context) = context.getSystemService(CompanionDeviceManager::class.java)
}
