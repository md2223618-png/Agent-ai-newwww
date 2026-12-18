package com.example.model

data class GeminiModelOption(
    val id: String,
    val displayName: String,
    val tag: String,
    val isLiveFetched: Boolean = false
) {
    companion object {
        val DEFAULT_MODELS = listOf(
            GeminiModelOption(
                id = "gemini-3.1-flash-lite-preview",
                displayName = "Gemini 3.1 Flash-Lite",
                tag = "Latest 3.1"
            ),
            GeminiModelOption(
                id = "gemini-3-flash-preview",
                displayName = "Gemini 3.0 Flash",
                tag = "Fast Multimodal"
            ),
            GeminiModelOption(
                id = "gemini-2.5-flash",
                displayName = "Gemini 2.5 Flash",
                tag = "Stable"
            ),
            GeminiModelOption(
                id = "gemini-2.5-pro",
                displayName = "Gemini 2.5 Pro",
                tag = "Deep Reasoning"
            )
        )
    }
}

enum class EdgeGlowMode {
    OFF,
    WAKE,
    LISTENING,
    THINKING,
    SPEAKING,
    ACTION
}

data class DeviceAction(
    val type: String,
    val target: String = "",
    val text: String = "",
    val x: Float = -1f,
    val y: Float = -1f
)
