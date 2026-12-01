package com.finalround

import android.app.Application
import com.finalround.di.AppContainer

/** Application entry point. Owns the process-wide [AppContainer]. */
class FinalRoundApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
