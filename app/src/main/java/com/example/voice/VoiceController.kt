package com.example.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceInfoItem(
    val name: String,
    val localeLabel: String,
    val qualityLabel: String
)

class VoiceController(context: Context) {

    private var tts: TextToSpeech? = null
    private var isReady = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceInfoItem>>(emptyList())
    val availableVoices: StateFlow<List<VoiceInfoItem>> = _availableVoices.asStateFlow()

    private var currentPitch = 1.12f
    private var currentRate = 1.02f
    private var preferredVoiceName = ""
    private var onSpeechFinishedCallback: (() -> Unit)? = null

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                isReady = true
                tts?.language = Locale.US
                loadVoices()
                applyConfig(preferredVoiceName, currentPitch, currentRate)
            }
        }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
                onSpeechFinishedCallback?.invoke()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
                onSpeechFinishedCallback?.invoke()
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
                onSpeechFinishedCallback?.invoke()
            }
        })
    }

    private fun loadVoices() {
        val rawVoices: Set<Voice> = tts?.voices ?: return
        val items = rawVoices
            .filter { !it.isNetworkConnectionRequired || it.quality >= Voice.QUALITY_NORMAL }
            .sortedWith(compareByDescending<Voice> { it.locale.language == "en" }.thenBy { it.name })
            .take(40)
            .map { voice ->
                val quality = when {
                    voice.quality >= Voice.QUALITY_VERY_HIGH -> "HD"
                    voice.quality >= Voice.QUALITY_HIGH -> "High"
                    else -> "Std"
                }
                VoiceInfoItem(
                    name = voice.name,
                    localeLabel = voice.locale.displayName,
                    qualityLabel = quality
                )
            }
        _availableVoices.value = items
    }

    fun applyConfig(voiceName: String, pitch: Float, rate: Float) {
        preferredVoiceName = voiceName
        currentPitch = pitch.coerceIn(0.6f, 1.5f)
        currentRate = rate.coerceIn(0.6f, 1.5f)
        if (!isReady) return
        tts?.setPitch(currentPitch)
        tts?.setSpeechRate(currentRate)
        if (voiceName.isNotBlank()) {
            tts?.voices?.firstOrNull { it.name == voiceName }?.let { matched ->
                tts?.voice = matched
            }
        }
    }

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        val clean = text
            .replace(Regex("[*_`#>]"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (!isReady || clean.isBlank()) {
            onDone?.invoke()
            return
        }
        onSpeechFinishedCallback = onDone
        val params = Bundle().apply {
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UUID.randomUUID().toString())
        }
        tts?.setPitch(currentPitch)
        tts?.setSpeechRate(currentRate)
        tts?.speak(clean, TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
    }

    fun stop() {
        onSpeechFinishedCallback = null
        tts?.stop()
        _isSpeaking.value = false
    }

    fun shutdown() {
        stop()
        tts?.shutdown()
    }
}
