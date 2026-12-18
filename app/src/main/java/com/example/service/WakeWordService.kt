package com.example.service

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.AgentApplication
import com.example.MainActivity
import com.example.R
import com.example.assistant.AssistOverlayActivity
import com.example.model.EdgeGlowMode
import com.example.voice.ContinuousSpeechController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class WakeWordService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechController: ContinuousSpeechController? = null
    private var wakePhrase = "hey agent"
    private var localeTag = "en-US"
    private var lastWakeTimestamp = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            stopSelf()
            return START_NOT_STICKY
        }

        startAsForeground()
        AgentRuntimeBus.setWakeWordRunning(true)

        if (speechController == null) {
            speechController = ContinuousSpeechController(this)
        }

        scope.launch {
            AgentApplication.instance.settingsRepository.settingsFlow.collectLatest { settings ->
                wakePhrase = settings.wakePhrase.trim().lowercase().ifBlank { "hey agent" }
                localeTag = settings.appLanguage.speechLocaleTag
                if (!settings.agentPowerOn) {
                    speechController?.pauseTemporarily()
                } else {
                    ensureListeningStarted()
                }
            }
        }
        scope.launch {
            AgentApplication.instance.voiceController.isSpeaking.collectLatest { speaking ->
                if (speaking || AgentRuntimeBus.isCallActive.value) {
                    speechController?.pauseTemporarily()
                } else if (AgentRuntimeBus.isAgentPoweredOn.value) {
                    speechController?.resumeIfKeepAlive()
                }
            }
        }
        scope.launch {
            AgentRuntimeBus.isCallActive.collectLatest { callActive ->
                if (callActive) {
                    speechController?.pauseTemporarily()
                } else if (!AgentApplication.instance.voiceController.isSpeaking.value &&
                    AgentRuntimeBus.isAgentPoweredOn.value
                ) {
                    speechController?.resumeIfKeepAlive()
                }
            }
        }

        ensureListeningStarted()
        return START_STICKY
    }

    private fun ensureListeningStarted() {
        val controller = speechController ?: return
        if (controller.isListening.value) return
        if (!AgentRuntimeBus.isAgentPoweredOn.value || AgentRuntimeBus.isCallActive.value) return

        controller.start(
            keepAlive = true,
            localeTag = localeTag,
            onPartial = { text ->
                if (checkWakeMatch(text)) {
                    onWakeDetected(text)
                }
            },
            onFinal = { text ->
                if (checkWakeMatch(text)) {
                    onWakeDetected(text)
                }
            },
            onFatalError = {
                stopSelf()
            }
        )
    }

    private fun startAsForeground() {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, AgentApplication.CHANNEL_WAKE_WORD)
            .setContentTitle("AGENT AI Wake Word Ready")
            .setContentText("Say \"$wakePhrase\" anytime to wake AGENT AI")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppIntent)
            .addAction(0, "Pause", stopIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun checkWakeMatch(transcript: String): Boolean {
        val clean = transcript.lowercase().trim()
        if (clean.isBlank()) return false
        val phrases = listOf(wakePhrase, "hey agent", "ok agent", "hi agent")
        return phrases.any { phrase -> phrase.isNotBlank() && clean.contains(phrase) }
    }

    private fun onWakeDetected(transcript: String) {
        val now = System.currentTimeMillis()
        if (now - lastWakeTimestamp < 2500L) return
        lastWakeTimestamp = now

        speechController?.pauseTemporarily()
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 5500L)
        AgentRuntimeBus.emitWakeEvent(transcript)

        val remainder = transcript.lowercase()
            .replace(wakePhrase, "")
            .replace("hey agent", "")
            .replace("ok agent", "")
            .trim()

        val intent = Intent(this, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AssistOverlayActivity.EXTRA_AUTO_LISTEN, remainder.isBlank())
            putExtra(AssistOverlayActivity.EXTRA_INITIAL_QUERY, remainder)
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        AgentRuntimeBus.setWakeWordRunning(false)
        speechController?.destroy()
        speechController = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.example.action.STOP_WAKE_WORD"
        private const val NOTIF_ID = 3002
    }
}
