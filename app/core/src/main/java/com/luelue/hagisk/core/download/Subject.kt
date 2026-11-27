package com.luelue.hagisk.core.download

import android.app.PendingIntent
import android.content.Context
import android.net.Uri
import android.os.Parcelable
import com.luelue.hagisk.core.model.module.OnlineModule
import com.luelue.hagisk.core.utils.MediaStoreUtils

abstract class Subject : Parcelable {

    abstract val url: String
    abstract val file: Uri
    abstract val title: String
    abstract val notifyId: Int
    open val autoLaunch: Boolean get() = true

    open fun pendingIntent(context: Context): PendingIntent? = null

    abstract class Module : Subject() {
        abstract val module: OnlineModule
        final override val url: String get() = module.zipUrl
        final override val title: String get() = module.downloadFilename
        final override val file by lazy {
            MediaStoreUtils.getFile(title).uri
        }
    }
}
