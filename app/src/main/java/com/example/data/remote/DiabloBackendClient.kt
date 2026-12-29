package com.example.data.remote

import com.example.domain.ChatMessage
import com.example.domain.MemoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class BackendTestResult(
    val ok: Boolean,
    val message: String,
    val latencyMs: Long = 0L
)

/**
 * Authenticated HTTPS client for the optional central DIABLO backend shared with the
 * Windows desktop companion (supports server-side GEMINI_API_KEY and NVIDIA_API_KEY at
 * https://integrate.api.nvidia.com/v1).
 *
 * Security rules:
 * - Never embeds provider API keys in the APK.
 * - Rejects non-HTTPS URLs.
 * - Never logs Bearer tokens or confidential payloads.
 */
class DiabloBackendClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun validateHttpsUrl(rawBase: String): String {
        val clean = rawBase.trim().trimEnd('/')
        require(clean.startsWith("https://")) {
            "Backend URL must start with https:// for encrypted transport."
        }
        return clean
    }

    suspend fun testConnection(baseUrl: String, sessionToken: String): BackendTestResult =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) {
                return@withContext BackendTestResult(false, "No central backend URL configured.")
            }
            val start = System.currentTimeMillis()
            try {
                val clean = validateHttpsUrl(baseUrl)
                val reqBuilder = Request.Builder()
                    .url("$clean/health")
                    .get()
                if (sessionToken.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    if (resp.isSuccessful) {
                        BackendTestResult(true, "Connected (HTTP ${resp.code}) in ${latency}ms", latency)
                    } else {
                        BackendTestResult(false, "Backend returned HTTP ${resp.code}", latency)
                    }
                }
            } catch (e: Exception) {
                BackendTestResult(
                    false,
                    e.localizedMessage ?: "Connection failed. Ensure your central DIABLO server is reachable over HTTPS."
                )
            }
        }

    suspend fun registerDevice(
        baseUrl: String,
        sessionToken: String,
        deviceId: String,
        deviceName: String
    ): BackendTestResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) {
            return@withContext BackendTestResult(false, "Configure the central DIABLO backend URL in Settings first.")
        }
        try {
            val clean = validateHttpsUrl(baseUrl)
            val body = JSONObject()
                .put("device_id", deviceId)
                .put("device_name", deviceName)
                .put("platform", "android")
                .toString()
                .toRequestBody(jsonType)

            val req = Request.Builder()
                .url("$clean/v1/device/register")
                .apply {
                    if (sessionToken.isNotBlank()) addHeader("Authorization", "Bearer $sessionToken")
                }
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    BackendTestResult(true, "Device $deviceId registered with central backend.")
                } else {
                    BackendTestResult(false, "Registration rejected (HTTP ${resp.code}).")
                }
            }
        } catch (e: Exception) {
            BackendTestResult(false, e.localizedMessage ?: "Device registration failed.")
        }
    }

    suspend fun fetchModels(baseUrl: String, sessionToken: String): Pair<List<String>, String> =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) {
                return@withContext emptyList<String>() to "Configure your central DIABLO backend HTTPS URL first."
            }
            try {
                val clean = validateHttpsUrl(baseUrl)
                val reqBuilder = Request.Builder()
                    .url("$clean/v1/models")
                    .get()
                if (sessionToken.isNotBlank()) {
                    reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
                }
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext emptyList<String>() to "Backend returned HTTP ${resp.code} for /v1/models."
                    }
                    val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: JSONArray()
                    val ids = buildList {
                        for (i in 0 until arr.length()) {
                            val id = arr.optJSONObject(i)?.optString("id").orEmpty()
                            if (id.isNotBlank()) add(id)
                        }
                    }.sorted()
                    ids to "Loaded ${ids.size} verified model(s) from central backend."
                }
            } catch (e: Exception) {
                emptyList<String>() to (e.localizedMessage ?: "Failed to load models from backend.")
            }
        }

    suspend fun streamChat(
        baseUrl: String,
        sessionToken: String,
        provider: String, // "gemini" or "nvidia"
        modelOverride: String,
        systemPrompt: String,
        history: List<ChatMessage>,
        userPrompt: String,
        onDelta: suspend (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val clean = validateHttpsUrl(baseUrl)
        val messages = JSONArray()
        if (systemPrompt.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", systemPrompt))
        }
        history.filter { it.role == "user" || it.role == "model" }.takeLast(16).forEach { msg ->
            // OpenAI-compatible backends (including NVIDIA NIM) expect "assistant", not "model"
            val mappedRole = if (msg.role == "model") "assistant" else msg.role
            messages.put(JSONObject().put("role", mappedRole).put("content", msg.content))
        }
        messages.put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject()
            .put("provider", provider)
            .put("stream", true)
            .put("messages", messages)
        if (modelOverride.isNotBlank()) {
            payload.put("model", modelOverride)
        }

        val reqBuilder = Request.Builder()
            .url("$clean/v1/chat/completions")
            .post(payload.toString().toRequestBody(jsonType))
            .addHeader("Accept", "text/event-stream, application/json")
        if (sessionToken.isNotBlank()) {
            reqBuilder.addHeader("Authorization", "Bearer $sessionToken")
        }

        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Central backend returned HTTP ${resp.code} for provider '$provider'.")
            }
            val body = resp.body ?: throw IllegalStateException("Empty backend response.")
            val contentType = resp.header("Content-Type").orEmpty()
            val accumulated = StringBuilder()

            if (contentType.contains("event-stream")) {
                BufferedReader(InputStreamReader(body.byteStream())).use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.startsWith("data:")) {
                            val data = line.removePrefix("data:").trim()
                            if (data == "[DONE]") break
                            runCatching {
                                val obj = JSONObject(data)
                                val delta = obj.optJSONArray("choices")
                                    ?.optJSONObject(0)
                                    ?.optJSONObject("delta")
                                    ?.optString("content")
                                    .orEmpty()
                                    .ifBlank { obj.optString("text") }
                                if (delta.isNotEmpty()) {
                                    accumulated.append(delta)
                                    onDelta(accumulated.toString())
                                }
                            }
                        }
                        line = reader.readLine()
                    }
                }
            } else {
                val text = body.string()
                val obj = JSONObject(text)
                val reply = obj.optString("reply")
                    .ifBlank {
                        obj.optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")
                            .orEmpty()
                    }
                if (reply.isNotBlank()) {
                    accumulated.append(reply)
                    onDelta(reply)
                }
            }
            accumulated.toString()
        }
    }

    suspend fun syncMemories(
        baseUrl: String,
        sessionToken: String,
        deviceId: String,
        authorizedMemories: List<MemoryItem>
    ): BackendTestResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) {
            return@withContext BackendTestResult(
                false,
                "No central DIABLO backend URL configured. Memories remain encrypted locally on this device."
            )
        }
        try {
            val clean = validateHttpsUrl(baseUrl)
            val arr = JSONArray()
            authorizedMemories.forEach { m ->
                arr.put(
                    JSONObject()
                        .put("title", m.title)
                        .put("content", m.content)
                        .put("category", m.category.name.lowercase())
                        .put("updated_at", m.updatedAt)
                )
            }
            val payload = JSONObject()
                .put("device_id", deviceId)
                .put("memories", arr)
                .toString()
                .toRequestBody(jsonType)

            val req = Request.Builder()
                .url("$clean/v1/memory/sync")
                .apply {
                    if (sessionToken.isNotBlank()) addHeader("Authorization", "Bearer $sessionToken")
                }
                .post(payload)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    BackendTestResult(true, "Synced ${authorizedMemories.size} authorized memory item(s).")
                } else {
                    BackendTestResult(false, "Sync rejected by server (HTTP ${resp.code}).")
                }
            }
        } catch (e: Exception) {
            BackendTestResult(false, e.localizedMessage ?: "Memory sync failed.")
        }
    }
}
