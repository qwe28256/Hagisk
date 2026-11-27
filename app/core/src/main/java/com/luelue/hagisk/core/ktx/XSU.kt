package com.luelue.hagisk.core.ktx

import com.luelue.hagisk.core.Config
import com.luelue.hagisk.core.utils.RootSh

fun reboot(reason: String = if (Config.recovery) "recovery" else "") {
    if (reason == "recovery") {
        // KEYCODE_POWER = 26, hide incorrect "Factory data reset" message
        RootSh.execDetached("/system/bin/input keyevent 26")
    }
    RootSh.execDetached("/system/bin/svc power reboot $reason || /system/bin/reboot $reason")
}
