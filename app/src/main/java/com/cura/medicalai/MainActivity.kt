package com.cura.medicalai

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import com.cura.medicalai.ui.navigation.CuraNavHost
import com.cura.medicalai.ui.theme.CuraTheme

/**
 * Single-activity host for the whole application.
 *
 * First run shows the interactive setup wizard; afterwards the main shell
 * (chat / labs / library / settings / live call) takes over.
 * Extends FragmentActivity so BiometricPrompt can gate the key vault.
 */
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = CuraApp.from(this)

        setContent {
            CuraTheme {
                CuraNavHost(graph = app.graph)
            }
        }
    }
}
