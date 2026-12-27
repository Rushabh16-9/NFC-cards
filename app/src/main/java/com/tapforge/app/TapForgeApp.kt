package com.tapforge.app

import android.app.Application
import com.tapforge.app.di.AppContainer
import com.tapforge.app.nfc.Emulator

class TapForgeApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Emulator.createChannel(this)
        Emulator.restore(this)
    }
}
