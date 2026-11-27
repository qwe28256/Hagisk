package com.luelue.hagisk.ui.module

import android.view.MenuItem
import androidx.databinding.ObservableArrayList
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.luelue.hagisk.R
import com.luelue.hagisk.arch.BaseViewModel
import com.luelue.hagisk.core.ktx.synchronized
import com.luelue.hagisk.core.ktx.timeFormatStandard
import com.luelue.hagisk.core.ktx.toTime
import com.luelue.hagisk.core.utils.MediaStoreUtils
import com.luelue.hagisk.core.utils.MediaStoreUtils.outputStream
import com.luelue.hagisk.core.utils.RootSh
import com.luelue.hagisk.events.SnackbarEvent
import com.luelue.hagisk.ui.flash.ConsoleItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActionViewModel : BaseViewModel() {

    enum class State {
        RUNNING, SUCCESS, FAILED
    }

    private val _state = MutableLiveData(State.RUNNING)
    val state: LiveData<State> get() = _state

    val items = ObservableArrayList<ConsoleItem>()
    lateinit var args: ActionFragmentArgs

    private val logItems = mutableListOf<String>().synchronized()

    fun startRunAction() = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            RootSh.exec(
                ". /data/adb/hagisk/app_functions.sh 2>/dev/null; run_action '${args.id}'",
                10 * 60 * 1000
            )
        }
        result.out.forEach {
            items.add(ConsoleItem(it))
            logItems.add(it)
        }
        onResult(result.success)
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
            val name = "%s_action_log_%s.log".format(
                args.name,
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
