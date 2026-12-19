package com.cura.medicalai

import android.app.Application
import android.content.Context
import com.cura.medicalai.core.CuraLog
import com.cura.medicalai.core.CuraPreferences
import com.cura.medicalai.core.SecureKeyStore

/**
 * Application entry point and composition root.
 *
 * Cura uses a lightweight manual dependency graph ([CuraGraph]) instead of a
 * DI framework so the APK stays small and the startup path is deterministic.
 */
class CuraApp : Application() {

    lateinit var prefs: CuraPreferences
        private set

    lateinit var keyStore: SecureKeyStore
        private set

    lateinit var graph: CuraGraph
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        prefs = CuraPreferences(this)
        keyStore = SecureKeyStore(this)
        graph = CuraGraph(this, prefs, keyStore)
        CuraLog.i("app_start")
    }

    companion object {
        lateinit var instance: CuraApp
            private set

        fun from(context: Context): CuraApp =
            context.applicationContext as CuraApp
    }
}
