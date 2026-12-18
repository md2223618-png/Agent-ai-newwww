package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Resilient SpeechRecognizer wrapper that prevents premature Android mic shutoffs
 * caused by silence timeouts, ERROR_NO_MATCH, or ERROR_RECOGNIZER_BUSY.
 */
class ContinuousSpeechController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private var activeKeepAlive = false
    private var currentLocaleTag = "en-US"
    private var lastActivityTimestamp = 0L

    private var onPartialCallback: ((String) -> Unit)? = null
    private var onFinalCallback: ((String) -> Unit)? = null
    private var onFatalErrorCallback: ((String) -> Unit)? = null

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!activeKeepAlive) return
            val elapsed = System.currentTimeMillis() - lastActivityTimestamp
            if (elapsed > 9500L) {
                recreateAndRestart(250L)
            }
            mainHandler.postDelayed(this, 3000L)
        }
    }

    private val restartRunnable = Runnable {
        if (activeKeepAlive) {
            beginInternal()
        }
    }

    fun start(
        keepAlive: Boolean,
        localeTag: String = "en-US",
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onFatalError: ((String) -> Unit)? = null
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                onFatalError?.invoke("Speech recognition unavailable on this device.")
                return@post
            }
            activeKeepAlive = keepAlive
            currentLocaleTag = localeTag
            onPartialCallback = onPartial
            onFinalCallback = onFinal
            onFatalErrorCallback = onFatalError
            lastActivityTimestamp = System.currentTimeMillis()

            mainHandler.removeCallbacks(restartRunnable)
            mainHandler.removeCallbacks(watchdogRunnable)
            if (keepAlive) {
                mainHandler.postDelayed(watchdogRunnable, 3000L)
            }
            beginInternal()
        }
    }

    fun stop() {
        mainHandler.post {
            activeKeepAlive = false
            _isListening.value = false
            _rmsLevel.value = 0f
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.cancel() }
        }
    }

    fun pauseTemporarily() {
        mainHandler.post {
            _isListening.value = false
            _rmsLevel.value = 0f
            mainHandler.removeCallbacks(restartRunnable)
            runCatching { recognizer?.cancel() }
        }
    }

    fun resumeIfKeepAlive() {
        mainHandler.post {
            if (activeKeepAlive && !_isListening.value) {
                scheduleRestart(350L)
            }
        }
    }

    fun destroy() {
        mainHandler.post {
            activeKeepAlive = false
            _isListening.value = false
            mainHandler.removeCallbacksAndMessages(null)
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }

    private fun ensureRecognizer() {
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(context.applicationContext).apply {
                setRecognitionListener(listener)
            }
        }
    }

    private fun recreateAndRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        runCatching { recognizer?.destroy() }
        recognizer = null
        _isListening.value = false
        if (activeKeepAlive) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun scheduleRestart(delayMs: Long) {
        mainHandler.removeCallbacks(restartRunnable)
        if (activeKeepAlive) {
            mainHandler.postDelayed(restartRunnable, delayMs)
        }
    }

    private fun beginInternal() {
        try {
            ensureRecognizer()
            lastActivityTimestamp = System.currentTimeMillis()
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, currentLocaleTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, currentLocaleTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 4500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3200L)
            }
            _isListening.value = true
            recognizer?.startListening(intent)
        } catch (_: Exception) {
            _isListening.value = false
            if (activeKeepAlive) {
                recreateAndRestart(900L)
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            lastActivityTimestamp = System.currentTimeMillis()
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() {
            lastActivityTimestamp = System.currentTimeMillis()
        }

        override fun onRmsChanged(rmsdB: Float) {
            lastActivityTimestamp = System.currentTimeMillis()
            _rmsLevel.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            lastActivityTimestamp = System.currentTimeMillis()
        }

        override fun onError(error: Int) {
            _isListening.value = false
            _rmsLevel.value = 0f
            lastActivityTimestamp = System.currentTimeMillis()

            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                activeKeepAlive = false
                onFatalErrorCallback?.invoke("Microphone permission is required.")
                return
            }

            if (!activeKeepAlive) {
                // Even for single-turn dictation, retry transparently on instant silence timeouts
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                    onFinalCallback?.invoke("")
                }
                return
            }

            when (error) {
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY,
                SpeechRecognizer.ERROR_CLIENT -> recreateAndRestart(600L)
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> scheduleRestart(250L)
                else -> scheduleRestart(800L)
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            lastActivityTimestamp = System.currentTimeMillis()
            val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull().orEmpty()
            if (best.isNotBlank()) {
                onPartialCallback?.invoke(best)
            }
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsLevel.value = 0f
            lastActivityTimestamp = System.currentTimeMillis()

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
            val best = matches.firstOrNull().orEmpty().trim()
            if (best.isNotBlank()) {
                onFinalCallback?.invoke(best)
            } else if (!activeKeepAlive) {
                onFinalCallback?.invoke("")
            }

            if (activeKeepAlive) {
                scheduleRestart(300L)
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }
}
