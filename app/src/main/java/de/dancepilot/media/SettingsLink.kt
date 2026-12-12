package de.dancepilot.media

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Bluetooth Low Energy link between two devices running DancePilot, for sending the settings.
 *
 * While the app is open, every device announces a DancePilot service and runs a small GATT server with one
 * writable "inbox". A sender looks for that service, so only devices with the app open show up, and no pairing is
 * needed. The data goes in framed writes: a header with length and sender name, the data chunks, an end mark.
 */
object SettingsLink {
    val SERVICE: UUID = UUID.fromString("7f3c2a10-5b8e-4d1a-9c6f-2e4b8d0a1c55")
    val INBOX: UUID = UUID.fromString("7f3c2a11-5b8e-4d1a-9c6f-2e4b8d0a1c55")

    const val FRAME_HEADER: Byte = 1
    const val FRAME_DATA: Byte = 2
    const val FRAME_END: Byte = 3

    /** Largest accepted transfer; the real ones are a few kilobytes. */
    const val MAX_BYTES = 2_000_000

    /** Runtime permissions for announcing, receiving and sending. */
    val PERMISSIONS: Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE,
            )
        } else {
            // Up to Android 11 a Bluetooth search returns nothing without location access.
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    fun hasPermissions(context: Context): Boolean = PERMISSIONS.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /** Settings that arrived and wait for the user's answer. */
    data class Incoming(val senderName: String, val bytes: ByteArray)

    private val _incoming = MutableStateFlow<Incoming?>(null)
    val incoming: StateFlow<Incoming?> = _incoming.asStateFlow()

    fun clearIncoming() {
        _incoming.value = null
    }

    internal fun deliver(incoming: Incoming) {
        _incoming.value = incoming
    }
}

/** The receiving side: announces the service and collects writes into the inbox. Runs while the app is open. */
@SuppressLint("MissingPermission") // start() checks the permissions.
class SettingsReceiver(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private var server: BluetoothGattServer? = null
    private var advertising = false
    private val buffers = mutableMapOf<String, Buffer>()

    private class Buffer(val name: String, val expected: Int) {
        val data = ByteArrayOutputStream(expected.coerceAtMost(SettingsLink.MAX_BYTES))
    }

    fun start() {
        val adapter = manager?.adapter ?: return
        if (server != null || !SettingsLink.hasPermissions(context) || !adapter.isEnabled) return
        val advertiser = adapter.bluetoothLeAdvertiser ?: return
        val gatt = manager.openGattServer(context, serverCallback) ?: return
        val service = BluetoothGattService(SettingsLink.SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        service.addCharacteristic(
            BluetoothGattCharacteristic(
                SettingsLink.INBOX,
                BluetoothGattCharacteristic.PROPERTY_WRITE,
                BluetoothGattCharacteristic.PERMISSION_WRITE,
            ),
        )
        gatt.addService(service)
        server = gatt
        startAdvertising(advertiser, withName = true)
    }

    fun stop() {
        if (advertising && SettingsLink.hasPermissions(context)) {
            manager?.adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
        }
        advertising = false
        runCatching { server?.close() }
        server = null
        buffers.clear()
    }

    private fun startAdvertising(advertiser: android.bluetooth.le.BluetoothLeAdvertiser, withName: Boolean) {
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder().addServiceUuid(ParcelUuid(SettingsLink.SERVICE)).build()
        // The device name goes into the scan response, so the sender can show it. A long name does not fit; then
        // the announcement goes out without it.
        val response = AdvertiseData.Builder().setIncludeDeviceName(withName).build()
        nameIncluded = withName
        advertiser.startAdvertising(settings, data, response, advertiseCallback)
    }

    private var nameIncluded = true

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            advertising = true
        }

        override fun onStartFailure(errorCode: Int) {
            advertising = false
            if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && nameIncluded && server != null) {
                manager?.adapter?.bluetoothLeAdvertiser?.let { startAdvertising(it, withName = false) }
            }
        }
    }

    private val serverCallback = object : BluetoothGattServerCallback() {
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            val ok = characteristic.uuid == SettingsLink.INBOX && value != null && value.isNotEmpty() &&
                receive(device.address, value)
            if (responseNeeded) {
                server?.sendResponse(
                    device,
                    requestId,
                    if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_FAILURE,
                    offset,
                    null,
                )
            }
        }

        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) buffers.remove(device.address)
        }
    }

    private fun receive(address: String, frame: ByteArray): Boolean {
        val body = frame.copyOfRange(1, frame.size)
        when (frame[0]) {
            SettingsLink.FRAME_HEADER -> {
                if (body.size < 4) return false
                val length = ByteBuffer.wrap(body, 0, 4).int
                if (length !in 1..SettingsLink.MAX_BYTES) return false
                val name = body.copyOfRange(4, body.size).toString(Charsets.UTF_8)
                buffers[address] = Buffer(name, length)
            }
            SettingsLink.FRAME_DATA -> {
                val buffer = buffers[address] ?: return false
                if (buffer.data.size() + body.size > buffer.expected) return false
                buffer.data.write(body)
            }
            SettingsLink.FRAME_END -> {
                val buffer = buffers.remove(address) ?: return false
                if (buffer.data.size() != buffer.expected) return false
                SettingsLink.deliver(SettingsLink.Incoming(buffer.name, buffer.data.toByteArray()))
            }
            else -> return false
        }
        return true
    }
}

/** The sending side: finds devices with DancePilot open and writes the settings into the inbox of one of them. */
@SuppressLint("MissingPermission") // Every entry point checks the permissions.
class SettingsSender(private val context: Context) {
    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    data class Found(val address: String, val name: String)

    sealed interface State {
        data object Idle : State
        data class Sending(val name: String, val percent: Int) : State
        data class Sent(val name: String) : State
        data class Failed(val name: String) : State
    }

    private val _found = MutableStateFlow<List<Found>>(emptyList())
    val found: StateFlow<List<Found>> = _found.asStateFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    val bluetoothOn: Boolean get() = manager?.adapter?.isEnabled == true

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val address = result.device.address
            val name = result.scanRecord?.deviceName?.takeIf { it.isNotBlank() }
                ?: result.device.name?.takeIf { it.isNotBlank() }
                ?: "DancePilot (${address.takeLast(5)})"
            val list = _found.value.filterNot { it.address == address } + Found(address, name)
            _found.value = list.sortedBy { it.name.lowercase() }
        }

        override fun onScanFailed(errorCode: Int) {
            _scanning.value = false
        }
    }

    fun scan() {
        val scanner = manager?.adapter?.takeIf { it.isEnabled }?.bluetoothLeScanner ?: return
        if (!SettingsLink.hasPermissions(context)) return
        stopScan()
        _found.value = emptyList()
        val filter = ScanFilter.Builder().setServiceUuid(ParcelUuid(SettingsLink.SERVICE)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        scanner.startScan(listOf(filter), settings, scanCallback)
        _scanning.value = true
        // A search runs for half a minute, as the Bluetooth window does.
        main.postDelayed(stopRunnable, 30_000)
    }

    private val stopRunnable = Runnable { stopScan() }

    fun stopScan() {
        main.removeCallbacks(stopRunnable)
        if (_scanning.value && SettingsLink.hasPermissions(context)) {
            manager?.adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        }
        _scanning.value = false
    }

    fun resetState() {
        _state.value = State.Idle
    }

    /** Sends [payload] to [target]. The receiver then decides what to take over. */
    fun send(target: Found, payload: ByteArray) {
        val adapter = manager?.adapter ?: return
        if (!SettingsLink.hasPermissions(context)) return
        stopScan()
        val ownName = runCatching { adapter.name }.getOrNull().orEmpty().ifBlank { "DancePilot" }
        val device = adapter.getRemoteDevice(target.address)
        _state.value = State.Sending(target.name, 0)
        var frames: List<ByteArray> = emptyList()
        var next = 0
        var finished = false

        fun finish(gatt: BluetoothGatt, result: State) {
            if (finished) return
            finished = true
            main.removeCallbacksAndMessages(gatt)
            _state.value = result
            runCatching { gatt.disconnect() }
            main.postDelayed({ runCatching { gatt.close() } }, 500)
        }

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                when {
                    newState == BluetoothProfile.STATE_CONNECTED -> gatt.requestMtu(517)
                    newState == BluetoothProfile.STATE_DISCONNECTED -> finish(gatt, State.Failed(target.name))
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                // One write carries MTU minus 3 bytes of protocol, but never more than 512 bytes (the longest
                // attribute value Bluetooth allows); one of them is the frame type.
                val usable = minOf((if (status == BluetoothGatt.GATT_SUCCESS) mtu else 23) - 3, 512)
                val chunk = usable - 1
                frames = frames(payload, ownName, chunk)
                gatt.discoverServices()
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                val inbox = gatt.getService(SettingsLink.SERVICE)?.getCharacteristic(SettingsLink.INBOX)
                if (inbox == null) finish(gatt, State.Failed(target.name)) else write(gatt, inbox)
            }

            override fun onCharacteristicWrite(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    finish(gatt, State.Failed(target.name))
                    return
                }
                next++
                if (next >= frames.size) {
                    finish(gatt, State.Sent(target.name))
                } else {
                    _state.value = State.Sending(target.name, next * 100 / frames.size)
                    write(gatt, characteristic)
                }
            }

            private fun write(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                val frame = frames[next]
                val type = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                val started = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(characteristic, frame, type) == BluetoothGatt.GATT_SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        run {
                            characteristic.writeType = type
                            characteristic.value = frame
                            gatt.writeCharacteristic(characteristic)
                        }
                    }
                }.getOrDefault(false)
                if (!started) finish(gatt, State.Failed(target.name))
            }
        }
        val gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        // Give up after 30 s, for example when the other device went out of range.
        main.postAtTime({ finish(gatt, State.Failed(target.name)) }, gatt, android.os.SystemClock.uptimeMillis() + 30_000)
    }

    private fun frames(payload: ByteArray, name: String, chunk: Int): List<ByteArray> {
        val nameBytes = name.toByteArray(Charsets.UTF_8).let { it.copyOf(minOf(it.size, (chunk - 4).coerceAtLeast(0))) }
        val header = ByteBuffer.allocate(1 + 4 + nameBytes.size)
            .put(SettingsLink.FRAME_HEADER).putInt(payload.size).put(nameBytes).array()
        val data = (payload.indices step chunk).map { start ->
            byteArrayOf(SettingsLink.FRAME_DATA) + payload.copyOfRange(start, minOf(payload.size, start + chunk))
        }
        return listOf(header) + data + listOf(byteArrayOf(SettingsLink.FRAME_END))
    }
}
