package de.dancepilot.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import de.dancepilot.media.AudioOutputs
import de.dancepilot.media.BluetoothSpeakers

/** State of the speaker button and the speaker window. */
class SpeakerViewModel(app: Application) : AndroidViewModel(app) {
    private val outputs = AudioOutputs(app).also { it.start() }
    val bluetooth = BluetoothSpeakers(app)

    /** External outputs connected right now; checked at app start and kept up to date. */
    val external = outputs.outputs

    override fun onCleared() {
        outputs.stop()
        bluetooth.close()
    }
}
