package com.luelue.hagisk.core.utils

import android.app.ActivityManager
import com.luelue.hagisk.core.Const
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Root helpers that used to live behind a bound RootService. The service never
 * started in the hu environment, so everything here goes through [RootSh].
 */
object RootUtils {

    /**
     * Resolve the process that owns [pid]. Used to disambiguate packages that
     * share a UID when a su request comes in. /proc is read as root because the
     * requesting app's status may not be readable by our own UID.
     */
    fun getAppProcess(pid: Int): ActivityManager.RunningAppProcessInfo? {
        if (pid <= 1) return null
        val out = RootSh.exec(
            "cat /proc/$pid/status 2>/dev/null; echo '---'; cat /proc/$pid/cmdline 2>/dev/null",
            5_000
        ).text
        val uid = Regex("(?m)^Uid:\\s+(\\d+)")
            .find(out)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val cmdline = out.substringAfter("---", "").trim('\n', '\u0000', ' ')
        val name = cmdline.split('\u0000', ' ').firstOrNull { it.isNotBlank() } ?: return null
        return ActivityManager.RunningAppProcessInfo(name, pid, arrayOf(name)).apply {
            this.uid = uid
        }
    }

    suspend fun addSystemlessHosts(): Boolean = withContext(Dispatchers.IO) {
        RootSh.exec(
            """
            M=${Const.MODULE_PATH}/hosts
            mkdir -p "${'$'}M/system/etc" || exit 1
            cat > "${'$'}M/module.prop" <<'EOF'
id=hosts
name=Systemless Hosts
version=1.0
versionCode=1
author=Hagisk
description=Hagisk app built-in systemless hosts module
EOF
            [ -f "${'$'}M/system/etc/hosts" ] || cp -f /system/etc/hosts "${'$'}M/system/etc/hosts" || exit 1
            touch "${'$'}M/update"
            exit 0
            """.trimIndent(),
            10_000
        ).success
    }
}
