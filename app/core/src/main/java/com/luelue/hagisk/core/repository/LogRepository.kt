package com.luelue.hagisk.core.repository

import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.Info
import com.luelue.hagisk.core.data.SuLogDao
import com.luelue.hagisk.core.model.su.SuLog
import com.luelue.hagisk.core.utils.RootSh


class LogRepository(
    private val logDao: SuLogDao
) {

    suspend fun fetchSuLogs() = logDao.fetchAll()

    suspend fun fetchHagiskLogs(): String {
        val script = if (Info.env.isActive) {
            "cat ${Const.HAGISK_LOG} 2>/dev/null || logcat -d -t 500 -s Hagisk"
        } else {
            "logcat -d -t 500"
        }
        return RootSh.execSuspend(script, 8_000).text
    }

    suspend fun clearLogs() = logDao.deleteAll()

    fun clearHagiskLogs(cb: (Boolean) -> Unit) {
        Thread {
            cb(RootSh.exec("echo -n > ${Const.HAGISK_LOG}", 5_000).success)
        }.apply {
            isDaemon = true
            start()
        }
    }

    suspend fun insert(log: SuLog) = logDao.insert(log)

}
