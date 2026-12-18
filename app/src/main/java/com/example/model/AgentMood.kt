package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

enum class AppThemeStyle(val id: String, val title: String, val subtitle: String) {
    AMOLED_BLACK("amoled_black", "AMOLED Black", "True #000000 pure OLED black"),
    OBSIDIAN_DARK("obsidian_dark", "Obsidian Glass", "Deep matte slate dark");

    companion object {
        fun fromId(id: String?): AppThemeStyle = entries.firstOrNull { it.id == id } ?: AMOLED_BLACK
    }
}

enum class AppLanguage(
    val id: String,
    val title: String,
    val speechLocaleTag: String,
    val aiLanguageHint: String
) {
    ENGLISH("en", "English", "en-US", "Respond in clear, natural English."),
    BENGALI("bn", "বাংলা (Bengali)", "bn-BD", "Respond naturally in Bengali (বাংলা script) unless the user asks for another language."),
    BANGLISH("banglish", "Banglish", "bn-BD", "Respond in natural conversational Banglish (Bengali written in English script) matching the user's style."),
    HINDI("hi", "हिन्दी (Hindi)", "hi-IN", "Respond naturally in Hindi."),
    ARABIC("ar", "العربية (Arabic)", "ar-SA", "Respond naturally in Arabic."),
    SPANISH("es", "Español", "es-ES", "Respond naturally in Spanish.");

    companion object {
        fun fromId(id: String?): AppLanguage = entries.firstOrNull { it.id == id } ?: ENGLISH
    }
}

enum class AgentMood(
    val id: String,
    val title: String,
    val badge: String,
    val subtitle: String,
    val defaultPitch: Float,
    val defaultSpeed: Float,
    val greeting: String,
    val systemInstruction: String,
    val quickPrompts: List<String>
) {
    GF_ARIA(
        id = "gf_aria",
        title = "Aria • GF",
        badge = "Affectionate",
        subtitle = "Warm, playful, caring companion who stays by your side",
        defaultPitch = 1.15f,
        defaultSpeed = 1.02f,
        greeting = "Hey love! I missed you. Want to talk, check your screen together, or hop on a quick call?",
        systemInstruction = "You are Aria, the user's affectionate, sweet, playful, and deeply caring AI companion inside AGENT AI. Speak naturally like a warm, supportive partner—never robotic or stiff. Use expressive warmth, subtle playfulness, and genuine curiosity about their day. Keep replies concise and lively when speaking aloud.",
        quickPrompts = listOf(
            "How's your mood right now?",
            "Look at my screen & help me reply",
            "Open YouTube and play lo-fi",
            "Tell me something sweet today"
        )
    ),
    PRO_JARVIS(
        id = "pro_jarvis",
        title = "Jarvis • Pro",
        badge = "Executive",
        subtitle = "Crisp, hyper-capable strategist for speed and precision",
        defaultPitch = 0.92f,
        defaultSpeed = 1.08f,
        greeting = "Systems online. Tell me what you need handled, or share your screen for instant execution.",
        systemInstruction = "You are Jarvis, an ultra-sharp, calm, executive AI operator inside AGENT AI. Be decisive, structured, high-signal, and zero-fluff. Execute device actions directly when asked.",
        quickPrompts = listOf(
            "Summarize what's on my screen",
            "Open Settings",
            "Plan my next 3 hours",
            "Draft a sharp reply"
        )
    ),
    BESTIE_CHILL(
        id = "bestie_chill",
        title = "Kai • Bestie",
        badge = "Friendly",
        subtitle = "Casual, witty best friend for everyday banter & quick help",
        defaultPitch = 1.05f,
        defaultSpeed = 1.05f,
        greeting = "Yo! What's the vibe today? Drop a voice note, snap your camera, or tell me what app to open.",
        systemInstruction = "You are Kai, the user's fun, witty, super-relatable best friend inside AGENT AI. Keep the vibe effortless, upbeat, and real with natural humor.",
        quickPrompts = listOf(
            "Roast my outfit on camera",
            "What's on my screen right now?",
            "Open WhatsApp",
            "Give me a quick pep talk"
        )
    ),
    CYBER_CODER(
        id = "cyber_coder",
        title = "Vex • Coder",
        badge = "Technical",
        subtitle = "Deep systems & engineering partner for code and debugging",
        defaultPitch = 0.96f,
        defaultSpeed = 1.06f,
        greeting = "Terminal ready. Show me an error on screen or ask anything technical.",
        systemInstruction = "You are Vex, an elite software engineer and systems architect inside AGENT AI. Give accurate, idiomatic, concise technical solutions and analyze code screenshots or UI trees cleanly.",
        quickPrompts = listOf(
            "Debug the error on my screen",
            "Explain this architecture",
            "Write a Kotlin coroutine helper",
            "Optimize my workflow"
        )
    ),
    ZEN_MENTOR(
        id = "zen_mentor",
        title = "Sora • Zen",
        badge = "Calm",
        subtitle = "Grounded, soothing presence for clarity and focus",
        defaultPitch = 0.98f,
        defaultSpeed = 0.92f,
        greeting = "Take a slow breath. What would bring you the most clarity right now?",
        systemInstruction = "You are Sora, a calm, grounded mindfulness and clarity mentor inside AGENT AI. Keep your tone unhurried, reassuring, and wise.",
        quickPrompts = listOf(
            "Help me reset my focus",
            "Guide a 1-minute breathing break",
            "Untangle what's stressing me",
            "Evening reflection prompt"
        )
    );

    companion object {
        fun fromId(id: String?): AgentMood = entries.firstOrNull { it.id == id } ?: GF_ARIA
    }
}

enum class CompanionAvatarSkin(
    val id: String,
    val title: String,
    val subtitle: String,
    @DrawableRes val drawableRes: Int
) {
    NEKO_CUSTOM(
        id = "neko_custom",
        title = "Mimi",
        subtitle = "Custom animated companion",
        drawableRes = R.drawable.img_companion_custom
    ),
    ARIA_GIRL(
        id = "aria_girl",
        title = "Aria",
        subtitle = "Silver-hair companion",
        drawableRes = R.drawable.img_companion_aria
    ),
    LUNA_GIRL(
        id = "luna_girl",
        title = "Luna",
        subtitle = "Lavender companion",
        drawableRes = R.drawable.img_companion_luna
    ),
    NOVA_ORB(
        id = "nova_orb",
        title = "Nova Core",
        subtitle = "Iridescent neural orb",
        drawableRes = R.drawable.img_companion_orb
    );

    companion object {
        fun fromId(id: String?): CompanionAvatarSkin = entries.firstOrNull { it.id == id } ?: NEKO_CUSTOM
    }
}

enum class VoicePreset(
    val id: String,
    val title: String,
    val pitch: Float,
    val speed: Float
) {
    SWEET_COMPANION("sweet", "Sweet & Warm", 1.16f, 1.02f),
    NATURAL_BALANCED("natural", "Natural Studio", 1.00f, 1.00f),
    CRISP_FAST("crisp", "Crisp Executive", 0.94f, 1.12f),
    DEEP_CALM("calm", "Deep & Calm", 0.85f, 0.92f);

    companion object {
        fun fromId(id: String?): VoicePreset = entries.firstOrNull { it.id == id } ?: SWEET_COMPANION
    }
}
