package com.luelue.hagisk.ui.flash

import android.os.Handler
import android.os.Looper
import android.view.MenuItem
import androidx.databinding.ObservableArrayList
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.luelue.hagisk.R
import com.luelue.hagisk.arch.BaseViewModel
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.ktx.synchronized
import com.luelue.hagisk.core.ktx.timeFormatStandard
import com.luelue.hagisk.core.ktx.toTime
import com.luelue.hagisk.core.tasks.FlashZip
import com.luelue.hagisk.core.utils.MediaStoreUtils
import com.luelue.hagisk.core.utils.MediaStoreUtils.outputStream
import com.luelue.hagisk.events.SnackbarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FlashViewModel : BaseViewModel() {

    enum class State {
        FLASHING, SUCCESS, FAILED
    }

    private val _state = MutableLiveData(State.FLASHING)
    val state: LiveData<State> get() = _state

    val items = ObservableArrayList<ConsoleItem>()
    lateinit var args: FlashFragmentArgs

    private val logItems = mutableListOf<String>().synchronized()

    // Output arrives on the relay reader thread; marshal every line to main.
    private fun console(line: String) {
        Handler(Looper.getMainLooper()).post {
            items.add(ConsoleItem(line))
            logItems.add(line)
        }
    }

    fun startFlashing() {
        val (action, uri) = args

        viewModelScope.launch {
            if (action != Const.Value.FLASH_ZIP || uri == null) {
                back()
                return@launch
            }
            onResult(FlashZip(uri, ::console).exec())
        }
    }

    private fun onResult(success: Boolean) {
        _state.value = if (success) State.SUCCESS else State.FAILED
    }

    fun onMenuItemClicked(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_save -> savePressed()
        }
        return true
    }

    private fun savePressed() = withExternalRW {
        viewModelScope.launch(Dispatchers.IO) {
            val name = "hagisk_install_log_%s.log".format(
                System.currentTimeMillis().toTime(timeFormatStandard)
            )
            val file = MediaStoreUtils.getFile(name)
            file.uri.outputStream().bufferedWriter().use { writer ->
                synchronized(logItems) {
                    logItems.forEach {
                        writer.write(it)
                        writer.newLine()
                    }
                }
            }
            SnackbarEvent(file.toString()).publish()
        }
    }
}
