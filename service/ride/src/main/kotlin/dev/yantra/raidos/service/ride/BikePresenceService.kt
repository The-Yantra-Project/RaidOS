package dev.yantra.raidos.service.ride

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.os.Build
import androidx.annotation.RequiresApi

/** Android calls this when the paired bike comes into or leaves Bluetooth range. */
class BikePresenceService : CompanionDeviceService() {
    @Deprecated("Android 15 and older; Android 16 calls onDevicePresenceEvent")
    override fun onDeviceAppeared(info: AssociationInfo) = RideService.connect(this)

    @Deprecated("Android 15 and older; Android 16 calls onDevicePresenceEvent")
    override fun onDeviceDisappeared(info: AssociationInfo) = RideService.bikeGone(this)

    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        when (event.event) {
            DevicePresenceEvent.EVENT_BLE_APPEARED, DevicePresenceEvent.EVENT_BT_CONNECTED -> RideService.connect(this)
            DevicePresenceEvent.EVENT_BLE_DISAPPEARED -> RideService.bikeGone(this)
        }
    }
}
