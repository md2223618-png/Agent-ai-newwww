package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AgentMood
import com.example.model.AppLanguage
import com.example.model.AppThemeStyle
import com.example.model.CompanionAvatarSkin
import com.example.model.GeminiModelOption
import com.example.model.VoicePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.agentDataStore: DataStore<Preferences> by preferencesDataStore(name = "agent_ai_settings")

data class AgentSettings(
    val agentPowerOn: Boolean = true,
    val themeStyle: AppThemeStyle = AppThemeStyle.AMOLED_BLACK,
    val appLanguage: AppLanguage = AppLanguage.ENGLISH,
    val apiKey: String = "",
    val selectedModelId: String = GeminiModelOption.DEFAULT_MODELS.first().id,
    val selectedMood: AgentMood = AgentMood.GF_ARIA,
    val avatarSkin: CompanionAvatarSkin = CompanionAvatarSkin.NEKO_CUSTOM,
    val voicePreset: VoicePreset = VoicePreset.SWEET_COMPANION,
    val ttsVoiceName: String = "",
    val voicePitch: Float = 1.12f,
    val voiceRate: Float = 1.02f,
    val autoSpeakReplies: Boolean = true,
    val wakeWordEnabled: Boolean = false,
    val wakePhrase: String = "hey agent",
    val overlayEnabled: Boolean = false,
    val edgeGlowEnabled: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AGENT_POWER_ON = booleanPreferencesKey("agent_power_on")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val API_KEY = stringPreferencesKey("gemini_api_key")
        val MODEL_ID = stringPreferencesKey("selected_model_id")
        val MOOD_ID = stringPreferencesKey("selected_mood_id")
        val AVATAR_SKIN_ID = stringPreferencesKey("avatar_skin_id")
        val VOICE_PRESET_ID = stringPreferencesKey("voice_preset_id")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val VOICE_PITCH = floatPreferencesKey("voice_pitch")
        val VOICE_RATE = floatPreferencesKey("voice_rate")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak_replies")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val WAKE_PHRASE = stringPreferencesKey("wake_phrase")
        val OVERLAY_ENABLED = booleanPreferencesKey("overlay_enabled")
        val EDGE_GLOW_ENABLED = booleanPreferencesKey("edge_glow_enabled")
    }

    val settingsFlow: Flow<AgentSettings> = context.agentDataStore.data.map { prefs ->
        val mood = AgentMood.fromId(prefs[Keys.MOOD_ID])
        AgentSettings(
            agentPowerOn = prefs[Keys.AGENT_POWER_ON] ?: true,
            themeStyle = AppThemeStyle.fromId(prefs[Keys.THEME_STYLE]),
            appLanguage = AppLanguage.fromId(prefs[Keys.APP_LANGUAGE]),
            apiKey = prefs[Keys.API_KEY].orEmpty(),
            selectedModelId = prefs[Keys.MODEL_ID]?.takeIf { it.isNotBlank() }
                ?: GeminiModelOption.DEFAULT_MODELS.first().id,
            selectedMood = mood,
            avatarSkin = CompanionAvatarSkin.fromId(prefs[Keys.AVATAR_SKIN_ID]),
            voicePreset = VoicePreset.fromId(prefs[Keys.VOICE_PRESET_ID]),
            ttsVoiceName = prefs[Keys.TTS_VOICE_NAME].orEmpty(),
            voicePitch = prefs[Keys.VOICE_PITCH] ?: mood.defaultPitch,
            voiceRate = prefs[Keys.VOICE_RATE] ?: mood.defaultSpeed,
            autoSpeakReplies = prefs[Keys.AUTO_SPEAK] ?: true,
            wakeWordEnabled = prefs[Keys.WAKE_WORD_ENABLED] ?: false,
            wakePhrase = prefs[Keys.WAKE_PHRASE]?.takeIf { it.isNotBlank() } ?: "hey agent",
            overlayEnabled = prefs[Keys.OVERLAY_ENABLED] ?: false,
            edgeGlowEnabled = prefs[Keys.EDGE_GLOW_ENABLED] ?: true
        )
    }

    suspend fun saveAgentPower(on: Boolean) {
        context.agentDataStore.edit { it[Keys.AGENT_POWER_ON] = on }
    }

    suspend fun saveThemeStyle(style: AppThemeStyle) {
        context.agentDataStore.edit { it[Keys.THEME_STYLE] = style.id }
    }

    suspend fun saveAppLanguage(language: AppLanguage) {
        context.agentDataStore.edit { it[Keys.APP_LANGUAGE] = language.id }
    }

    suspend fun saveApiKey(key: String) {
        context.agentDataStore.edit { it[Keys.API_KEY] = key.trim() }
    }

    suspend fun saveSelectedModel(modelId: String) {
        context.agentDataStore.edit { it[Keys.MODEL_ID] = modelId.trim() }
    }

    suspend fun saveMood(mood: AgentMood) {
        context.agentDataStore.edit {
            it[Keys.MOOD_ID] = mood.id
            it[Keys.VOICE_PITCH] = mood.defaultPitch
            it[Keys.VOICE_RATE] = mood.defaultSpeed
        }
    }

    suspend fun saveAvatarSkin(skin: CompanionAvatarSkin) {
        context.agentDataStore.edit { it[Keys.AVATAR_SKIN_ID] = skin.id }
    }

    suspend fun saveVoicePreset(preset: VoicePreset) {
        context.agentDataStore.edit {
            it[Keys.VOICE_PRESET_ID] = preset.id
            it[Keys.VOICE_PITCH] = preset.pitch
            it[Keys.VOICE_RATE] = preset.speed
        }
    }

    suspend fun saveTtsVoiceName(name: String) {
        context.agentDataStore.edit { it[Keys.TTS_VOICE_NAME] = name }
    }

    suspend fun saveVoicePitchAndRate(pitch: Float, rate: Float) {
        context.agentDataStore.edit {
            it[Keys.VOICE_PITCH] = pitch.coerceIn(0.6f, 1.5f)
            it[Keys.VOICE_RATE] = rate.coerceIn(0.6f, 1.5f)
        }
    }

    suspend fun saveAutoSpeak(enabled: Boolean) {
        context.agentDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun saveWakeWordConfig(enabled: Boolean, phrase: String) {
        context.agentDataStore.edit {
            it[Keys.WAKE_WORD_ENABLED] = enabled
            if (phrase.isNotBlank()) it[Keys.WAKE_PHRASE] = phrase.trim().lowercase()
        }
    }

    suspend fun saveOverlayEnabled(enabled: Boolean) {
        context.agentDataStore.edit { it[Keys.OVERLAY_ENABLED] = enabled }
    }

    suspend fun saveEdgeGlowEnabled(enabled: Boolean) {
        context.agentDataStore.edit { it[Keys.EDGE_GLOW_ENABLED] = enabled }
    }
}
