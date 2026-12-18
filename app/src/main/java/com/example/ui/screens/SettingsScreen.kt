package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.AgentMood
import com.example.model.AppLanguage
import com.example.model.AppThemeStyle
import com.example.model.VoicePreset
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.LocalAgentColors
import com.example.ui.theme.LocalAppStrings
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.AgentViewModel

@Composable
fun SettingsScreen(
    viewModel: AgentViewModel,
    modifier: Modifier = Modifier
) {
    val ext = LocalAgentColors.current
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val availableModels by viewModel.availableModels.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()
    val verifyStatus by viewModel.modelVerifyStatus.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()

    var apiKeyDraft by remember { mutableStateOf(settings.apiKey) }
    var customModelDraft by remember { mutableStateOf("") }
    var wakePhraseDraft by remember { mutableStateOf(settings.wakePhrase) }
    var showApiKey by remember { mutableStateOf(false) }
    var pitchSlider by remember { mutableFloatStateOf(settings.voicePitch) }
    var speedSlider by remember { mutableFloatStateOf(settings.voiceRate) }

    LaunchedEffect(settings.apiKey) {
        if (apiKeyDraft.isBlank() && settings.apiKey.isNotBlank()) {
            apiKeyDraft = settings.apiKey
        }
    }
    LaunchedEffect(settings.voicePitch, settings.voiceRate) {
        pitchSlider = settings.voicePitch
        speedSlider = settings.voiceRate
    }
    LaunchedEffect(settings.wakePhrase) {
        wakePhraseDraft = settings.wakePhrase
    }

    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .fillMaxSize()
            .background(ext.background)
    ) {
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = strings.settingsTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "AMOLED Black theme, app language, Gemini API key, models, mood, and voice.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            // 1. Display Theme (AMOLED Black / Obsidian Dark) & App Language
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Contrast,
                                contentDescription = null,
                                tint = ext.accent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.themeSectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AppThemeStyle.entries.forEach { style ->
                                val selected = style == settings.themeStyle
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) ext.accent.copy(alpha = 0.14f)
                                            else ext.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) ext.accent else ext.hairline,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { viewModel.setThemeStyle(style) }
                                        .padding(12.dp)
                                        .testTag("theme_option_${style.id}")
                                ) {
                                    Text(
                                        text = style.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = style.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = ext.accent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.languageSectionTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            AppLanguage.entries.forEach { lang ->
                                FilterChip(
                                    selected = lang == settings.appLanguage,
                                    onClick = { viewModel.setAppLanguage(lang) },
                                    label = { Text(lang.title) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ext.accent.copy(alpha = 0.2f),
                                        selectedLabelColor = TextPrimary
                                    ),
                                    modifier = Modifier.testTag("language_chip_${lang.id}")
                                )
                            }
                        }
                    }
                }
            }

            // 2. Gemini API Key Card
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Key,
                                contentDescription = null,
                                tint = ext.accent
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Gemini API Key",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }

                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
                                viewModel.saveApiKey(it)
                            },
                            label = { Text("Paste Gemini API Key (AIza...)") },
                            singleLine = true,
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row {
                                    IconButton(
                                        onClick = {
                                            clipboard.getText()?.text?.let { pasted ->
                                                apiKeyDraft = pasted.trim()
                                                viewModel.saveApiKey(pasted.trim())
                                            }
                                        },
                                        modifier = Modifier.testTag("paste_api_key_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentPaste,
                                            contentDescription = "Paste API key",
                                            tint = ext.accent
                                        )
                                    }
                                    IconButton(
                                        onClick = { showApiKey = !showApiKey },
                                        modifier = Modifier.testTag("toggle_api_key_visibility")
                                    ) {
                                        Icon(
                                            imageVector = if (showApiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle key visibility",
                                            tint = TextSecondary
                                        )
                                    }
                                }
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ext.accent,
                                unfocusedBorderColor = ext.hairlineStrong,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("api_key_input")
                        )

                        Button(
                            onClick = { viewModel.verifyAndFetchModels(apiKeyDraft) },
                            enabled = !isFetchingModels && apiKeyDraft.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ext.accent),
                            modifier = Modifier.testTag("verify_api_key_button")
                        ) {
                            if (isFetchingModels) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text("Verify & Load Models", color = Color.Black)
                        }

                        if (!verifyStatus.isNullOrBlank()) {
                            val ok = verifyStatus?.startsWith("Verified") == true
                            Text(
                                text = verifyStatus.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (ok) ext.success else ErrorCrimson
                            )
                        }
                    }
                }
            }

            // 3. Gemini Model Selector
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Gemini Model",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = "Active: ${settings.selectedModelId}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.accent
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            availableModels.take(10).forEach { model ->
                                val selected = model.id == settings.selectedModelId
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) ext.accent.copy(alpha = 0.14f)
                                            else ext.surfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) ext.accent else ext.hairline,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { viewModel.selectModel(model.id) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary
                                        )
                                        Text(
                                            text = model.id,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    Text(
                                        text = model.tag,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.accent
                                    )
                                    if (selected) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected model",
                                            tint = ext.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customModelDraft,
                                onValueChange = { customModelDraft = it },
                                label = { Text("Custom Model ID") },
                                placeholder = { Text("e.g. gemini-3.1-flash-lite-preview") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ext.accent,
                                    unfocusedBorderColor = ext.hairline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_model_input")
                            )
                            Button(
                                onClick = {
                                    if (customModelDraft.isNotBlank()) {
                                        viewModel.selectModel(customModelDraft)
                                        customModelDraft = ""
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.surfaceElevated),
                                modifier = Modifier.testTag("apply_custom_model_button")
                            ) {
                                Text("Use", color = TextPrimary)
                            }
                        }
                    }
                }
            }

            // 4. Mood & Personality Studio
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Personality & Mood",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        AgentMood.entries.forEach { mood ->
                            val selected = mood == settings.selectedMood
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) ext.accent.copy(alpha = 0.14f)
                                        else ext.surfaceElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) ext.accent else ext.hairline,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { viewModel.selectMood(mood) }
                                    .padding(12.dp)
                                    .testTag("mood_card_${mood.id}")
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${mood.title} • ${mood.badge}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = mood.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Selected mood",
                                        tint = ext.accent
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Voice System Studio
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Voice System",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            OutlinedButton(
                                onClick = { viewModel.testVoice() },
                                modifier = Modifier.testTag("test_voice_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    tint = ext.accent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Test Voice", color = TextPrimary)
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState())
                        ) {
                            VoicePreset.entries.forEach { preset ->
                                FilterChip(
                                    selected = preset == settings.voicePreset,
                                    onClick = { viewModel.selectVoicePreset(preset) },
                                    label = { Text(preset.title) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = ext.accent.copy(alpha = 0.2f),
                                        selectedLabelColor = TextPrimary
                                    )
                                )
                            }
                        }

                        Column {
                            Text(
                                text = "Voice Pitch: ${"%.2f".format(pitchSlider)}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Slider(
                                value = pitchSlider,
                                onValueChange = { pitchSlider = it },
                                onValueChangeFinished = {
                                    viewModel.updateVoicePitchAndRate(pitchSlider, speedSlider)
                                },
                                valueRange = 0.65f..1.45f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ext.accent,
                                    activeTrackColor = ext.accent
                                )
                            )
                        }

                        Column {
                            Text(
                                text = "Speaking Speed: ${"%.2f".format(speedSlider)}x",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Slider(
                                value = speedSlider,
                                onValueChange = { speedSlider = it },
                                onValueChangeFinished = {
                                    viewModel.updateVoicePitchAndRate(pitchSlider, speedSlider)
                                },
                                valueRange = 0.70f..1.45f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ext.accent,
                                    activeTrackColor = ext.accent
                                )
                            )
                        }

                        if (availableVoices.isNotEmpty()) {
                            Text(
                                text = "System Voice Profile",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextSecondary
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            ) {
                                availableVoices.take(12).forEach { voice ->
                                    val selected = settings.ttsVoiceName == voice.name
                                    FilterChip(
                                        selected = selected,
                                        onClick = { viewModel.selectTtsVoice(voice.name) },
                                        label = { Text("${voice.localeLabel} (${voice.qualityLabel})") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ext.accent.copy(alpha = 0.2f),
                                            selectedLabelColor = TextPrimary
                                        )
                                    )
                                }
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Auto-Speak AI Replies",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Switch(
                                checked = settings.autoSpeakReplies,
                                onCheckedChange = { viewModel.setAutoSpeak(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = ext.accent
                                ),
                                modifier = Modifier.testTag("auto_speak_switch")
                            )
                        }
                    }
                }
            }

            // 6. Wake Phrase, Glow & Data Reset
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = ext.surfaceGlass,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairline, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Wake Word & Edge Glow",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = wakePhraseDraft,
                                onValueChange = { wakePhraseDraft = it },
                                label = { Text("Custom Wake Phrase") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ext.accent,
                                    unfocusedBorderColor = ext.hairline,
                                    focusedTextColor = TextPrimary,
                                    unfocusedTextColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("wake_phrase_input")
                            )
                            Button(
                                onClick = { viewModel.updateWakePhrase(wakePhraseDraft) },
                                colors = ButtonDefaults.buttonColors(containerColor = ext.surfaceElevated),
                                modifier = Modifier.testTag("save_wake_phrase_button")
                            ) {
                                Text("Save", color = TextPrimary)
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Screen Edge Glow Effect",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Switch(
                                checked = settings.edgeGlowEnabled,
                                onCheckedChange = { viewModel.setEdgeGlowEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.Black,
                                    checkedTrackColor = ext.accent
                                ),
                                modifier = Modifier.testTag("edge_glow_switch")
                            )
                        }

                        OutlinedButton(
                            onClick = { viewModel.clearHistory() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                tint = ErrorCrimson,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Clear Chat History & Action Logs", color = ErrorCrimson)
                        }
                    }
                }
            }
        }
    }
}
