package com.example.assistant

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import com.example.model.EdgeGlowMode
import com.example.service.AgentRuntimeBus

class AgentVoiceInteractionService : VoiceInteractionService()

class AgentVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return AgentVoiceInteractionSession(this)
    }
}

class AgentVoiceInteractionSession(private val ctx: Context) : VoiceInteractionSession(ctx) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        AgentRuntimeBus.setEdgeGlow(EdgeGlowMode.WAKE, autoOffMs = 5500L)
        val intent = Intent(ctx, AssistOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            putExtra(AssistOverlayActivity.EXTRA_AUTO_LISTEN, true)
        }
        ctx.startActivity(intent)
        hide()
    }
}
