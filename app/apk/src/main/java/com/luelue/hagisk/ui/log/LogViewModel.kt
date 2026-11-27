package com.luelue.hagisk.ui.log

import android.system.Os
import androidx.databinding.Bindable
import androidx.lifecycle.viewModelScope
import com.luelue.hagisk.BR
import com.luelue.hagisk.arch.AsyncLoadViewModel
import com.luelue.hagisk.core.BuildConfig
import com.luelue.hagisk.core.Info
import com.luelue.hagisk.core.R
import com.luelue.hagisk.core.ktx.timeFormatStandard
import com.luelue.hagisk.core.ktx.toTime
import com.luelue.hagisk.core.repository.LogRepository
import com.luelue.hagisk.core.utils.MediaStoreUtils
import com.luelue.hagisk.core.utils.MediaStoreUtils.outputStream
import com.luelue.hagisk.databinding.bindExtra
import com.luelue.hagisk.databinding.diffList
import com.luelue.hagisk.databinding.set
import com.luelue.hagisk.events.SnackbarEvent
import com.luelue.hagisk.view.TextItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileInputStream

class LogViewModel(
    private val repo: LogRepository
) : AsyncLoadViewModel() {
    @get:Bindable
    var loading = true
        private set(value) = set(value, field, { field = it }, BR.loading)

    // --- empty view

    val itemEmpty = TextItem(R.string.log_data_none)
    val itemHagiskEmpty = TextItem(R.string.log_data_hagisk_none)

    // --- su log

    val items = diffList<SuLogRvItem>()
    val extraBindings = bindExtra {
        it.put(BR.viewModel, this)
    }

    // --- hagisk log
    val logs = diffList<LogRvItem>()
    var hagiskLogRaw = " "

    override suspend fun doLoadWork() {
        if (logs.isEmpty() && items.isEmpty()) {
            loading = true
        }

        val (newLogs, logDiff, suLogs, suDiff) = withContext(Dispatchers.Default) {
            val raw = repo.fetchHagiskLogs()
            val logPair = if (raw != hagiskLogRaw || logs.isEmpty()) {
                hagiskLogRaw = raw
                val list = raw.split('\n').map { LogRvItem(it) }
                list to logs.calculateDiff(list)
            } else {
                null to null
            }
            val suLogs = repo.fetchSuLogs().map { SuLogRvItem(it) }
            val suDiff = items.calculateDiff(suLogs)
            LogBatch(logPair.first, logPair.second, suLogs, suDiff)
        }

        if (newLogs != null && logDiff != null) {
            logs.update(newLogs, logDiff)
        }
        items.firstOrNull()?.isTop = false
        items.lastOrNull()?.isBottom = false
        items.update(suLogs, suDiff)
        items.firstOrNull()?.isTop = true
        items.lastOrNull()?.isBottom = true
        loading = false
    }

    private data class LogBatch(
        val newLogs: List<LogRvItem>?,
        val logDiff: androidx.recyclerview.widget.DiffUtil.DiffResult?,
        val suLogs: List<SuLogRvItem>,
        val suDiff: androidx.recyclerview.widget.DiffUtil.DiffResult
    )

    fun saveHagiskLog() = withExternalRW {
        viewModelScope.launch(Dispatchers.IO) {
            val filename = "hagisk_log_%s.log".format(
                System.currentTimeMillis().toTime(timeFormatStandard))
            val logFile = MediaStoreUtils.getFile(filename)
            logFile.uri.outputStream().bufferedWriter().use { file ->
                file.write("---Detected Device Info---\n\n")
                file.write("isAB=${Info.isAB}\n")
                file.write("isSAR=${Info.isSAR}\n")
                file.write("ramdisk=${Info.ramdisk}\n")
                val uname = Os.uname()
                file.write("kernel=${uname.sysname} ${uname.machine} ${uname.release} ${uname.version}\n")

                file.write("\n\n---System Properties---\n\n")
                ProcessBuilder("getprop").start()
                    .inputStream.reader().use { it.copyTo(file) }

                file.write("\n\n---Environment Variables---\n\n")
                System.getenv().forEach { (key, value) -> file.write("${key}=${value}\n") }

                file.write("\n\n---System MountInfo---\n\n")
                FileInputStream("/proc/self/mountinfo").reader().use { it.copyTo(file) }

                file.write("\n---Hagisk Logs---\n")
                file.write("${Info.env.versionString} (${Info.env.versionCode})\n\n")
                if (Info.env.isActive) file.write(hagiskLogRaw)

                file.write("\n---Manager Logs---\n")
                file.write("${BuildConfig.APP_VERSION_NAME} (${BuildConfig.APP_VERSION_CODE})\n\n")
                ProcessBuilder("logcat", "-d").start()
                    .inputStream.reader().use { it.copyTo(file) }
            }
            SnackbarEvent(logFile.toString()).publish()
        }
    }

    fun clearHagiskLog() = repo.clearHagiskLogs {
        SnackbarEvent(R.string.logs_cleared).publish()
        startLoading()
    }

    fun clearLog() = viewModelScope.launch {
        repo.clearLogs()
        SnackbarEvent(R.string.logs_cleared).publish()
        startLoading()
    }
}
