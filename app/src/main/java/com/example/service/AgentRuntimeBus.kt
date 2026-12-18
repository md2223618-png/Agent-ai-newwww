package com.example.service

import android.graphics.Bitmap
import com.example.model.AgentMood
import com.example.model.CompanionAvatarSkin
import com.example.model.EdgeGlowMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object AgentRuntimeBus {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var glowTimeoutJob: Job? = null

    private val _isAccessibilityConnected = MutableStateFlow(false)
    val isAccessibilityConnected: StateFlow<Boolean> = _isAccessibilityConnected.asStateFlow()

    private val _isOverlayRunning = MutableStateFlow(false)
    val isOverlayRunning: StateFlow<Boolean> = _isOverlayRunning.asStateFlow()

    private val _isWakeWordRunning = MutableStateFlow(false)
    val isWakeWordRunning: StateFlow<Boolean> = _isWakeWordRunning.asStateFlow()

    private val _isScreenShareActive = MutableStateFlow(false)
    val isScreenShareActive: StateFlow<Boolean> = _isScreenShareActive.asStateFlow()

    private val _isCallActive = MutableStateFlow(false)
    val isCallActive: StateFlow<Boolean> = _isCallActive.asStateFlow()

    private val _edgeGlowMode = MutableStateFlow(EdgeGlowMode.OFF)
    val edgeGlowMode: StateFlow<EdgeGlowMode> = _edgeGlowMode.asStateFlow()

    private val _isAgentPoweredOn = MutableStateFlow(true)
    val isAgentPoweredOn: StateFlow<Boolean> = _isAgentPoweredOn.asStateFlow()

    private val _activeMood = MutableStateFlow(AgentMood.GF_ARIA)
    val activeMood: StateFlow<AgentMood> = _activeMood.asStateFlow()

    private val _activeSkin = MutableStateFlow(CompanionAvatarSkin.NEKO_CUSTOM)
    val activeSkin: StateFlow<CompanionAvatarSkin> = _activeSkin.asStateFlow()

    private val _latestScreenBitmap = MutableStateFlow<Bitmap?>(null)
    val latestScreenBitmap: StateFlow<Bitmap?> = _latestScreenBitmap.asStateFlow()

    private val _wakeEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val wakeEvents: SharedFlow<String> = _wakeEvents.asSharedFlow()

    fun setAgentPoweredOn(on: Boolean) {
        _isAgentPoweredOn.value = on
    }

    fun setAccessibilityConnected(connected: Boolean) {
        _isAccessibilityConnected.value = connected
    }

    fun setOverlayRunning(running: Boolean) {
        _isOverlayRunning.value = running
    }

    fun setWakeWordRunning(running: Boolean) {
        _isWakeWordRunning.value = running
    }

    fun setScreenShareActive(active: Boolean) {
        _isScreenShareActive.value = active
        if (!active) {
            _latestScreenBitmap.value = null
        }
    }

    fun setCallActive(active: Boolean) {
        _isCallActive.value = active
    }

    fun updateAppearance(mood: AgentMood, skin: CompanionAvatarSkin) {
        _activeMood.value = mood
        _activeSkin.value = skin
    }

    fun updateScreenBitmap(bitmap: Bitmap?) {
        _latestScreenBitmap.value = bitmap
    }

    fun setEdgeGlow(mode: EdgeGlowMode, autoOffMs: Long = 0L) {
        glowTimeoutJob?.cancel()
        _edgeGlowMode.value = mode
        if (autoOffMs > 0L && mode != EdgeGlowMode.OFF) {
            glowTimeoutJob = scope.launch {
                delay(autoOffMs)
                _edgeGlowMode.value = EdgeGlowMode.OFF
            }
        }
    }

    fun emitWakeEvent(transcript: String) {
        _wakeEvents.tryEmit(transcript)
    }
}
