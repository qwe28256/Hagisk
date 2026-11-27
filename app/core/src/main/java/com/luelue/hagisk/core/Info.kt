package com.luelue.hagisk.core

import android.app.KeyguardManager
import android.os.Build
import androidx.lifecycle.MutableLiveData
import com.luelue.hagisk.StubApk
import com.luelue.hagisk.core.ktx.getProperty
import com.luelue.hagisk.core.utils.RootSh

val isRunningAsStub get() = Info.stub != null

object Info {

    var stub: StubApk.Data? = null

    var isRooted = false
    var noDataExec = false
    var patchBootVbmeta = false

    @JvmStatic var env = Env()
        private set
    @JvmStatic var isSAR = false
        private set
    var legacySAR = false
        private set
    var isAB = false
        private set
    var slot = ""
        private set
    var isVendorBoot = false
        private set
    @JvmField val isZygiskEnabled = System.getenv("ZYGISK_ENABLED") == "1"
    @JvmStatic val isFDE get() = crypto == "block"
    @JvmStatic var ramdisk = false
        private set
    private var crypto = ""

    val isEmulator =
        Build.DEVICE.contains("vsoc")
            || getProperty("ro.kernel.qemu", "0") == "1"
            || getProperty("ro.boot.qemu", "0") == "1"

    val isConnected = MutableLiveData(false)

    val showSuperUser: Boolean get() {
        return env.isActive && (Const.USER_ID == 0
                || Config.suMultiuserMode == Config.Value.MULTIUSER_MODE_USER)
    }

    val isDeviceSecure get() =
        AppContext.getSystemService(KeyguardManager::class.java).isDeviceSecure

    class Env(
        val versionString: String = "",
        val isDebug: Boolean = false,
        code: Int = -1
    ) {
        val versionCode = when {
            code < Const.Version.MIN_VERCODE -> -1
            isRooted -> code
            else -> -1
        }
        val isUnsupported = code > 0 && code < Const.Version.MIN_VERCODE
        val isActive = versionCode > 0
    }

    fun updateEnvFast(versionString: String, isDebug: Boolean, code: Int) {
        isRooted = true
        env = Env(versionString, isDebug, code)
    }

    fun init() {
        if (!RootSh.exec("id", 5_000).text.contains("uid=0"))
            return

        isRooted = true
        val v = RootSh.exec("hagisk -v", 5_000).out.firstOrNull()?.trim().orEmpty()
            .split(":")
        val code = runCatching {
            RootSh.exec("hagisk -V", 5_000).text.trim().toInt()
        }.getOrDefault(-1)
        // Keep a previously probed env when the daemon cannot answer yet.
        if (code > 0) {
            env = Env(v.getOrElse(0) { "" }, v.size >= 3 && v[2] == "D", code)
        }
        Config.denyList = RootSh.exec("hagisk --denylist status", 5_000).success

        val map = mutableMapOf<String, String>()
        RootSh.exec(
            ". /data/adb/hagisk/app_functions.sh 2>/dev/null; app_init",
            8_000
        ).out.forEach { line ->
            val split = line.split("=")
            if (split.size >= 2) {
                map[split[0]] = split[1]
            }
        }

        fun getVar(name: String) = map[name] ?: ""
        fun getBool(name: String) = map[name].toBoolean()

        isSAR = getBool("SYSTEM_AS_ROOT")
        ramdisk = getBool("RAMDISKEXIST")
        isAB = getBool("ISAB")
        patchBootVbmeta = getBool("PATCHVBMETAFLAG")
        crypto = getVar("CRYPTOTYPE")
        slot = getVar("SLOT")
        legacySAR = getBool("LEGACYSAR")
        isVendorBoot = getBool("VENDORBOOT")

        // Default presets
        Config.recovery = getBool("RECOVERYMODE")
        Config.keepVerity = getBool("KEEPVERITY")
        Config.keepEnc = getBool("KEEPFORCEENCRYPT")
    }
}
