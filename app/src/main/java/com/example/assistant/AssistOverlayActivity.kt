package com.example.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.AgentApplication
import com.example.MainActivity
import com.example.data.local.AgentSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.remote.GeminiStreamEvent
import com.example.model.EdgeGlowMode
import com.example.service.AgentAccessibilityService
import com.example.service.AgentRuntimeBus
import com.example.ui.components.CompanionAvatarOrb
import com.example.ui.components.EdgeGlowOverlay
import com.example.ui.components.VoiceWaveformBars
import com.example.ui.theme.AgentAITheme
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.voice.ContinuousSpeechController
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class AssistOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val autoListen = intent?.getBooleanExtra(EXTRA_AUTO_LISTEN, true) ?: true
        val captureScreen = intent?.getBooleanExtra(EXTRA_CAPTURE_SCREEN, false) ?: false
        val initialQuery = intent?.getStringExtra(EXTRA_INITIAL_QUERY).orEmpty()

        setContent {
            val app = AgentApplication.instance
            val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = AgentSettings()
            )

            AgentAITheme(
                activeMood = settings.selectedMood,
                themeStyle = settings.themeStyle,
                appLanguage = settings.appLanguage
            ) {
                AssistHudScreen(
                    autoListen = autoListen,
                    captureScreenOnStart = captureScreen,
                    initialQuery = initialQuery,
                    onOpenMainApp = {
                        startActivity(
                            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                        finish()
                    },
                    onDismiss = {
                        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                        app.voiceController.stop()
                        finish()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_AUTO_LISTEN = "extra_auto_listen"
        const val EXTRA_CAPTURE_SCREEN = "extra_capture_screen"
        const val EXTRA_INITIAL_QUERY = "extra_initial_query"
    }
}

@Composable
private fun AssistHudScreen(
    autoListen: Boolean,
    captureScreenOnStart: Boolean,
    initialQuery: String,
    onOpenMainApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val app = AgentApplication.instance
    val ext = LocalAgentColors.current
    val scope = rememberCoroutineScope()
    val settings by app.settingsRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = AgentSettings()
    )
    val isSpeaking by app.voiceController.isSpeaking.collectAsStateWithLifecycle()
    val isAccessibilityOn by AgentRuntimeBus.isAccessibilityConnected.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf(initialQuery) }
    var statusLabel by remember { mutableStateOf("Ready") }
    var replyText by remember { mutableStateOf(settings.selectedMood.greeting) }
    var actionSummary by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var includeScreen by remember { mutableStateOf(captureScreenOnStart) }

    val speechController = remember { ContinuousSpeechController(app) }
    val isListening by speechController.isListening.collectAsStateWithLifecycle()

    fun sendQuery(promptText: String) {
        val query = promptText.trim()
        if (query.isBlank()) return
        inputText = ""
        isThinking = true
        actionSummary = ""
        statusLabel = "Thinking..."
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.THINKING)

        scope.launch {
            val accService = AgentAccessibilityService.instance
            val screenText = if (includeScreen || accService != null) {
                accService?.extractScreenContext().orEmpty()
            } else {
                ""
            }
            val screenBitmap = if (includeScreen) {
                AgentRuntimeBus.latestScreenBitmap.value ?: accService?.captureScreenSnapshot()
            } else {
                null
            }

            val dao = app.database.agentDao()
            val history = dao.getRecentMessages(8).reversed()
            dao.insertMessage(
                ChatMessageEntity(
                    role = "user",
                    content = query,
                    moodId = settings.selectedMood.id,
                    attachmentSummary = if (screenBitmap != null) "Screen Vision" else ""
                )
            )

            app.geminiApiClient.streamChat(
                apiKey = settings.apiKey,
                modelId = settings.selectedModelId,
                mood = settings.selectedMood,
                appLanguage = settings.appLanguage,
                history = history,
                userPrompt = query,
                imageBitmap = screenBitmap,
                screenContext = screenText,
                accessibilityEnabled = isAccessibilityOn,
                conciseForVoice = true
            ).catch { err ->
                isThinking = false
                statusLabel = "Needs attention"
                replyText = err.localizedMessage ?: "Failed to connect to Gemini."
                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
            }.collect { event ->
                when (event) {
                    is GeminiStreamEvent.Delta -> replyText = event.accumulatedText
                    is GeminiStreamEvent.Completed -> {
                        isThinking = false
                        replyText = event.cleanText
                        val execResult = event.action?.let { act ->
                            AgentAccessibilityService.executeOrFallbackIntent(app, act)
                        }.orEmpty()
                        actionSummary = execResult
                        dao.insertMessage(
                            ChatMessageEntity(
                                role = "model",
                                content = event.cleanText,
                                moodId = settings.selectedMood.id,
                                modelUsed = settings.selectedModelId,
                                executedActionSummary = execResult
                            )
                        )
                        if (settings.autoSpeakReplies) {
                            statusLabel = "Speaking"
                            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.SPEAKING)
                            app.voiceController.applyConfig(
                                settings.ttsVoiceName,
                                settings.voicePitch,
                                settings.voiceRate
                            )
                            app.voiceController.speak(event.cleanText) {
                                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                                statusLabel = "Ready"
                            }
                        } else {
                            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                            statusLabel = "Done"
                        }
                    }
                }
            }
        }
    }

    fun startVoiceCapture() {
        val hasMic = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            statusLabel = "Enable Microphone permission in app"
            return
        }
        app.voiceController.stop()
        statusLabel = "Listening..."
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.LISTENING)

        speechController.start(
            keepAlive = true,
            localeTag = settings.appLanguage.speechLocaleTag,
            onPartial = { partial -> inputText = partial },
            onFinal = { spoken ->
                if (spoken.isNotBlank()) {
                    speechController.stop()
                    sendQuery(spoken)
                }
            },
            onFatalError = { msg -> statusLabel = msg }
        )
    }

    DisposableEffect(Unit) {
        onDispose { speechController.destroy() }
    }

    LaunchedEffect(Unit) {
        if (settings.edgeGlowEnabled) {
            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 4500L)
        }
        if (initialQuery.isNotBlank()) {
            sendQuery(initialQuery)
        } else if (autoListen) {
            startVoiceCapture()
        }
    }

    val activeGlowMode = when {
        !settings.edgeGlowEnabled -> EdgeGlowMode.OFF
        isThinking -> EdgeGlowMode.THINKING
        isSpeaking -> EdgeGlowMode.SPEAKING
        isListening -> EdgeGlowMode.LISTENING
        else -> EdgeGlowMode.WAKE
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ext.background.copy(alpha = 0.58f))
            .clickable(onClick = onDismiss)
    ) {
        EdgeGlowOverlay(mode = activeGlowMode)

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ext.surfaceGlass.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
                .navigationBarsPadding()
                .imePadding()
                .border(1.dp, ext.hairlineStrong, RoundedCornerShape(24.dp))
                .clickable(enabled = false, onClick = {})
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    CompanionAvatarOrb(
                        skin = settings.avatarSkin,
                        isSpeaking = isSpeaking,
                        isListening = isListening,
                        isThinking = isThinking,
                        size = 52.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AGENT AI • ${settings.selectedMood.title}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$statusLabel • ${settings.selectedModelId}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = onOpenMainApp,
                        modifier = Modifier.testTag("assist_open_app_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Open full AGENT AI app",
                            tint = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("assist_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close assistant overlay",
                            tint = TextSecondary
                        )
                    }
                }

                VoiceWaveformBars(
                    isActive = isListening || isSpeaking || isThinking,
                    color = ext.accent,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Text(
                    text = replyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )

                if (actionSummary.isNotBlank()) {
                    Text(
                        text = "Action: $actionSummary",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.success,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ext.success.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = { includeScreen = !includeScreen },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (includeScreen) ext.accent.copy(alpha = 0.2f) else ext.surfaceElevated
                            )
                            .testTag("assist_screen_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenshotMonitor,
                            contentDescription = "Include screen vision",
                            tint = if (includeScreen) ext.accent else TextSecondary
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text("Ask or command...", color = TextSecondary)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ext.accent,
                            unfocusedBorderColor = ext.hairline,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedContainerColor = ext.surfaceElevated,
                            unfocusedContainerColor = ext.surfaceElevated
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { sendQuery(inputText) }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("assist_text_input")
                    )

                    if (inputText.isNotBlank()) {
                        IconButton(
                            onClick = { sendQuery(inputText) },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ext.accent)
                                .testTag("assist_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send command",
                                tint = Color.Black
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (isListening) {
                                    speechController.stop()
                                    AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                                } else {
                                    startVoiceCapture()
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isListening) ErrorCrimson else ext.accent)
                                .testTag("assist_mic_button")
                        ) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = "Speak command",
                                tint = Color.Black
                            )
                        }
                    }
                }
            }
        }
    }
}
