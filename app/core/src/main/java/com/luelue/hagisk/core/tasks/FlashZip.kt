package com.luelue.hagisk.core.tasks

import android.net.Uri
import androidx.core.net.toFile
import com.luelue.hagisk.core.AppContext
import com.luelue.hagisk.core.Const
import com.luelue.hagisk.core.ktx.writeTo
import com.luelue.hagisk.core.utils.MediaStoreUtils.displayName
import com.luelue.hagisk.core.utils.MediaStoreUtils.inputStream
import com.luelue.hagisk.core.utils.RootSh
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

open class FlashZip(
    private val mUri: Uri,
    private val console: (String) -> Unit
) {

    private val installDir = File(AppContext.cacheDir, "flash")
    private lateinit var zipFile: File

    @Throws(IOException::class)
    private suspend fun flash(): Boolean {
        installDir.deleteRecursively()
        installDir.mkdirs()

        zipFile = if (mUri.scheme == "file") {
            mUri.toFile()
        } else {
            File(installDir, "install.zip").also {
                console("- Copying zip to temp directory")
                try {
                    mUri.inputStream().writeTo(it)
                } catch (e: IOException) {
                    when (e) {
                        is FileNotFoundException -> console("! Invalid Uri")
                        else -> console("! Cannot copy to cache")
                    }
                    throw e
                }
            }
        }

        try {
            val binary = File(installDir, "update-binary")
            AppContext.assets.open("module_installer.sh").use { it.writeTo(binary) }
        } catch (e: IOException) {
            console("! Unzip error")
            throw e
        }

        console("- Installing ${mUri.displayName}")

        // BOOTMODE=true makes ui_print echo to stdout instead of writing into
        // installer FD, so the console captures every installer message.
        return RootSh.exec(
            "export BOOTMODE=true ASH_STANDALONE=1 HAGISKTMP=/dev/.hagisk\n" +
                "sh $installDir/update-binary dummy 1 '$zipFile'",
            10 * 60 * 1000
        ) { line -> console(line) }.success
    }

    open suspend fun exec() = withContext(Dispatchers.IO) {
        try {
            if (!flash()) {
                console("! Installation failed")
                false
            } else {
                true
            }
        } catch (e: IOException) {
            Timber.e(e)
            false
        } finally {
            RootSh.execDetached("rm -rf $installDir ${Const.TMPDIR}")
        }
    }
}
