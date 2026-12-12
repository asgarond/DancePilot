package de.dancepilot.ui

import android.app.Application
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.dancepilot.R
import de.dancepilot.data.SettingsExchange
import de.dancepilot.domain.ImportMode
import de.dancepilot.domain.ImportPlan
import de.dancepilot.domain.SettingsBundle
import de.dancepilot.media.SettingsLink
import de.dancepilot.media.SettingsSender
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Moving the user's settings between devices: by Bluetooth, or as a file. Lives as long as the activity. */
class TransferViewModel(app: Application) : AndroidViewModel(app) {
    val sender = SettingsSender(app)
    private val exchange = SettingsExchange(app)

    /** Settings that arrived (by Bluetooth or from a file) and wait for the user's answer. */
    data class Pending(val source: String, val bundle: SettingsBundle)

    val pending = MutableStateFlow<Pending?>(null)

    /** What the last import changed, shown once. */
    val result = MutableStateFlow<ImportPlan?>(null)

    /** A short note for the user, shown once. */
    val note = MutableStateFlow<Int?>(null)

    init {
        viewModelScope.launch {
            SettingsLink.incoming.filterNotNull().collect { incoming ->
                SettingsLink.clearIncoming()
                val bundle = withContext(Dispatchers.Default) { runCatching { SettingsBundle.fromBytes(incoming.bytes) }.getOrNull() }
                if (bundle == null) note.value = R.string.transfer_broken else pending.value = Pending(incoming.senderName, bundle)
            }
        }
    }

    fun send(target: SettingsSender.Found) {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { exchange.export().toBytes() }
            sender.send(target, bytes)
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val text = exchange.export().encode()
                    getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use {
                        it.write(text.toByteArray(Charsets.UTF_8))
                    }
                }.isSuccess
            }
            note.value = if (ok) R.string.export_done else R.string.export_failed
        }
    }

    fun importFrom(uri: Uri, @StringRes sourceName: Int = R.string.transfer_source_file) {
        viewModelScope.launch {
            val bundle = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        SettingsBundle.decode(input.readBytes().toString(Charsets.UTF_8))
                    }
                }.getOrNull()
            }
            if (bundle == null) {
                note.value = R.string.transfer_broken
            } else {
                pending.value = Pending(getApplication<Application>().getString(sourceName), bundle)
            }
        }
    }

    /** The user's answer to [pending]; null declines. */
    fun answer(mode: ImportMode?) {
        val waiting = pending.value ?: return
        pending.value = null
        if (mode == null) return
        viewModelScope.launch { result.value = exchange.import(waiting.bundle, mode) }
    }
}
