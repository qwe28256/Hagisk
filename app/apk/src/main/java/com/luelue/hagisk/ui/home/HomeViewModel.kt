package com.luelue.hagisk.ui.home

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.net.toUri
import androidx.databinding.Bindable
import androidx.lifecycle.viewModelScope
import com.luelue.hagisk.BR
import com.luelue.hagisk.R
import com.luelue.hagisk.arch.ActivityExecutor
import com.luelue.hagisk.arch.AsyncLoadViewModel
import com.luelue.hagisk.arch.ContextExecutor
import com.luelue.hagisk.arch.UIActivity
import com.luelue.hagisk.arch.ViewEvent
import com.luelue.hagisk.core.AppContext
import com.luelue.hagisk.core.BuildConfig
import com.luelue.hagisk.core.Config
import com.luelue.hagisk.core.Info
import com.luelue.hagisk.core.ktx.toast
import com.luelue.hagisk.core.utils.RootSh
import com.luelue.hagisk.databinding.bindExtra
import com.luelue.hagisk.databinding.set
import com.luelue.hagisk.events.SnackbarEvent
import com.luelue.hagisk.utils.asText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit
import com.luelue.hagisk.core.R as CoreR

class HomeViewModel : AsyncLoadViewModel() {

    enum class State {
        LOADING, INVALID, OUTDATED, UP_TO_DATE
    }

    val hagiskTitleBarrierIds =
        intArrayOf(R.id.home_hagisk_icon, R.id.home_hagisk_title, R.id.home_hagisk_button)
    val appTitleBarrierIds =
        intArrayOf(R.id.home_manager_icon, R.id.home_manager_title, R.id.home_manager_button)

    @get:Bindable
    var isNoticeVisible = Config.safetyNotice
        set(value) = set(value, field, { field = it }, BR.noticeVisible)

    val isHagiskActive
        @Bindable get() = Info.env.isActive

    val hagiskState
        get() = when {
            Info.isRooted && Info.env.isUnsupported -> State.OUTDATED
            !Info.env.isActive -> State.INVALID
            Info.env.versionCode < BuildConfig.APP_VERSION_CODE -> State.OUTDATED
            else -> State.UP_TO_DATE
        }

    @get:Bindable
    var appState = State.LOADING
        set(value) = set(value, field, { field = it }, BR.appState)

    val hagiskInstalledVersion
        get() = Info.env.run {
            if (isActive)
                ("$versionString ($versionCode)" + if (isDebug) " (D)" else "").asText()
            else
                CoreR.string.not_available.asText()
        }

    @get:Bindable
    var managerRemoteVersion = CoreR.string.loading.asText()
        set(value) = set(value, field, { field = it }, BR.managerRemoteVersion)

    val managerInstalledVersion
        get() = "${BuildConfig.APP_VERSION_NAME} (${BuildConfig.APP_VERSION_CODE})" +
            if (BuildConfig.DEBUG) " (D)" else ""

    @get:Bindable
    var stateManagerProgress = 0
        set(value) = set(value, field, { field = it }, BR.stateManagerProgress)

    val extraBindings = bindExtra {
        it.put(BR.viewModel, this)
    }

    companion object {
        private var checkedEnv = false
    }

    override suspend fun doLoadWork() {
        appState = State.UP_TO_DATE
        managerRemoteVersion = managerInstalledVersion.asText()
        if (!Info.env.isActive) {
            val detected = withContext(Dispatchers.IO) {
                runCatching {
                    // Non-root `hagisk` is rejected by the daemon client check,
                    // so query through the root relay instead.
                    val lines = RootSh.exec("hagisk -v && hagisk -V", 5_000).out
                    if (lines.size >= 2) {
                        val v = lines[0].trim().split(":")
                        val code = lines[1].trim().toIntOrNull() ?: -1
                        if (code > 0 && v.isNotEmpty()) {
                            Info.updateEnvFast(v[0], v.size >= 3 && v[2] == "D", code)
                            true
                        } else false
                    } else false
                }.getOrDefault(false)
            }
            if (detected) {
                RootSh.invalidate()
                withContext(Dispatchers.IO) { Info.init() }
                Info.isConnected.value = true
                notifyChange()
            }
        }
    }

    override fun onNetworkChanged(network: Boolean) {
        notifyChange()
    }

    fun onLinkPressed(link: String) = object : ViewEvent(), ContextExecutor {
        override fun invoke(context: Context) {
            val intent = Intent(Intent.ACTION_VIEW, link.toUri())
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                context.toast(CoreR.string.open_link_failed_toast, Toast.LENGTH_SHORT)
            }
        }
    }.publish()

    @get:Bindable
    var isLaunching = false
        set(value) = set(value, field, { field = it }, BR.launching)

    @get:Bindable
    var launchLog = ""
        set(value) = set(value, field, { field = it }, BR.launchLog)

    private fun appendLog(line: String) {
        val next = if (launchLog.isEmpty()) line else "$launchLog\n$line"
        launchLog = next
    }

    fun onDeletePressed() {
        SnackbarEvent("Hagisk 已禁用卸载/写分区功能").publish()
    }

    fun onManagerPressed() {}

    fun onHagiskPressed() {
        if (isLaunching) return
        isLaunching = true
        launchLog = ""
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) { runExploitAndStartDaemon() }
            isLaunching = false
            notifyChange()
            object : ViewEvent(), ActivityExecutor {
                override fun invoke(activity: UIActivity<*>) {
                    activity.invalidateOptionsMenu()
                }
            }.publish()
            SnackbarEvent(msg).publish()
        }
    }

    private suspend fun logStep(msg: String) = withContext(Dispatchers.Main) {
        appendLog(msg)
    }

    private suspend fun runExploitAndStartDaemon(): String {
        val nativeDir = AppContext.applicationInfo.nativeLibraryDir
        val devHu = File("/dev/.hagisk_dev/hu")
        val huBin = if (devHu.canExecute()) devHu.absolutePath else File(nativeDir, "libhu.so").absolutePath
        val expLib = File(nativeDir, "libexp.so").absolutePath
        val libHagisk = File(nativeDir, "libhagisk.so").absolutePath
        val libBusybox = File(nativeDir, "libbusybox.so").absolutePath
        val myUid = android.os.Process.myUid()

        // Export bundled runtime files so the setup script can deploy them into
        // /data/adb/hagisk:
        //  - stub.apk: the daemon learns its trusted manager cert from it during
        //    post-fs-data. Without it trusted_cert stays empty and check_orig
        //    rejects the manager ("APK signature mismatch").
        //  - busybox: setup_hagisk_env aborts post-fs-data if it is missing.
        //  - util_functions.sh: module_installer.sh sources it, otherwise every
        //    module installation fails with "Please install Hagisk v20.4+".
        val exported = listOf("stub.apk", "util_functions.sh", "app_functions.sh").associateWith { name ->
            File(AppContext.filesDir, name).also { out ->
                runCatching {
                    AppContext.assets.open(name).use { input ->
                        out.outputStream().use { input.copyTo(it) }
                    }
                }
            }
        }
        val stubSrc = exported.getValue("stub.apk").absolutePath
        val utilSrc = exported.getValue("util_functions.sh").absolutePath
        val appFnSrc = exported.getValue("app_functions.sh").absolutePath

        logStep("[1/4] Checking hagiskd status...")
        val checkDaemon = runCatching {
            val p = ProcessBuilder(huBin, "-c", "/dev/.hagisk/hagisk -v; /dev/.hagisk/hagisk -V")
                .redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText().trim()
            if (p.waitFor(3, TimeUnit.SECONDS)) out else ""
        }.getOrDefault("")
        if (applyEnvFromScriptOutput(checkDaemon)) {
            logStep("[OK] hagiskd already running")
            RootSh.invalidate()
            Info.init()
            return "Hagisk daemon is running"
        }

        logStep("[2/4] Checking root channel ($huBin)...")
        val huReady = File(huBin).exists() && runCatching {
            val p = ProcessBuilder(huBin, "-c", "id").redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().readText()
            p.waitFor(3, TimeUnit.SECONDS) && out.contains("uid=0")
        }.getOrDefault(false)

        if (!huReady) {
            if (!File(expLib).exists()) {
                logStep("[FAIL] Missing $expLib, start exp via adb shell first")
                return "Please start exp via adb shell first"
            }
            logStep("[*] Launching $expLib...")
            val pb = ProcessBuilder("/system/bin/sh", "-c", "exit")
            pb.environment().apply {
                put("ROOTSVC", "1")
                put("SVC_SID", "73")
                put("SVC_FINAL_INIT", "1")
                put("SVC_CTX_NAME", "off")
                put("EXPLOIT_ATTEMPTS", "8")
                put("TMPDIR", AppContext.cacheDir.absolutePath)
                put("LD_PRELOAD", expLib)
            }
            pb.redirectErrorStream(true)
            val proc = pb.start()
            val finished = proc.waitFor(25, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                logStep("[FAIL] EXP timed out")
                return "EXP timed out"
            }
            val huNow = File(huBin).exists() && runCatching {
                val p = ProcessBuilder(huBin, "-c", "id").redirectErrorStream(true).start()
                val out = p.inputStream.bufferedReader().readText()
                p.waitFor(3, TimeUnit.SECONDS) && out.contains("uid=0")
            }.getOrDefault(false)
            if (!huNow) {
                logStep("[FAIL] Please start exp via adb shell first")
                return "Please start exp via adb shell first"
            }
        }
        logStep("[OK] Root channel ready")

        logStep("[3/4] Initializing /dev/.hagisk and starting hagiskd...")
        val setupScript = """
            mkdir -p /dev/.hagisk_dev && chmod 777 /dev/.hagisk_dev
            if [ ! -d /dev/.hagisk/.hagisk ]; then
              mkdir -p /dev/.hagisk
              mount -t tmpfs tmpfs /dev/.hagisk
              chmod 711 /dev/.hagisk
              mkdir -p /dev/.hagisk/.hagisk/block /dev/.hagisk/.hagisk/mirror /dev/.hagisk/.hagisk/worker /dev/.hagisk/.hagisk/device
              chmod 777 /dev/.hagisk/.hagisk /dev/.hagisk/.hagisk/block /dev/.hagisk/.hagisk/mirror /dev/.hagisk/.hagisk/worker /dev/.hagisk/.hagisk/device
              : > /dev/.hagisk/.hagisk/config
              chmod 666 /dev/.hagisk/.hagisk/config
            fi
            cp -f '$libHagisk' /dev/.hagisk/hagisk
            chmod 755 /dev/.hagisk/hagisk
            chcon u:object_r:system_file:s0 /dev/.hagisk/hagisk 2>/dev/null
            ln -sf /dev/.hagisk/hagisk /dev/.hagisk/resetprop
            ln -sf /dev/.hagisk/hagisk /dev/.hagisk/hagiskpolicy
            cp -f '$stubSrc' /dev/.hagisk/stub.apk 2>/dev/null && chmod 644 /dev/.hagisk/stub.apk
            mkdir -p /data/adb/hagisk
            cp -f '$libBusybox' /data/adb/hagisk/busybox && chmod 755 /data/adb/hagisk/busybox
            cp -f '$utilSrc' /data/adb/hagisk/util_functions.sh && chmod 755 /data/adb/hagisk/util_functions.sh
            cp -f '$appFnSrc' /data/adb/hagisk/app_functions.sh && chmod 755 /data/adb/hagisk/app_functions.sh
            if ! /dev/.hagisk/hagisk -v >/dev/null 2>&1; then
              /dev/.hagisk/hagisk --daemon
              i=0
              while [ ${'$'}i -lt 15 ]; do
                /dev/.hagisk/hagisk -v >/dev/null 2>&1 && break
                usleep 100000 2>/dev/null || sleep 1
                i=${'$'}((i+1))
              done
            fi
            # Replay the post-fs-data boot stage that magiskinit normally drives.
            # The daemon loads its trusted manager certificate from
            # /dev/.hagisk/stub.apk inside preserve_stub_apk(); without this stage
            # trusted_cert stays empty and check_orig rejects + uninstalls the
            # manager ("APK signature mismatch"). Root-only, idempotent.
            /dev/.hagisk/hagisk --post-fs-data >/dev/null 2>&1
            # Module service scripts only run in the late_start stage, and the
            # bootloop counter (bumped by post-fs-data) is only reset on
            # boot-complete. Skipping these makes service.sh dead and enters
            # safe mode on the third start, disabling every module.
            /dev/.hagisk/hagisk --service >/dev/null 2>&1
            /dev/.hagisk/hagisk --boot-complete >/dev/null 2>&1
            # Zygisk is not built in this fork. Leaving the flag set makes the
            # daemon skip the logcat based DenyList enforcement, so force it off.
            /dev/.hagisk/hagisk --sqlite "UPDATE settings SET value=0 WHERE key='zygisk'" >/dev/null 2>&1
            /dev/.hagisk/hagisk --sqlite "INSERT OR REPLACE INTO policies (uid, policy, until, logging, notification) VALUES ($myUid, 2, 0, 1, 1); INSERT OR REPLACE INTO policies (uid, policy, until, logging, notification) VALUES (2000, 2, 0, 1, 1);" >/dev/null 2>&1
            /dev/.hagisk/hagisk -v
            /dev/.hagisk/hagisk -V
        """.trimIndent()

        val p = ProcessBuilder(huBin, "-c", setupScript).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText().trim()
        val ok = p.waitFor(25, TimeUnit.SECONDS) && p.exitValue() == 0
        if (!ok) {
            logStep("[FAIL] $out")
            return "Hagisk start failed: $out"
        }
        logStep("[4/4] Overlay and hagisk.db ready: $out")

        // The setup script runs as root and ends with `hagisk -v` + `hagisk -V`.
        // That output is authoritative: if it shows a valid version, the daemon is
        // up with root, so mark the env active immediately instead of depending on
        // an app-uid `suu` probe (which can fail/hang right after boot and used to
        // leave rooted=false until the next screen reload).
        applyEnvFromScriptOutput(out)

        RootSh.invalidate()
        Info.init()
        logStep("[OK] State refreshed (isRooted=${Info.isRooted}, active=${Info.env.isActive})")
        return "Hagisk daemon started ($out)"
    }

    // Parse `hagisk -v` (VERSION:MAGISK:R|D) and `hagisk -V` (versionCode) and
    // update Info directly. Returns true if a valid version was recognised.
    private fun applyEnvFromScriptOutput(out: String): Boolean {
        val lines = out.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val verLine = lines.firstOrNull { it.contains(':') } ?: return false
        val parts = verLine.split(':')
        val versionString = parts.getOrNull(0)?.takeIf { it.isNotEmpty() } ?: return false
        val isDebug = parts.getOrNull(2)?.equals("D", ignoreCase = true) == true
        val code = lines.mapNotNull { it.toIntOrNull() }.lastOrNull()
            ?: lines.lastOrNull()?.let { verLine -> verLine.substringAfter(':').trim().toIntOrNull() }
            ?: -1
        if (code <= 0) return false
        Info.updateEnvFast(versionString, isDebug, code)
        Info.isConnected.postValue(true)
        return true
    }

    fun hideNotice() {
        Config.safetyNotice = false
        isNoticeVisible = false
    }

    private suspend fun ensureEnv() {
        // Disabled in Hagisk: no env_check / EnvFixDialog
    }

    val showTest = false
    fun onTestPressed() = object : ViewEvent(), ActivityExecutor {
        override fun invoke(activity: UIActivity<*>) {
            /* Entry point to trigger test events within the app */
        }
    }.publish()
}
