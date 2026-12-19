package com.cura.medicalai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Box
import com.cura.medicalai.ui.onboarding.OnboardingWizardScreen
import com.cura.medicalai.ui.theme.CuraTheme

/**
 * Single-activity host for the whole application.
 *
 * First run shows the interactive setup wizard; afterwards the main shell
 * (chat / labs / library / settings / live call) takes over.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = CuraApp.from(this)

        setContent {
            CuraTheme {
                var setupDone by remember { mutableStateOf(app.prefs.onboardingCompleted) }

                if (!setupDone) {
                    OnboardingWizardScreen(
                        onFinished = {
                            app.prefs.onboardingCompleted = true
                            setupDone = true
                        },
                    )
                } else {
                    Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Cura",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}
