package br.com.ghfreitas

import android.app.Application

class AccessibleCallerApp : Application() {
    lateinit var ttsManager: TTSManager

    override fun onCreate() {
        super.onCreate()
        ttsManager = TTSManager(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        ttsManager.shutdown()
    }
}
