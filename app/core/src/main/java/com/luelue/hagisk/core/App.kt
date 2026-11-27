package com.luelue.hagisk.core

import android.app.Application
import android.content.Context
import com.luelue.hagisk.StubApk

open class App() : Application() {

    constructor(o: Any) : this() {
        Info.stub = StubApk.Data(o)
    }

    override fun attachBaseContext(context: Context) {
        if (context is Application) {
            AppContext.attachApplication(context)
        } else {
            super.attachBaseContext(context)
            AppContext.attachApplication(this)
        }
    }
}
