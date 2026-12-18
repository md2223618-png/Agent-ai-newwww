package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.EdgeGlowMode
import com.example.service.AgentRuntimeBus
import com.example.ui.components.CompanionAvatarOrb
import com.example.ui.components.VoiceWaveformBars
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AgentViewModel
import com.example.voice.ContinuousSpeechController
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

private enum class CallMode { IDLE, AUDIO, VIDEO }

@Composable
fun CallScreen(
    viewModel: AgentViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ext = LocalAgentColors.current
    val strings = LocalAppStrings.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()

    var callMode by remember { mutableStateOf(CallMode.IDLE) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var liveCaption by remember { mutableStateOf("") }
    var latestCameraFrame by remember { mutableStateOf<Bitmap?>(null) }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val speechController = remember { ContinuousSpeechController(context) }
    val isListening by speechController.isListening.collectAsStateWithLifecycle()

    fun beginContinuousCallMic() {
        if (callMode == CallMode.IDLE || isMuted || isSpeaking || isThinking) return
        val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) return

        if (settings.edgeGlowEnabled) AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.LISTENING)
        speechController.start(
            keepAlive = true,
            localeTag = settings.appLanguage.speechLocaleTag,
            onPartial = { p -> liveCaption = "You: $p" },
            onFinal = { spoken ->
                if (spoken.isNotBlank() && callMode != CallMode.IDLE) {
                    speechController.pauseTemporarily()
                    liveCaption = "You: $spoken"
                    val frame = if (callMode == CallMode.VIDEO) latestCameraFrame else null
                    viewModel.sendMessage(
                        prompt = spoken,
                        overrideBitmap = frame,
                        conciseForVoice = true,
                        onReplyComplete = {
                            if (callMode != CallMode.IDLE && !isMuted) {
                                beginContinuousCallMic()
                            }
                        }
                    )
                }
            }
        )
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            callMode = CallMode.AUDIO
            AgentRuntimeBus.setCallActive(true)
            elapsedSeconds = 0
            liveCaption = settings.selectedMood.greeting
            viewModel.voiceController.speak(settings.selectedMood.greeting) {
                beginContinuousCallMic()
            }
        }
    }

    val videoPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val camOk = grants[Manifest.permission.CAMERA] == true
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true
        if (camOk && micOk) {
            callMode = CallMode.VIDEO
            AgentRuntimeBus.setCallActive(true)
            elapsedSeconds = 0
            liveCaption = "Video vision active. Show me anything!"
            viewModel.voiceController.speak("I can see your camera now! What are we looking at?") {
                beginContinuousCallMic()
            }
        }
    }

    LaunchedEffect(callMode) {
        if (callMode != CallMode.IDLE) {
            while (true) {
                delay(1000L)
                elapsedSeconds++
            }
        }
    }

    // Automatically keep mic resumed whenever TTS/thinking finishes during an active unmuted call
    LaunchedEffect(callMode, isSpeaking, isThinking, isMuted) {
        if (callMode != CallMode.IDLE && !isMuted && !isSpeaking && !isThinking && !isListening) {
            delay(250L)
            beginContinuousCallMic()
        } else if (isMuted || isSpeaking || callMode == CallMode.IDLE) {
            if (callMode == CallMode.IDLE) speechController.stop() else speechController.pauseTemporarily()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            AgentRuntimeBus.setCallActive(false)
            speechController.destroy()
            cameraExecutor.shutdown()
        }
    }

    fun endCall() {
        callMode = CallMode.IDLE
        AgentRuntimeBus.setCallActive(false)
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
        speechController.stop()
        viewModel.stopSpeaking()
    }

    if (callMode == CallMode.IDLE) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .fillMaxSize()
                .background(ext.background)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .padding(20.dp)
            ) {
                CompanionAvatarOrb(
                    skin = settings.avatarSkin,
                    isSpeaking = isSpeaking,
                    isListening = false,
                    isThinking = false,
                    size = 132.dp
                )
                Text(
                    text = strings.callStudioTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Talk hands-free with ${settings.selectedMood.title} or share your Front & Back camera.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.accent.copy(alpha = 0.4f), RoundedCornerShape(22.dp))
                        .clickable {
                            val hasMic = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) {
                                callMode = CallMode.AUDIO
                                AgentRuntimeBus.setCallActive(true)
                                elapsedSeconds = 0
                                liveCaption = settings.selectedMood.greeting
                                viewModel.voiceController.speak(settings.selectedMood.greeting) {
                                    beginContinuousCallMic()
                                }
                            } else {
                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                        .testTag("start_audio_call_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ext.accent.copy(alpha = 0.16f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = ext.accent
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Audio Voice Call",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Always-on continuous mic turn-taking",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.accentSecondary.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                        .clickable {
                            val camOk = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            val micOk = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (camOk && micOk) {
                                callMode = CallMode.VIDEO
                                AgentRuntimeBus.setCallActive(true)
                                elapsedSeconds = 0
                                liveCaption = "Video vision active. Show me anything!"
                                viewModel.voiceController.speak("I can see your camera now! What are we looking at?") {
                                    beginContinuousCallMic()
                                }
                            } else {
                                videoPermLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            }
                        }
                        .testTag("start_video_call_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ext.accentSecondary.copy(alpha = 0.18f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = ext.accentSecondary
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Live Video Vision Call",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Front & Back camera vision with instant voice replies",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }
    } else {
        val mins = elapsedSeconds / 60
        val secs = elapsedSeconds % 60
        val timerText = "%02d:%02d".format(mins, secs)
        val latestReply = streamingText.ifBlank {
            messages.lastOrNull { it.role == "model" }?.content ?: liveCaption
        }

        Box(modifier = modifier.fillMaxSize().background(ext.background)) {
            if (callMode == CallMode.VIDEO) {
                val previewView = remember { PreviewView(context) }

                LaunchedEffect(useFrontCamera) {
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener({
                        val cameraProvider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            val bmp = imageProxy.toBitmap()
                            val matrix = Matrix().apply {
                                postRotate(imageProxy.imageInfo.rotationDegrees.toFloat())
                            }
                            latestCameraFrame = Bitmap.createBitmap(
                                bmp, 0, 0, bmp.width, bmp.height, matrix, true
                            )
                            imageProxy.close()
                        }
                        val selector = if (useFrontCamera) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                        runCatching {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                        }
                    }, ContextCompat.getMainExecutor(context))
                }

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass.copy(alpha = 0.88f),
                    modifier = Modifier.border(1.dp, ext.hairlineStrong, RoundedCornerShape(22.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "${settings.selectedMood.title} • $timerText",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = when {
                                isMuted -> "Muted"
                                isThinking -> "Thinking"
                                isSpeaking -> "Speaking"
                                isListening -> "Listening"
                                else -> "Connected"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isMuted) ErrorCrimson else ext.accent
                        )
                    }
                }

                if (callMode == CallMode.AUDIO) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CompanionAvatarOrb(
                            skin = settings.avatarSkin,
                            isSpeaking = isSpeaking,
                            isListening = isListening,
                            isThinking = isThinking,
                            size = 164.dp
                        )
                        Spacer(Modifier.height(20.dp))
                        VoiceWaveformBars(
                            isActive = isSpeaking || isListening || isThinking,
                            barCount = 24,
                            color = ext.accent
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        CompanionAvatarOrb(
                            skin = settings.avatarSkin,
                            isSpeaking = isSpeaking,
                            isListening = isListening,
                            isThinking = isThinking,
                            size = 84.dp,
                            modifier = Modifier.align(Alignment.TopEnd)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = ext.surfaceGlass.copy(alpha = 0.90f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.hairline, RoundedCornerShape(18.dp))
                    ) {
                        Text(
                            text = latestReply,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(32.dp),
                        color = ext.surfaceElevated.copy(alpha = 0.95f),
                        modifier = Modifier.border(1.dp, ext.hairlineStrong, RoundedCornerShape(32.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    isMuted = !isMuted
                                    if (isMuted) {
                                        speechController.pauseTemporarily()
                                    } else {
                                        beginContinuousCallMic()
                                    }
                                },
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(if (isMuted) ErrorCrimson.copy(alpha = 0.25f) else ext.surfaceGlass)
                                    .testTag("call_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                    contentDescription = "Toggle mute",
                                    tint = if (isMuted) ErrorCrimson else TextPrimary
                                )
                            }

                            if (callMode == CallMode.VIDEO) {
                                IconButton(
                                    onClick = { useFrontCamera = !useFrontCamera },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(ext.surfaceGlass)
                                        .testTag("call_flip_camera_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Cameraswitch,
                                        contentDescription = "Switch front or back camera",
                                        tint = TextPrimary
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val frame = latestCameraFrame
                                        if (frame != null) {
                                            viewModel.sendMessage(
                                                prompt = "Look at my live camera view right now and tell me what you see.",
                                                overrideBitmap = frame,
                                                conciseForVoice = true
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(ext.accent.copy(alpha = 0.22f))
                                        .testTag("call_analyze_vision_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = "Analyze camera view now",
                                        tint = ext.accent
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = { beginContinuousCallMic() },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(ext.accent.copy(alpha = 0.22f))
                                        .testTag("call_listen_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Speak turn now",
                                        tint = ext.accent
                                    )
                                }
                            }

                            IconButton(
                                onClick = { endCall() },
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(ErrorCrimson)
                                    .testTag("end_call_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CallEnd,
                                    contentDescription = "End call",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
