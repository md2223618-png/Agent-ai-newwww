package com.example.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.model.AppLanguage

data class AppStrings(
    val navAgent: String,
    val navCall: String,
    val navPowers: String,
    val navSettings: String,
    val powerOnLabel: String,
    val powerOffLabel: String,
    val holdToPowerOff: String,
    val holdToPowerOn: String,
    val tapOrbToSpeak: String,
    val orbMode: String,
    val chatMode: String,
    val messageHint: String,
    val listeningHint: String,
    val settingsTitle: String,
    val powersTitle: String,
    val callStudioTitle: String,
    val apiKeyNeededTitle: String,
    val themeSectionTitle: String,
    val languageSectionTitle: String
) {
    companion object {
        fun forLanguage(lang: AppLanguage): AppStrings = when (lang) {
            AppLanguage.BENGALI -> AppStrings(
                navAgent = "এজেন্ট",
                navCall = "কল",
                navPowers = "পাওয়ার",
                navSettings = "সেটিংস",
                powerOnLabel = "অনলাইন",
                powerOffLabel = "পাওয়ার অফ",
                holdToPowerOff = "অফ করতে বল চেপে ধরুন • কথা বলতে ট্যাপ করুন",
                holdToPowerOn = "পাওয়ার অন করতে বল চেপে ধরুন",
                tapOrbToSpeak = "শুনছি...",
                orbMode = "অর্ব",
                chatMode = "চ্যাট",
                messageHint = "AGENT AI-কে লিখুন...",
                listeningHint = "শুনছি...",
                settingsTitle = "স্টুডিও সেটিংস",
                powersTitle = "সিস্টেম ও পাওয়ার",
                callStudioTitle = "লাইভ কল স্টুডিও",
                apiKeyNeededTitle = "জেমিনি API কী দিন",
                themeSectionTitle = "থিম (AMOLED / ডার্ক)",
                languageSectionTitle = "অ্যাপের ভাষা"
            )
            AppLanguage.BANGLISH -> AppStrings(
                navAgent = "Agent",
                navCall = "Call",
                navPowers = "Powers",
                navSettings = "Settings",
                powerOnLabel = "ONLINE",
                powerOffLabel = "POWER OFF",
                holdToPowerOff = "Off korte ball hold korun • Kotha bolte tap",
                holdToPowerOn = "Power ON korte ball hold korun",
                tapOrbToSpeak = "Shunchi...",
                orbMode = "Orb",
                chatMode = "Chat",
                messageHint = "AGENT AI ke likhun...",
                listeningHint = "Shunchi...",
                settingsTitle = "Studio Settings",
                powersTitle = "System & Powers",
                callStudioTitle = "Live Call Studio",
                apiKeyNeededTitle = "Gemini API Key Din",
                themeSectionTitle = "Theme (AMOLED / Dark)",
                languageSectionTitle = "App Language"
            )
            else -> AppStrings(
                navAgent = "Agent",
                navCall = "Call",
                navPowers = "Powers",
                navSettings = "Settings",
                powerOnLabel = "ONLINE",
                powerOffLabel = "STANDBY",
                holdToPowerOff = "Hold orb to power off • Tap to speak",
                holdToPowerOn = "Hold orb to power on",
                tapOrbToSpeak = "Listening...",
                orbMode = "Orb",
                chatMode = "Chat",
                messageHint = "Message AGENT AI...",
                listeningHint = "Listening...",
                settingsTitle = "Studio Settings",
                powersTitle = "System & Powers",
                callStudioTitle = "Live Call Studio",
                apiKeyNeededTitle = "Gemini API Key Needed",
                themeSectionTitle = "Display Theme",
                languageSectionTitle = "App Language"
            )
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.forLanguage(AppLanguage.ENGLISH) }
