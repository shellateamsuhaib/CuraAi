package com.cura.medicalai

import android.content.Context
import com.cura.medicalai.core.CuraPreferences
import com.cura.medicalai.core.SecureKeyStore

/**
 * Manual dependency container.
 *
 * Every long-lived service is created lazily on first access and lives for the
 * whole process. Screen-scoped objects (ViewModels) resolve their needs from
 * this graph.
 */
class CuraGraph(
    context: Context,
    val prefs: CuraPreferences,
    val keyStore: SecureKeyStore,
) {
    private val appContext: Context = context.applicationContext
}
