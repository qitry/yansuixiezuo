package com.yansui.writer

import android.app.Application
import com.yansui.writer.data.CrashLogStore

class WriterApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogStore.install(this)
    }
}
