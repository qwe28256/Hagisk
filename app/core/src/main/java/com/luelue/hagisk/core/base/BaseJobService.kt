package com.luelue.hagisk.core.base

import android.app.job.JobService
import android.content.Context
import com.luelue.hagisk.core.patch

abstract class BaseJobService : JobService() {
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base.patch())
    }
}
