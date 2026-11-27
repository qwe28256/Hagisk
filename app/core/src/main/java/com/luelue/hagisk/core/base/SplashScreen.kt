package com.luelue.hagisk.core.base

import android.Manifest.permission.REQUEST_INSTALL_PACKAGES
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import com.luelue.hagisk.StubApk
import com.luelue.hagisk.core.BuildConfig
import com.luelue.hagisk.core.BuildConfig.APP_PACKAGE_NAME
import com.luelue.hagisk.core.Config
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.Info
import com.luelue.hagisk.core.R
import com.luelue.hagisk.core.isRunningAsStub
import com.luelue.hagisk.core.ktx.writeTo
import com.luelue.hagisk.core.tasks.AppMigration
import com.luelue.hagisk.core.utils.RootSh
import com.luelue.hagisk.view.Notifications
import com.luelue.hagisk.view.Shortcuts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException

interface SplashScreenHost : IActivityExtension {
    val splashController: SplashController<*>

    fun onCreateUi(savedInstanceState: Bundle?)
    fun showInvalidStateMessage()
}

class SplashController<T>(private val activity: T)
    where T : ComponentActivity, T: SplashScreenHost {

    companion object {
        private var splashShown = false
    }

    private var shouldCreateUiOnResume = false

    fun preOnCreate() {
        if (isRunningAsStub && !splashShown) {
            // Manually apply splash theme for stub
            activity.theme.applyStyle(R.style.StubSplashTheme, true)
        }
    }

    fun onCreate(savedInstanceState: Bundle?) {
        val firstStart = !splashShown
        splashShown = true
        if (!isRunningAsStub) {
            activity.installSplashScreen()
        }
        doCreateUi(savedInstanceState)

        if (firstStart) {
            activity.lifecycleScope.launch {
                val rooted = withContext(Dispatchers.IO) {
                    activity.initializeApp()
                    RootSh.exec("id", 5_000).text.contains("uid=0")
                }
                activity.runOnUiThread {
                    activity.invalidateOptionsMenu()
                    Info.isConnected.value = rooted
                }
            }
        }
    }

    fun onResume() {
        if (shouldCreateUiOnResume) {
            doCreateUi(null)
        }
    }

    private fun doCreateUi(savedInstanceState: Bundle?) {
        shouldCreateUiOnResume = false
        activity.onCreateUi(savedInstanceState)
    }

    private fun T.initializeApp() {
        val prevPkg = launchPackage
        val prevConfig = intent.getBundleExtra(Const.Key.PREV_CONFIG)
        val isPackageMigration = prevPkg != null && prevConfig != null

        Config.init(prevConfig)

        if (packageName != APP_PACKAGE_NAME) {
            runCatching {
                // Hidden, remove com.luelue.hagisk if exist as it could be malware
                packageManager.getApplicationInfo(APP_PACKAGE_NAME, 0)
                RootSh.exec("(pm uninstall $APP_PACKAGE_NAME)& >/dev/null 2>&1", 5_000)
            }
        } else {
            if (Config.suManager.isNotEmpty()) {
                Config.suManager = ""
            }
            if (isPackageMigration) {
                RootSh.exec("(pm uninstall $prevPkg)& >/dev/null 2>&1", 5_000)
            }
        }

        if (isPackageMigration) {
            runOnUiThread {
                // Relaunch the process after package migration
                StubApk.restartProcess(this)
            }
            return
        }

        // Validate stub APK
        if (isRunningAsStub && (
                // Version mismatch
                Info.stub!!.version != BuildConfig.STUB_VERSION ||
                // Not properly patched
                intent.component!!.className.contains(AppMigration.PLACEHOLDER))
        ) {
            withPermission(REQUEST_INSTALL_PACKAGES) { granted ->
                if (granted) {
                    lifecycleScope.launch {
                        val apk = File(cacheDir, "stub.apk")
                        try {
                            assets.open("stub.apk").writeTo(apk)
                            AppMigration.upgradeStub(activity, apk)?.let {
                                startActivity(it)
                            }
                        } catch (e: IOException) {
                            Timber.e(e)
                        }
                    }
                }
            }
            return
        }

        Notifications.setup()
        Shortcuts.setupDynamic(this)
    }
}
