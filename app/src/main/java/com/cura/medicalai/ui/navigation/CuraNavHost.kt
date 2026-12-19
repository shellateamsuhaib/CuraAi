package com.cura.medicalai.ui.navigation

import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.cura.medicalai.CuraGraph
import com.cura.medicalai.ui.call.LiveCallScreen
import com.cura.medicalai.ui.call.LiveCallViewModel
import com.cura.medicalai.ui.chat.ChatScreen
import com.cura.medicalai.ui.chat.ChatViewModel
import com.cura.medicalai.ui.lab.LabRxAnalyzerScreen
import com.cura.medicalai.ui.lab.LabViewModel
import com.cura.medicalai.ui.library.LibraryAndToolsScreen
import com.cura.medicalai.ui.library.LibraryViewModel
import com.cura.medicalai.ui.onboarding.OnboardingWizardScreen
import com.cura.medicalai.ui.settings.SettingsScreen
import com.cura.medicalai.ui.settings.SettingsViewModel
import com.cura.medicalai.ui.theme.CuraTheme

private data class BottomTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val BOTTOM_TABS = listOf(
    BottomTab("chat", "الشات", Icons.Default.Chat),
    BottomTab("lab", "المختبر", Icons.Default.MedicalServices),
    BottomTab("library", "المكتبة", Icons.Default.Favorite),
    BottomTab("settings", "الإعدادات", Icons.Default.Settings),
)

/**
 * Full navigation graph: onboarding wizard → 4-tab shell (bottom bar) +
 * full-screen live call route, with the biometric gate in front of Settings.
 */
@Composable
fun CuraNavHost(graph: CuraGraph) {
    var setupDone by remember { mutableStateOf(graph.prefs.onboardingCompleted) }

    if (!setupDone) {
        CuraTheme {
            OnboardingWizardScreen(
                onFinished = {
                    graph.prefs.onboardingCompleted = true
                    setupDone = true
                },
            )
        }
        return
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Context handed from chat/lab/library to the live call screen.
    var pendingCallContext by remember { mutableStateOf("") }

    CuraTheme {
        Scaffold(
            containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background,
            bottomBar = {
                if (currentRoute in BOTTOM_TABS.map { it.route }) {
                    NavigationBar {
                        BOTTOM_TABS.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = navController,
                startDestination = "chat",
                modifier = Modifier.padding(padding),
            ) {
                composable("chat") {
                    val vm: ChatViewModel = viewModel(factory = ChatViewModel.provideFactory(graph))
                    ChatScreen(
                        viewModel = vm,
                        onStartLiveCall = { context ->
                            pendingCallContext = context
                            navController.navigate("call")
                        },
                    )
                }

                composable("lab") {
                    val vm: LabViewModel = viewModel(factory = LabViewModel.provideFactory(graph))
                    LabRxAnalyzerScreen(
                        viewModel = vm,
                        onDiscussVoice = { context ->
                            pendingCallContext = context
                            navController.navigate("call")
                        },
                    )
                }

                composable("library") {
                    val vm: LibraryViewModel = viewModel(factory = LibraryViewModel.provideFactory(graph))
                    LibraryAndToolsScreen(
                        viewModel = vm,
                        onDiscussVoice = { context ->
                            pendingCallContext = context
                            navController.navigate("call")
                        },
                    )
                }

                composable("settings") {
                    val vm: SettingsViewModel =
                        viewModel(factory = SettingsViewModel.provideFactory(graph))
                    var unlocked by remember {
                        mutableStateOf(
                            !graph.prefs.biometricLockEnabled || graph.prefs.biometricSessionUnlocked,
                        )
                    }
                    if (unlocked) {
                        SettingsScreen(viewModel = vm)
                    } else {
                        BiometricGate(
                            onSuccess = {
                                graph.prefs.biometricSessionUnlocked = true
                                unlocked = true
                            },
                            onCancel = { navController.popBackStack() },
                        )
                    }
                }

                composable("call") {
                    val vm: LiveCallViewModel =
                        viewModel(factory = LiveCallViewModel.provideFactory(graph))
                    val initial = pendingCallContext
                    pendingCallContext = ""
                    LiveCallScreen(
                        viewModel = vm,
                        initialContext = initial,
                        onExit = { navController.popBackStack() },
                    )
                }
            }
        }
    }
}

/**
 * BiometricPrompt gate — password/biometric before the key vault opens.
 * Falls back to direct entry when no FragmentActivity host is available.
 */
@Composable
private fun BiometricGate(onSuccess: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        val activity = context as? FragmentActivity
        if (activity == null) {
            onSuccess()
            return@LaunchedEffect
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onCancel()
                }

                override fun onAuthenticationFailed() {
                    // Keep the prompt open for another attempt.
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("قفل Cura")
            .setSubtitle("بصمة أو وجه لفتح قسم المفاتيح")
            .setNegativeButtonText("إلغاء")
            .build()
        prompt.authenticate(info)
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text("يتم التحقق من الهوية…")
    }
}
