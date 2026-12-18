package com.example.data.remote

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.local.ChatMessageEntity
import com.example.model.AgentMood
import com.example.model.DeviceAction
import com.example.model.GeminiModelOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

sealed interface GeminiStreamEvent {
    data class Delta(val accumulatedText: String) : GeminiStreamEvent
    data class Completed(val cleanText: String, val action: DeviceAction?) : GeminiStreamEvent
}

class GeminiApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchAvailableModels(apiKey: String): Result<List<GeminiModelOption>> =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            if (cleanKey.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter a Gemini API key first."))
            }
            try {
                val request = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models?key=$cleanKey")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        val errorMsg = parseApiError(body, response.code)
                        return@withContext Result.failure(IllegalStateException(errorMsg))
                    }
                    val root = JSONObject(body)
                    val modelsArray = root.optJSONArray("models") ?: JSONArray()
                    val result = mutableListOf<GeminiModelOption>()
                    for (i in 0 until modelsArray.length()) {
                        val obj = modelsArray.optJSONObject(i) ?: continue
                        val methods = obj.optJSONArray("supportedGenerationMethods")
                        var supportsGenerate = false
                        if (methods != null) {
                            for (m in 0 until methods.length()) {
                                if (methods.optString(m) == "generateContent") {
                                    supportsGenerate = true
                                    break
                                }
                            }
                        }
                        if (!supportsGenerate) continue
                        val rawName = obj.optString("name") // e.g. "models/gemini-2.5-flash"
                        val id = rawName.removePrefix("models/")
                        if (!id.contains("gemini", ignoreCase = true)) continue
                        val displayName = obj.optString("displayName").ifBlank { id }
                        val tag = when {
                            id.contains("3.1") -> "3.1 Latest"
                            id.contains("3") -> "3.x Series"
                            id.contains("2.5") -> "2.5 Series"
                            else -> "Live"
                        }
                        result.add(
                            GeminiModelOption(
                                id = id,
                                displayName = displayName,
                                tag = tag,
                                isLiveFetched = true
                            )
                        )
                    }
                    val sorted = result.sortedByDescending { it.id }
                    Result.success(sorted)
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun streamChat(
        apiKey: String,
        modelId: String,
        mood: AgentMood,
        appLanguage: com.example.model.AppLanguage = com.example.model.AppLanguage.ENGLISH,
        history: List<ChatMessageEntity>,
        userPrompt: String,
        imageBitmap: Bitmap?,
        screenContext: String,
        accessibilityEnabled: Boolean,
        conciseForVoice: Boolean = false
    ): Flow<GeminiStreamEvent> = flow {
        val cleanKey = apiKey.trim()
        if (cleanKey.isBlank()) {
            throw IllegalStateException("No Gemini API key configured. Open Settings to paste your Gemini API key.")
        }
        val cleanModel = modelId.trim().removePrefix("models/")
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:streamGenerateContent?alt=sse&key=$cleanKey"

        val systemPrompt = buildSystemInstruction(
            mood = mood,
            appLanguage = appLanguage,
            screenContext = screenContext,
            accessibilityEnabled = accessibilityEnabled,
            conciseForVoice = conciseForVoice
        )

        val payload = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().apply {
                    put(JSONObject().put("text", systemPrompt))
                })
            })
            val contentsArray = JSONArray()
            history.takeLast(12).forEach { msg ->
                if (msg.content.isNotBlank()) {
                    contentsArray.put(JSONObject().apply {
                        put("role", if (msg.role == "model") "model" else "user")
                        put("parts", JSONArray().apply {
                            put(JSONObject().put("text", msg.content))
                        })
                    })
                }
            }
            val currentParts = JSONArray()
            if (imageBitmap != null) {
                val base64Jpeg = encodeBitmapBase64(imageBitmap)
                currentParts.put(JSONObject().apply {
                    put("inlineData", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", base64Jpeg)
                    })
                })
            }
            currentParts.put(JSONObject().put("text", userPrompt.ifBlank { "Describe what you see and help me." }))
            contentsArray.put(JSONObject().apply {
                put("role", "user")
                put("parts", currentParts)
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("temperature", if (mood == AgentMood.CYBER_CODER) 0.35 else 0.75)
                put("maxOutputTokens", 2048)
            })
        }

        val request = Request.Builder()
            .url(url)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val accumulated = StringBuilder()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty()
                throw IllegalStateException(parseApiError(errBody, response.code))
            }
            val bodyStream = response.body?.byteStream()
                ?: throw IllegalStateException("Empty response stream from Gemini.")
            BufferedReader(InputStreamReader(bodyStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val jsonStr = trimmed.removePrefix("data:").trim()
                    if (jsonStr.isEmpty() || jsonStr == "[DONE]") continue
                    val chunkText = extractTextFromSseChunk(jsonStr)
                    if (chunkText.isNotEmpty()) {
                        accumulated.append(chunkText)
                        val visibleText = stripIncompleteActionTag(accumulated.toString())
                        emit(GeminiStreamEvent.Delta(visibleText))
                    }
                }
            }
        }

        val rawFull = accumulated.toString().trim()
        if (rawFull.isBlank()) {
            throw IllegalStateException("Model returned an empty response.")
        }
        val (cleanText, action) = parseActionDirective(rawFull)
        emit(GeminiStreamEvent.Completed(cleanText = cleanText, action = action))
    }.flowOn(Dispatchers.IO)

    private fun buildSystemInstruction(
        mood: AgentMood,
        appLanguage: com.example.model.AppLanguage,
        screenContext: String,
        accessibilityEnabled: Boolean,
        conciseForVoice: Boolean
    ): String {
        return buildString {
            appendLine(mood.systemInstruction)
            appendLine()
            appendLine("IDENTITY: You are AGENT AI, an intelligent personal Android assistant.")
            appendLine("LANGUAGE PREFERENCE: ${appLanguage.aiLanguageHint}")
            if (conciseForVoice) {
                appendLine("VOICE MODE: Keep replies natural, warm, and concise (1-3 spoken sentences unless detailed steps are requested).")
            }
            if (accessibilityEnabled) {
                appendLine("DEVICE CONTROL CAPABILITY (Accessibility Enabled):")
                appendLine("If the user asks you to perform a device action (open an app, tap something on screen, scroll, type text, go back, go home, open notifications, take a screenshot, dial a number, set an alarm, or open a URL), respond naturally AND append exactly ONE action directive at the very end in this exact format:")
                appendLine("""[[AGENT_ACTION:{"type":"ACTION_TYPE","target":"TARGET","text":"TEXT","x":0,"y":0}]]""")
                appendLine("Allowed ACTION_TYPE values:")
                appendLine("- open_app (target = app name like 'YouTube', 'WhatsApp', 'Settings', 'Camera')")
                appendLine("- tap_text (target = visible text or button label to tap)")
                appendLine("- tap_xy (x = screen X pixel, y = screen Y pixel)")
                appendLine("- scroll_down / scroll_up")
                appendLine("- type_text (text = text to type into focused/editable field)")
                appendLine("- go_back / go_home / open_recents / open_notifications / take_screenshot")
                appendLine("- open_url (target = https://...)")
                appendLine("- dial_number (target = phone number)")
                appendLine("- set_alarm (target = 'HH:MM', text = label)")
                appendLine("Only emit [[AGENT_ACTION:...]] when the user clearly wants an action performed.")
            } else {
                appendLine("NOTE: Accessibility screen control is currently OFF. You can still open apps/URLs via standard intents if needed, or gently mention enabling Accessibility in Powers if they ask to tap inside other apps.")
            }
            if (screenContext.isNotBlank()) {
                appendLine()
                appendLine("CURRENT SCREEN CONTEXT:")
                appendLine(screenContext.take(2500))
            }
        }
    }

    private fun extractTextFromSseChunk(jsonStr: String): String {
        return try {
            val obj = JSONObject(jsonStr)
            val candidates = obj.optJSONArray("candidates") ?: return ""
            if (candidates.length() == 0) return ""
            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: return ""
            val parts = content.optJSONArray("parts") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                if (part.optBoolean("thought", false)) continue
                val txt = part.optString("text", "")
                if (txt.isNotEmpty()) sb.append(txt)
            }
            sb.toString()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parseApiError(body: String, code: Int): String {
        return try {
            val obj = JSONObject(body)
            val err = obj.optJSONObject("error")
            val msg = err?.optString("message").orEmpty()
            if (msg.isNotBlank()) "Gemini API ($code): $msg" else "Gemini API error HTTP $code"
        } catch (_: Exception) {
            "Gemini API error HTTP $code"
        }
    }

    private fun encodeBitmapBase64(bitmap: Bitmap): String {
        val maxDim = 1024
        val scale = minOf(1f, maxDim.toFloat() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1))
        val target = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        val stream = ByteArrayOutputStream()
        target.compress(Bitmap.CompressFormat.JPEG, 78, stream)
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun stripIncompleteActionTag(text: String): String {
        val idx = text.indexOf("[[AGENT_ACTION:")
        return if (idx >= 0) text.substring(0, idx).trim() else text
    }

    private fun parseActionDirective(raw: String): Pair<String, DeviceAction?> {
        val regex = Regex("""\[\[AGENT_ACTION:(\{.*?\})\]\]""", RegexOption.DOT_MATCHES_ALL)
        val match = regex.find(raw) ?: return raw to null
        val cleanText = raw.removeRange(match.range).trim()
        val action = try {
            val json = JSONObject(match.groupValues[1])
            DeviceAction(
                type = json.optString("type").trim(),
                target = json.optString("target").trim(),
                text = json.optString("text").trim(),
                x = json.optDouble("x", -1.0).toFloat(),
                y = json.optDouble("y", -1.0).toFloat()
            )
        } catch (_: Exception) {
            null
        }
        return cleanText to action
    }
}
