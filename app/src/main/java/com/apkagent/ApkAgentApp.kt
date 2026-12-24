package com.apkagent

import android.app.Application
import com.apkagent.data.SettingsStore

class ApkAgentApp : Application() {
    lateinit var settingsStore: SettingsStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        settingsStore = SettingsStore(this)
    }

    companion object {
        lateinit var instance: ApkAgentApp
            private set
    }
}
