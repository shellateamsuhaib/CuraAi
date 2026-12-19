package com.cura.medicalai.ui.call

import android.Manifest
import android.content.pm.PackageManager
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cura.medicalai.ai.LiveCallState
import com.cura.medicalai.ui.components.GlowingOrb
import com.cura.medicalai.ui.theme.CuraColors

/**
 * المكالمة الحية: Sphere متدرج اللون، شريط النص المتحرك، أزرار
 * (Mute/Camera/Speaker/End)، بادج «تمت المقاطعة»، وزر الوضع البديل.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveCallScreen(
    viewModel: LiveCallViewModel,
    initialContext: String? = null,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.state.collectAsState()
    val captions by viewModel.captions.collectAsState()
    val interrupted by viewModel.interrupted.collectAsState()
    val micOn by viewModel.micOn.collectAsState()
    val speakerOn by viewModel.speakerOn.collectAsState()
    val cameraOn by viewModel.cameraOn.collectAsState()
    val alternateMode by viewModel.alternateMode.collectAsState()
    val status by viewModel.status.collectAsState()

    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    val hasMicPermission = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED

    val permissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            viewModel.start(initialContext)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasMicPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA),
            )
        } else {
            viewModel.start(initialContext)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toasts.collect { message ->
            android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Start/stop the 1 FPS streamer with the preview lifecycle.
    LaunchedEffect(cameraOn, previewView) {
        viewModel.onPreviewReady(
            view = if (cameraOn) previewView else null,
            owner = if (cameraOn) lifecycleOwner else null,
        )
    }

    // Tear down when leaving the screen.
    DisposableEffect(Unit) {
        onDispose { viewModel.end() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
                title = {
                    Text(
                        text = when (state) {
                            LiveCallState.CONNECTING -> "جارٍ الاتصال…"
                            LiveCallState.LISTENING -> "أستمع إليك…"
                            LiveCallState.SPEAKING -> "Cura يتحدث…"
                            LiveCallState.INTERRUPTED -> "تمت المقاطعة"
                            LiveCallState.ALTERNATE_MODE -> "الوضع الصوتي البديل"
                            LiveCallState.ENDED -> "انتهت المكالمة"
                            LiveCallState.ERROR -> "تعذّر الاتصال"
                            else -> "مكالمة حية"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                },
                actions = {
                    if (state == LiveCallState.ERROR && status != null) {
                        TextButton(onClick = { viewModel.useGeminiLiveAgain() }) {
                            Text("إعادة المحاولة")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Camera preview (1 FPS JPEG frames streamed on the same socket)
            if (cameraOn) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).also { view ->
                            view.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            previewView = view
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(24.dp))

                GlowingOrb(
                    active = state == LiveCallState.LISTENING || state == LiveCallState.CONNECTING,
                    speaking = state == LiveCallState.SPEAKING,
                    modifier = Modifier.size(150.dp),
                )

                Spacer(Modifier.height(18.dp))

                if (interrupted) {
                    Surface(
                        color = CuraColors.Critical.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Text(
                            text = "تمت المقاطعة — أستمع إليك",
                            style = MaterialTheme.typography.labelLarge,
                            color = CuraColors.Critical,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                status?.let { message ->
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                // Live captions (scrolling transcript)
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(captions) { (text, fromUser) ->
                        Surface(
                            color = if (fromUser) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Controls
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ControlButton(
                        icon = if (micOn) Icons.Default.Mic else Icons.Default.MicOff,
                        label = "الميكروفون",
                        active = micOn,
                        onClick = { viewModel.toggleMic() },
                    )
                    ControlButton(
                        icon = if (cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        label = "الكاميرا",
                        active = cameraOn,
                        onClick = { viewModel.toggleCamera() },
                    )
                    ControlButton(
                        icon = if (speakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        label = "السماعة",
                        active = speakerOn,
                        onClick = { viewModel.toggleSpeaker() },
                    )
                    FilledTonalIconButton(
                        onClick = {
                            viewModel.end()
                            onExit()
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = CuraColors.Critical.copy(alpha = 0.20f),
                            contentColor = CuraColors.Critical,
                        ),
                        modifier = Modifier.size(58.dp),
                    ) {
                        Icon(Icons.Default.CallEnd, contentDescription = "إنهاء", modifier = Modifier.size(28.dp))
                    }
                }

                Spacer(Modifier.height(14.dp))

                TextButton(
                    onClick = {
                        if (alternateMode) viewModel.useGeminiLiveAgain()
                        else viewModel.switchToAlternateMode()
                    },
                ) {
                    Text(
                        text = if (alternateMode) "العودة إلى Gemini Live"
                        else "الانتقال لمناقشة التحليل صوتيًا (بدون Gemini)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (active) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
                contentColor = if (active) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            ),
            modifier = Modifier.size(58.dp),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
