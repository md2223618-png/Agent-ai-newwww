package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.local.ChatMessageEntity
import com.example.model.AgentMood
import com.example.model.EdgeGlowMode
import com.example.service.AgentRuntimeBus
import com.example.ui.components.AnimatedDotBallOrb
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AgentViewModel
import com.example.voice.ContinuousSpeechController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: AgentViewModel,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalAgentColors.current
    val strings = LocalAppStrings.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()
    val pendingBitmap by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val isScreenShareActive by viewModel.isScreenShareActive.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showChatThread by remember { mutableStateOf(false) }
    var showMoodSheet by remember { mutableStateOf(false) }

    val speechController = remember { ContinuousSpeechController(context) }
    val isListening by speechController.isListening.collectAsStateWithLifecycle()
    val rmsLevel by speechController.rmsLevel.collectAsStateWithLifecycle()

    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val bmp = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri))
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            }.getOrNull()
            viewModel.attachBitmap(bmp)
        }
    }

    fun startVoiceDictation() {
        if (!settings.agentPowerOn) return
        viewModel.stopSpeaking()
        if (settings.edgeGlowEnabled) {
            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.LISTENING)
        }
        speechController.start(
            keepAlive = true,
            localeTag = settings.appLanguage.speechLocaleTag,
            onPartial = { partial -> inputText = partial },
            onFinal = { spoken ->
                if (spoken.isNotBlank()) {
                    speechController.stop()
                    inputText = ""
                    viewModel.sendMessage(spoken, conciseForVoice = settings.autoSpeakReplies)
                }
            },
            onFatalError = {
                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
            }
        )
    }

    fun stopVoiceDictation() {
        speechController.stop()
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceDictation()
    }

    fun handleMicTap() {
        if (!settings.agentPowerOn) return
        if (isListening) {
            stopVoiceDictation()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                startVoiceDictation()
            } else {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose { speechController.destroy() }
    }

    LaunchedEffect(settings.agentPowerOn) {
        if (!settings.agentPowerOn && isListening) {
            stopVoiceDictation()
        }
    }

    LaunchedEffect(messages.size, streamingText, showChatThread) {
        if (showChatThread && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ext.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .padding(horizontal = 16.dp)
        ) {
            // Minimal Clean Top Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (settings.agentPowerOn) ext.success else ext.textMuted)
                    )
                    Text(
                        text = "AGENT AI",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = if (settings.agentPowerOn) strings.powerOnLabel else strings.powerOffLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (settings.agentPowerOn) ext.accent else ext.textMuted
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSpeaking) {
                        IconButton(
                            onClick = { viewModel.stopSpeaking() },
                            modifier = Modifier.testTag("stop_tts_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeOff,
                                contentDescription = "Stop speaking",
                                tint = ext.accent
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.surfaceElevated,
                        modifier = Modifier
                            .border(1.dp, ext.hairline, RoundedCornerShape(16.dp))
                            .clickable { showMoodSheet = true }
                            .testTag("mood_selector_chip")
                    ) {
                        Text(
                            text = settings.selectedMood.title.substringBefore(" •"),
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ext.surfaceElevated,
                        modifier = Modifier
                            .border(1.dp, ext.hairline, RoundedCornerShape(16.dp))
                            .clickable { showChatThread = !showChatThread }
                            .testTag("toggle_orb_chat_button")
                    ) {
                        Text(
                            text = if (showChatThread) strings.orbMode else "${strings.chatMode} (${messages.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Missing API Key compact strip
            AnimatedVisibility(visible = settings.apiKey.isBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.accent.copy(alpha = 0.10f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .border(1.dp, ext.accent.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onNavigateToSettings)
                        .testTag("missing_api_key_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = ext.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.apiKeyNeededTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                    }
                }
            }

            // Error strip
            AnimatedVisibility(visible = !errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ErrorCrimson.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .border(1.dp, ErrorCrimson.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = ErrorCrimson,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.clearError() }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss error",
                                tint = ErrorCrimson
                            )
                        }
                    }
                }
            }

            if (!showChatThread) {
                // Clean Minimalist Dot-Ball Homepage
                val lastReply = streamingText.ifBlank {
                    messages.lastOrNull { it.role == "model" }?.content.orEmpty()
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    AnimatedDotBallOrb(
                        isPoweredOn = settings.agentPowerOn,
                        isListening = isListening,
                        isThinking = isThinking,
                        isSpeaking = isSpeaking,
                        rmsLevel = rmsLevel,
                        onTap = { handleMicTap() },
                        onHoldTogglePower = { viewModel.toggleAgentPower() },
                        size = 248.dp
                    )

                    Spacer(Modifier.height(14.dp))

                    Text(
                        text = when {
                            !settings.agentPowerOn -> strings.holdToPowerOn
                            isListening -> strings.tapOrbToSpeak
                            isThinking -> "Processing..."
                            else -> strings.holdToPowerOff
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (settings.agentPowerOn) TextSecondary else ext.textMuted,
                        textAlign = TextAlign.Center
                    )

                    AnimatedVisibility(visible = settings.agentPowerOn && lastReply.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = ext.surfaceGlass,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 18.dp)
                                .border(1.dp, ext.hairline, RoundedCornerShape(18.dp))
                                .clickable { showChatThread = true }
                        ) {
                            Text(
                                text = lastReply,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            } else {
                // Full Conversation Thread
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatMessageBubble(
                            message = msg,
                            onSpeakClick = { viewModel.voiceController.speak(msg.content) }
                        )
                    }
                    if (isThinking || streamingText.isNotBlank()) {
                        item(key = "streaming_item") {
                            StreamingBubble(
                                text = streamingText.ifBlank { "Thinking..." },
                                moodTitle = settings.selectedMood.title
                            )
                        }
                    }
                }
            }

            // Pending visual attachment
            AnimatedVisibility(visible = pendingBitmap != null) {
                pendingBitmap?.let { bmp ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ext.surfaceElevated)
                            .border(1.dp, ext.hairlineStrong, RoundedCornerShape(16.dp))
                            .padding(8.dp)
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached visual",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Visual attached",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.attachBitmap(null) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove attachment",
                                tint = TextSecondary
                            )
                        }
                    }
                }
            }

            // Clean Bottom Pill Composer
            AnimatedVisibility(visible = settings.agentPowerOn) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .border(1.dp, ext.hairlineStrong, RoundedCornerShape(26.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.testTag("attach_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = "Attach photo",
                                tint = TextSecondary
                            )
                        }

                        IconButton(
                            onClick = { viewModel.captureScreenOnceAndAttach() },
                            modifier = Modifier.testTag("attach_screen_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ScreenshotMonitor,
                                contentDescription = "Snap current screen",
                                tint = if (isScreenShareActive) ext.accent else TextSecondary
                            )
                        }

                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = {
                                Text(
                                    text = if (isListening) strings.listeningHint else strings.messageHint,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = {
                                if (inputText.isNotBlank() || pendingBitmap != null) {
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                }
                            }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_input_field")
                        )

                        if (inputText.isNotBlank() || pendingBitmap != null) {
                            IconButton(
                                onClick = {
                                    viewModel.sendMessage(inputText)
                                    inputText = ""
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ext.accent)
                                    .testTag("send_message_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send message",
                                    tint = Color.Black
                                )
                            }
                        } else {
                            IconButton(
                                onClick = { handleMicTap() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(if (isListening) ErrorCrimson else ext.accent)
                                    .testTag("chat_mic_button")
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = "Voice message",
                                    tint = Color.Black
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMoodSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMoodSheet = false },
            containerColor = ext.surfaceGlass
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Companion Mood",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    AgentMood.entries.forEach { mood ->
                        FilterChip(
                            selected = mood == settings.selectedMood,
                            onClick = {
                                viewModel.selectMood(mood)
                                showMoodSheet = false
                            },
                            label = { Text(mood.title) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ext.accent.copy(alpha = 0.2f),
                                selectedLabelColor = TextPrimary
                            )
                        )
                    }
                }
                Text(
                    text = settings.selectedMood.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    onSpeakClick: () -> Unit
) {
    val ext = LocalAgentColors.current
    val isUser = message.role == "user"

    Row(
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) ext.accent.copy(alpha = 0.16f) else ext.surfaceElevated,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(
                    1.dp,
                    if (isUser) ext.accent.copy(alpha = 0.35f) else ext.hairline,
                    RoundedCornerShape(
                        topStart = 20.dp,
                        topEnd = 20.dp,
                        bottomStart = if (isUser) 20.dp else 6.dp,
                        bottomEnd = if (isUser) 6.dp else 20.dp
                    )
                )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (message.attachmentSummary.isNotBlank()) {
                    Text(
                        text = message.attachmentSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.accent,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary
                )
                if (message.executedActionSummary.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(ext.success.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = message.executedActionSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.success
                        )
                    }
                }
                if (!isUser) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = message.modelUsed.removeSuffix("-preview"),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        IconButton(
                            onClick = onSpeakClick,
                            modifier = Modifier.testTag("speak_message_${message.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                contentDescription = "Speak reply",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String, moodTitle: String) {
    val ext = LocalAgentColors.current
    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
        color = ext.surfaceElevated,
        modifier = Modifier
            .widthIn(max = 310.dp)
            .border(1.dp, ext.accent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                text = "$moodTitle • Live",
                style = MaterialTheme.typography.labelSmall,
                color = ext.accent
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary
            )
        }
    }
}
