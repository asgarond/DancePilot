package de.dancepilot.media

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An audio output outside the device: a Bluetooth speaker (Ultimate Ears included), a cable or USB audio. */
data class ExternalOutput(val name: String, val bluetooth: Boolean)

/**
 * Watches which external audio outputs are connected. Needs no permission: Android lists the outputs through the
 * AudioManager and reports changes, so the state is right at app start and follows later connects and disconnects.
 */
class AudioOutputs(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val _outputs = MutableStateFlow(read())
    val outputs: StateFlow<List<ExternalOutput>> = _outputs.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            _outputs.value = read()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            _outputs.value = read()
        }
    }

    fun start() = audio.registerAudioDeviceCallback(callback, main)

    fun stop() = audio.unregisterAudioDeviceCallback(callback)

    private fun read(): List<ExternalOutput> =
        audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.type in BLUETOOTH_TYPES || it.type in WIRED_TYPES }
            .map { ExternalOutput(it.productName?.toString().orEmpty(), it.type in BLUETOOTH_TYPES) }
            // A device can show up once per route (for example two LE audio sinks of one speaker).
            .distinct()

    private companion object {
        // Bluetooth SCO is left out on purpose: it is the phone-call route and comes with any headset.
        val BLUETOOTH_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_SPEAKER,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLE_BROADCAST,
            AudioDeviceInfo.TYPE_HEARING_AID,
        )
        val WIRED_TYPES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_LINE_ANALOG,
            AudioDeviceInfo.TYPE_LINE_DIGITAL,
            AudioDeviceInfo.TYPE_AUX_LINE,
            AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_ACCESSORY,
        )
    }
}
