package dev.yantra.raidos.bike.link

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import dev.yantra.raidos.bike.protocol.BikeFrame
import dev.yantra.raidos.bike.protocol.SmartXonnect
import java.time.LocalDateTime
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Where the link to the bike is. */
enum class LinkState {
    /** Not trying to connect. */
    Off,

    /** Connecting or setting up the GATT session. */
    Connecting,

    /** Waiting inside Android's Bluetooth stack for the bike to come back (ignition off). */
    Waiting,

    /** Connected, notifications on, phone status flowing. */
    Ready,
}

/**
 * A frame from the bike with its arrival time.
 *
 * Attributes:
 *     atMs: Arrival time, epoch milliseconds.
 */
data class TimedFrame(val atMs: Long, val frame: BikeFrame)

/** Fast connect attempts before handing the wait to Android's Bluetooth stack. */
private const val FAST_TRIES = 3

private const val RETRY_MS = 4_000L

/** A write with no callback after this long is treated as done, so one lost write never stalls the queue. */
private const val WRITE_TIMEOUT_MS = 1_000L

/**
 * GATT client for the SmartXonnect cluster.
 *
 * All state lives on the main thread; GATT callbacks are posted there. Writes go out one at a time.
 * After a working link drops (usually ignition off), it goes straight to `autoConnect`, which waits
 * in the Bluetooth stack and reconnects within seconds of the bike coming back.
 *
 * Args:
 *     context: Any context; the application context is kept.
 */
@SuppressLint("MissingPermission") // connect() checks BLUETOOTH_CONNECT before any GATT call
class BikeLink(context: Context) {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val _state = MutableStateFlow(LinkState.Off)
    private val _frames =
        MutableSharedFlow<TimedFrame>(extraBufferCapacity = 64, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private var address: String? = null
    private var gatt: BluetoothGatt? = null
    private var write: BluetoothGattCharacteristic? = null
    private var failures = 0
    private val queue = ArrayDeque<ByteArray>()
    private var writing = false

    /** Current link state. */
    val state: StateFlow<LinkState> = _state.asStateFlow()

    /** Decoded frames from the bike, while [state] is [LinkState.Ready]. */
    val frames: SharedFlow<TimedFrame> = _frames

    /** Whether the Bluetooth permission the link needs is granted. */
    fun hasPermission(): Boolean = appContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED

    /**
     * Connects to the bike and keeps reconnecting until [disconnect].
     *
     * Args:
     *     bikeAddress: The bike's Bluetooth address.
     */
    fun connect(bikeAddress: String) {
        main.post {
            if (!hasPermission() || (address == bikeAddress && _state.value != LinkState.Off)) return@post
            close()
            address = bikeAddress
            failures = 0
            open()
        }
    }

    /** Drops the link and stops reconnecting. */
    fun disconnect() {
        main.post {
            address = null
            close()
            _state.value = LinkState.Off
        }
    }

    /**
     * Queues a frame for the bike; dropped when the link is not ready.
     *
     * Args:
     *     frame: A 20-byte frame.
     */
    fun send(frame: ByteArray) {
        main.post {
            if (_state.value != LinkState.Ready) return@post
            queue.addLast(frame)
            pump()
        }
    }

    private fun open() {
        val target = address ?: return
        val device =
            try {
                appContext.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(target)
            } catch (_: IllegalArgumentException) {
                _state.value = LinkState.Off
                return
            }
        val background = failures >= FAST_TRIES
        _state.value = if (background) LinkState.Waiting else LinkState.Connecting
        gatt = device.connectGatt(appContext, background, callback, BluetoothDevice.TRANSPORT_LE)
    }

    private fun close() {
        main.removeCallbacks(retry)
        main.removeCallbacks(status)
        main.removeCallbacks(writeTimeout)
        queue.clear()
        writing = false
        write = null
        gatt?.let {
            it.disconnect()
            it.close()
        }
        gatt = null
    }

    private fun onDropped() {
        val wasReady = _state.value == LinkState.Ready
        close()
        if (address == null) return
        if (wasReady) failures = FAST_TRIES else failures++
        if (failures >= FAST_TRIES) {
            open()
        } else {
            _state.value = LinkState.Connecting
            main.postDelayed(retry, RETRY_MS)
        }
    }

    private fun onServices(g: BluetoothGatt) {
        val service = g.getService(SmartXonnect.SERVICE)
        val w = service?.getCharacteristic(SmartXonnect.WRITE)
        val n = service?.getCharacteristic(SmartXonnect.NOTIFY)
        val cccd = n?.getDescriptor(SmartXonnect.CCCD)
        if (w == null || n == null || cccd == null) {
            g.disconnect()
            return
        }
        write = w
        g.setCharacteristicNotification(n, true)
        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
    }

    private fun onReady() {
        failures = 0
        _state.value = LinkState.Ready
        sendStatus()
    }

    private fun sendStatus() {
        if (_state.value != LinkState.Ready) return
        val pct = appContext.getSystemService(
            BatteryManager::class.java,
        ).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        queue.addLast(SmartXonnect.phoneStatus(if (pct < 0) 5 else (pct + 10) / 20, LocalDateTime.now()))
        pump()
        main.postDelayed(status, SmartXonnect.STATUS_EVERY_MS)
    }

    private val retry = Runnable { open() }
    private val status = Runnable { sendStatus() }

    private fun pump() {
        val g = gatt ?: return
        val c = write ?: return
        if (writing) return
        val frame = queue.removeFirstOrNull() ?: return
        val type =
            if (c.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0) {
                BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            } else {
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            }
        // A refused write (stack busy) is dropped; the timeout below moves on to the next frame, and
        // phone status goes out again within 2 s anyway.
        try {
            g.writeCharacteristic(c, frame, type)
        } catch (_: RuntimeException) {
            // The Bluetooth service died, for example Bluetooth was switched off: treat it as a drop.
            onDropped()
            return
        }
        writing = true
        main.postDelayed(writeTimeout, WRITE_TIMEOUT_MS)
    }

    private val writeTimeout = Runnable { onWritten() }

    private fun onWritten() {
        main.removeCallbacks(writeTimeout)
        writing = false
        pump()
    }

    private val callback =
        object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                main.post {
                    if (g != gatt) return@post
                    when (newState) {
                        BluetoothProfile.STATE_CONNECTED -> g.requestMtu(SmartXonnect.MTU)
                        BluetoothProfile.STATE_DISCONNECTED -> onDropped()
                    }
                }
            }

            override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
                main.post { if (g == gatt) g.discoverServices() }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                main.post { if (g == gatt) onServices(g) }
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
                main.post {
                    if (g != gatt) return@post
                    if (status == BluetoothGatt.GATT_SUCCESS) onReady() else g.disconnect()
                }
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
                main.post { if (g == gatt) onWritten() }
            }

            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                val at = System.currentTimeMillis()
                SmartXonnect.decode(value)?.let { _frames.tryEmit(TimedFrame(at, it)) }
            }
        }
}
