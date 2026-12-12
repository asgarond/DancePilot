package de.dancepilot.media

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A Bluetooth audio device in the speaker window. */
data class Speaker(
    val address: String,
    val name: String,
    val bonded: Boolean,
    val bonding: Boolean,
    val connected: Boolean,
) {
    /** Ultimate Ears speakers, recognised by their factory names (BOOM 3, MEGABOOM, EPICBOOM, EVERBOOM ...). */
    val ultimateEars: Boolean get() = UE_NAME.containsMatchIn(name)

    private companion object {
        val UE_NAME = Regex("(^UE[ _-])|BOOM|ULTIMATE EARS", RegexOption.IGNORE_CASE)
    }
}

/**
 * Lists paired Bluetooth audio devices, searches for new ones nearby and pairs them.
 *
 * Android lets an ordinary app pair a device but not connect the audio of an already paired one (that call is a
 * system API). After pairing, Android connects the audio itself; a paired speaker that is switched on usually
 * reconnects on its own. For anything else the window offers the system Bluetooth settings.
 */
@SuppressLint("MissingPermission") // Every call that needs a permission checks [hasPermission] first.
class BluetoothSpeakers(private val context: Context) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
    private var a2dp: BluetoothA2dp? = null
    private var listening = false
    private val nearby = linkedMapOf<String, BluetoothDevice>()

    private val _speakers = MutableStateFlow<List<Speaker>>(emptyList())
    val speakers: StateFlow<List<Speaker>> = _speakers.asStateFlow()
    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()
    private val _enabled = MutableStateFlow(adapter?.isEnabled == true)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    val available: Boolean get() = adapter != null

    fun hasPermission(): Boolean = PERMISSIONS.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = intent.device() ?: return
                    val cls = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_CLASS, BluetoothClass::class.java)
                    if (isAudio(device, cls)) nearby[device.address] = device
                }
                BluetoothAdapter.ACTION_DISCOVERY_STARTED -> _scanning.value = true
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> _scanning.value = false
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    _enabled.value = adapter?.isEnabled == true
                    if (_enabled.value) {
                        connectProfile()
                        scan()
                    }
                }
            }
            refresh()
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            a2dp = proxy as BluetoothA2dp
            refresh()
        }

        override fun onServiceDisconnected(profile: Int) {
            a2dp = null
            refresh()
        }
    }

    /** Starts listening while the speaker window is open, and begins a search. */
    fun open() {
        _enabled.value = adapter?.isEnabled == true
        if (!hasPermission() || adapter == null) return
        if (!listening) {
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_FOUND)
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothDevice.ACTION_NAME_CHANGED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_STARTED)
                addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            }
            // These are system broadcasts, which reach a receiver that is not exported.
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            listening = true
        }
        connectProfile()
        refresh()
        scan()
    }

    fun close() {
        if (listening) {
            context.unregisterReceiver(receiver)
            listening = false
        }
        if (hasPermission()) adapter?.cancelDiscovery()
        _scanning.value = false
        a2dp?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        a2dp = null
    }

    fun scan() {
        val bt = adapter ?: return
        if (!hasPermission() || !bt.isEnabled) return
        if (bt.isDiscovering) bt.cancelDiscovery()
        nearby.clear()
        refresh()
        _scanning.value = bt.startDiscovery()
    }

    /** Pairs a device found nearby. Android shows its own confirmation if the device asks for one. */
    fun pair(address: String) {
        if (!hasPermission()) return
        adapter?.cancelDiscovery()
        nearby[address]?.createBond()
        refresh()
    }

    private fun connectProfile() {
        if (a2dp == null && hasPermission()) adapter?.getProfileProxy(context, profileListener, BluetoothProfile.A2DP)
    }

    private fun refresh() {
        val bt = adapter
        if (bt == null || !hasPermission() || !bt.isEnabled) {
            _speakers.value = emptyList()
            return
        }
        val connected = a2dp?.connectedDevices.orEmpty().map { it.address }.toSet()
        val bonded = bt.bondedDevices.orEmpty().filter { isAudio(it, it.bluetoothClass) || it.address in connected }
        val all = (bonded + nearby.values.filter { n -> bonded.none { it.address == n.address } })
        _speakers.value = all.map { device ->
            Speaker(
                address = device.address,
                name = device.name ?: device.address,
                bonded = device.bondState == BluetoothDevice.BOND_BONDED,
                bonding = device.bondState == BluetoothDevice.BOND_BONDING,
                connected = device.address in connected,
            )
        }.sortedWith(compareByDescending<Speaker> { it.connected }.thenByDescending { it.bonded }.thenBy { it.name.lowercase() })
    }

    private fun isAudio(device: BluetoothDevice, cls: BluetoothClass?): Boolean =
        cls?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
            Speaker(device.address, device.name.orEmpty(), false, false, false).ultimateEars

    private fun Intent.device(): BluetoothDevice? =
        IntentCompat.getParcelableExtra(this, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)

    companion object {
        /** Runtime permissions for listing, searching and pairing. */
        val PERMISSIONS: Array<String> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                // Up to Android 11 a Bluetooth search returns nothing without location access.
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            }
    }
}
