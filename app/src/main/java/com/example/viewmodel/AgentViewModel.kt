package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.AgentApplication
import com.example.data.local.ActionLogEntity
import com.example.data.local.AgentSettings
import com.example.data.local.ChatMessageEntity
import com.example.data.remote.GeminiStreamEvent
import com.example.model.AgentMood
import com.example.model.AppLanguage
import com.example.model.AppThemeStyle
import com.example.model.CompanionAvatarSkin
import com.example.model.EdgeGlowMode
import com.example.model.GeminiModelOption
import com.example.model.VoicePreset
import com.example.service.AgentAccessibilityService
import com.example.service.AgentRuntimeBus
import com.example.service.CompanionOverlayService
import com.example.service.ScreenCaptureService
import com.example.service.WakeWordService
import com.example.voice.VoiceInfoItem
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AgentViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AgentApplication
    private val dao = app.database.agentDao()
    private val settingsRepo = app.settingsRepository
    private val gemini = app.geminiApiClient
    val voiceController = app.voiceController

    val settings: StateFlow<AgentSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AgentSettings())

    val messages: StateFlow<List<ChatMessageEntity>> = dao.observeMessages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val actionLogs: StateFlow<List<ActionLogEntity>> = dao.observeActionLogs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isSpeaking: StateFlow<Boolean> = voiceController.isSpeaking
    val availableVoices: StateFlow<List<VoiceInfoItem>> = voiceController.availableVoices

    val isAccessibilityConnected = AgentRuntimeBus.isAccessibilityConnected
    val isOverlayRunning = AgentRuntimeBus.isOverlayRunning
    val isWakeWordRunning = AgentRuntimeBus.isWakeWordRunning
    val isScreenShareActive = AgentRuntimeBus.isScreenShareActive
    val edgeGlowMode = AgentRuntimeBus.edgeGlowMode
    val latestScreenBitmap = AgentRuntimeBus.latestScreenBitmap

    private val _streamingText = MutableStateFlow("")
    val streamingText: StateFlow<String> = _streamingText.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<Bitmap?>(null)
    val pendingAttachment: StateFlow<Bitmap?> = _pendingAttachment.asStateFlow()

    private val _availableModels = MutableStateFlow(GeminiModelOption.DEFAULT_MODELS)
    val availableModels: StateFlow<List<GeminiModelOption>> = _availableModels.asStateFlow()

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    private val _modelVerifyStatus = MutableStateFlow<String?>(null)
    val modelVerifyStatus: StateFlow<String?> = _modelVerifyStatus.asStateFlow()

    private var activeStreamJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { s ->
                AgentRuntimeBus.setAgentPoweredOn(s.agentPowerOn)
                AgentRuntimeBus.updateAppearance(s.selectedMood, s.avatarSkin)
                voiceController.applyConfig(s.ttsVoiceName, s.voicePitch, s.voiceRate)
            }
        }
    }

    fun toggleAgentPower() {
        val next = !settings.value.agentPowerOn
        viewModelScope.launch {
            settingsRepo.saveAgentPower(next)
            AgentRuntimeBus.setAgentPoweredOn(next)
            if (next) {
                if (settings.value.edgeGlowEnabled) {
                    AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 2600L)
                }
            } else {
                activeStreamJob?.cancel()
                _isThinking.value = false
                _streamingText.value = ""
                voiceController.stop()
                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
            }
        }
    }

    fun setThemeStyle(style: AppThemeStyle) {
        viewModelScope.launch { settingsRepo.saveThemeStyle(style) }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepo.saveAppLanguage(language) }
    }

    fun attachBitmap(bitmap: Bitmap?) {
        _pendingAttachment.value = bitmap
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun stopSpeaking() {
        voiceController.stop()
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
    }

    fun sendMessage(
        prompt: String,
        overrideBitmap: Bitmap? = null,
        includeScreenContext: Boolean = true,
        conciseForVoice: Boolean = false,
        onReplyComplete: ((String) -> Unit)? = null
    ) {
        val currentSettings = settings.value
        if (!currentSettings.agentPowerOn) {
            _errorMessage.value = "AGENT AI is powered off. Press and hold the dot orb to power on."
            return
        }

        val text = prompt.trim()
        val attached = overrideBitmap ?: _pendingAttachment.value
        if (text.isBlank() && attached == null) return

        _pendingAttachment.value = null
        _errorMessage.value = null
        _isThinking.value = true
        _streamingText.value = ""
        voiceController.stop()

        if (currentSettings.edgeGlowEnabled) {
            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.THINKING)
        }

        activeStreamJob?.cancel()
        activeStreamJob = viewModelScope.launch {
            val accService = AgentAccessibilityService.instance
            val screenContext = if (includeScreenContext && accService != null) {
                accService.extractScreenContext()
            } else {
                ""
            }
            val effectiveBitmap = attached
                ?: if (AgentRuntimeBus.isScreenShareActive.value) {
                    AgentRuntimeBus.latestScreenBitmap.value
                } else {
                    null
                }

            val historySnapshot = dao.getRecentMessages(12).reversed()
            dao.insertMessage(
                ChatMessageEntity(
                    role = "user",
                    content = text.ifBlank { "Analyze attached visual" },
                    moodId = currentSettings.selectedMood.id,
                    attachmentSummary = when {
                        overrideBitmap != null -> "Live Vision"
                        attached != null -> "Image Attached"
                        effectiveBitmap != null -> "Screen Share"
                        else -> ""
                    }
                )
            )

            gemini.streamChat(
                apiKey = currentSettings.apiKey,
                modelId = currentSettings.selectedModelId,
                mood = currentSettings.selectedMood,
                appLanguage = currentSettings.appLanguage,
                history = historySnapshot,
                userPrompt = text.ifBlank { "Describe what you see and help me." },
                imageBitmap = effectiveBitmap,
                screenContext = screenContext,
                accessibilityEnabled = isAccessibilityConnected.value,
                conciseForVoice = conciseForVoice
            ).catch { err ->
                _isThinking.value = false
                _streamingText.value = ""
                _errorMessage.value = err.localizedMessage ?: "Gemini request failed."
                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
            }.collect { event ->
                when (event) {
                    is GeminiStreamEvent.Delta -> {
                        _streamingText.value = event.accumulatedText
                    }
                    is GeminiStreamEvent.Completed -> {
                        _isThinking.value = false
                        _streamingText.value = ""
                        val execSummary = event.action?.let { act ->
                            AgentAccessibilityService.executeOrFallbackIntent(app, act)
                        }.orEmpty()

                        dao.insertMessage(
                            ChatMessageEntity(
                                role = "model",
                                content = event.cleanText,
                                moodId = currentSettings.selectedMood.id,
                                modelUsed = currentSettings.selectedModelId,
                                executedActionSummary = execSummary
                            )
                        )

                        if (currentSettings.autoSpeakReplies || conciseForVoice) {
                            if (currentSettings.edgeGlowEnabled) {
                                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.SPEAKING)
                            }
                            voiceController.speak(event.cleanText) {
                                AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                                onReplyComplete?.invoke(event.cleanText)
                            }
                        } else {
                            AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.OFF)
                            onReplyComplete?.invoke(event.cleanText)
                        }
                    }
                }
            }
        }
    }

    fun captureScreenOnceAndAttach() {
        viewModelScope.launch {
            val bmp = AgentRuntimeBus.latestScreenBitmap.value
                ?: AgentAccessibilityService.instance?.captureScreenSnapshot()
            if (bmp != null) {
                _pendingAttachment.value = bmp
            } else {
                _errorMessage.value = "Enable Screen Share or Accessibility in Powers to snap screen."
            }
        }
    }

    fun verifyAndFetchModels(apiKeyInput: String) {
        viewModelScope.launch {
            _isFetchingModels.value = true
            _modelVerifyStatus.value = "Verifying API key..."
            settingsRepo.saveApiKey(apiKeyInput)
            val result = gemini.fetchAvailableModels(apiKeyInput)
            _isFetchingModels.value = false
            result.onSuccess { fetched ->
                val merged = (GeminiModelOption.DEFAULT_MODELS + fetched)
                    .distinctBy { it.id }
                _availableModels.value = merged
                _modelVerifyStatus.value = "Verified! Loaded ${fetched.size} live Gemini models."
            }.onFailure { err ->
                _modelVerifyStatus.value = err.localizedMessage ?: "Verification failed."
            }
        }
    }

    fun saveApiKey(key: String) {
        viewModelScope.launch { settingsRepo.saveApiKey(key) }
    }

    fun selectModel(modelId: String) {
        viewModelScope.launch { settingsRepo.saveSelectedModel(modelId) }
    }

    fun selectMood(mood: AgentMood) {
        viewModelScope.launch { settingsRepo.saveMood(mood) }
    }

    fun selectAvatarSkin(skin: CompanionAvatarSkin) {
        viewModelScope.launch { settingsRepo.saveAvatarSkin(skin) }
    }

    fun selectVoicePreset(preset: VoicePreset) {
        viewModelScope.launch { settingsRepo.saveVoicePreset(preset) }
    }

    fun selectTtsVoice(name: String) {
        viewModelScope.launch { settingsRepo.saveTtsVoiceName(name) }
    }

    fun updateVoicePitchAndRate(pitch: Float, rate: Float) {
        viewModelScope.launch { settingsRepo.saveVoicePitchAndRate(pitch, rate) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.saveAutoSpeak(enabled) }
    }

    fun setEdgeGlowEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.saveEdgeGlowEnabled(enabled) }
    }

    fun updateWakePhrase(phrase: String) {
        viewModelScope.launch {
            settingsRepo.saveWakeWordConfig(settings.value.wakeWordEnabled, phrase)
        }
    }

    fun toggleWakeWordService(enable: Boolean) {
        viewModelScope.launch {
            settingsRepo.saveWakeWordConfig(enable, settings.value.wakePhrase)
            val intent = Intent(app, WakeWordService::class.java)
            if (enable) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            } else {
                app.stopService(intent)
            }
        }
    }

    fun toggleOverlayService(enable: Boolean) {
        viewModelScope.launch {
            settingsRepo.saveOverlayEnabled(enable)
            val intent = Intent(app, CompanionOverlayService::class.java)
            if (enable) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    app.startForegroundService(intent)
                } else {
                    app.startService(intent)
                }
            } else {
                app.stopService(intent)
            }
        }
    }

    fun stopScreenShare() {
        app.stopService(Intent(app, ScreenCaptureService::class.java))
    }

    fun triggerTestEdgeGlow() {
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 4000L)
    }

    fun testVoice() {
        val mood = settings.value.selectedMood
        voiceController.speak(mood.greeting)
    }

    fun clearHistory() {
        viewModelScope.launch {
            dao.clearMessages()
            dao.clearActionLogs()
        }
    }
}
