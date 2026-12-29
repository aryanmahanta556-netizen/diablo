package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AiProvider
import com.example.domain.AppPreferences
import com.example.domain.DiabloLanguage
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.diabloPrefsStore: DataStore<Preferences> by preferencesDataStore(name = "diablo_settings")

class PreferencesRepository(
    private val context: Context,
    private val crypto: CryptoManager
) {
    private object Keys {
        val ACTIVE_PROVIDER = stringPreferencesKey("active_provider")
        val AUTO_FALLBACK = booleanPreferencesKey("auto_fallback")
        val LANGUAGE = stringPreferencesKey("language")
        val CONVERSATION_MODE = booleanPreferencesKey("conversation_mode")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val WAKE_WORD_ENABLED = booleanPreferencesKey("wake_word_enabled")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val TTS_VOICE_NAME = stringPreferencesKey("tts_voice_name")
        val LIVE_VOICE_NAME = stringPreferencesKey("live_voice_name")
        val STARTUP_CHIME_ENABLED = booleanPreferencesKey("startup_chime_enabled")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val SESSION_TIMEOUT = intPreferencesKey("session_timeout_minutes")
        val BACKEND_URL = stringPreferencesKey("backend_base_url")
        val BACKEND_MODEL = stringPreferencesKey("backend_model_override")
        val NVIDIA_MODEL = stringPreferencesKey("nvidia_model_override")
        val WINDOWS_NAME = stringPreferencesKey("windows_companion_name")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val LAST_SYNC = longPreferencesKey("last_sync_ts")
        val TOTAL_REQUESTS = longPreferencesKey("usage_total_requests")
        val TOTAL_FAILURES = longPreferencesKey("usage_total_failures")
        val LAST_LATENCY = longPreferencesKey("usage_last_latency_ms")
        val ENC_SESSION_TOKEN = stringPreferencesKey("encrypted_session_token")
    }

    val preferences: Flow<AppPreferences> = context.diabloPrefsStore.data.map { p ->
        val provider = runCatching {
            AiProvider.valueOf(p[Keys.ACTIVE_PROVIDER] ?: AiProvider.FIREBASE_GEMINI.name)
        }.getOrDefault(AiProvider.FIREBASE_GEMINI)

        val lang = runCatching {
            DiabloLanguage.valueOf(p[Keys.LANGUAGE] ?: DiabloLanguage.ENGLISH.name)
        }.getOrDefault(DiabloLanguage.ENGLISH)

        AppPreferences(
            activeProvider = provider,
            autoFallback = p[Keys.AUTO_FALLBACK] ?: true,
            language = lang,
            conversationMode = p[Keys.CONVERSATION_MODE] ?: false,
            autoSpeakReplies = p[Keys.AUTO_SPEAK] ?: false,
            wakeWordEnabled = p[Keys.WAKE_WORD_ENABLED] ?: false,
            ttsRate = p[Keys.TTS_RATE] ?: 1.0f,
            ttsPitch = p[Keys.TTS_PITCH] ?: 1.0f,
            ttsVoiceName = p[Keys.TTS_VOICE_NAME] ?: "",
            liveVoiceName = p[Keys.LIVE_VOICE_NAME] ?: "CHARON",
            startupChimeEnabled = p[Keys.STARTUP_CHIME_ENABLED] ?: true,
            appLockEnabled = p[Keys.APP_LOCK] ?: false,
            sessionTimeoutMinutes = p[Keys.SESSION_TIMEOUT] ?: 5,
            backendBaseUrl = p[Keys.BACKEND_URL] ?: "",
            backendModelOverride = p[Keys.BACKEND_MODEL] ?: "",
            nvidiaModelOverride = p[Keys.NVIDIA_MODEL] ?: "",
            windowsCompanionName = p[Keys.WINDOWS_NAME] ?: "Desktop DIABLO Node",
            deviceId = p[Keys.DEVICE_ID] ?: "",
            lastSyncTimestamp = p[Keys.LAST_SYNC] ?: 0L,
            totalRequests = p[Keys.TOTAL_REQUESTS] ?: 0L,
            totalFailures = p[Keys.TOTAL_FAILURES] ?: 0L,
            lastLatencyMs = p[Keys.LAST_LATENCY] ?: 0L
        )
    }

    suspend fun ensureDeviceId(): String {
        val current = context.diabloPrefsStore.data.first()[Keys.DEVICE_ID]
        if (!current.isNullOrBlank()) return current
        val generated = "DIABLO-AND-" + UUID.randomUUID().toString().take(8).uppercase()
        context.diabloPrefsStore.edit { it[Keys.DEVICE_ID] = generated }
        return generated
    }

    suspend fun setProvider(provider: AiProvider) {
        context.diabloPrefsStore.edit { it[Keys.ACTIVE_PROVIDER] = provider.name }
    }

    suspend fun setAutoFallback(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.AUTO_FALLBACK] = enabled }
    }

    suspend fun setLanguage(language: DiabloLanguage) {
        context.diabloPrefsStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setConversationMode(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.CONVERSATION_MODE] = enabled }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setWakeWordEnabled(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.WAKE_WORD_ENABLED] = enabled }
    }

    suspend fun setTtsRate(rate: Float) {
        context.diabloPrefsStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.6f, 1.8f) }
    }

    suspend fun setTtsPitch(pitch: Float) {
        context.diabloPrefsStore.edit { it[Keys.TTS_PITCH] = pitch.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setTtsVoiceName(voiceName: String) {
        context.diabloPrefsStore.edit { it[Keys.TTS_VOICE_NAME] = voiceName.trim() }
    }

    suspend fun setLiveVoiceName(voiceId: String) {
        context.diabloPrefsStore.edit { it[Keys.LIVE_VOICE_NAME] = voiceId.trim().ifBlank { "CHARON" } }
    }

    suspend fun setStartupChimeEnabled(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.STARTUP_CHIME_ENABLED] = enabled }
    }

    suspend fun setAppLockEnabled(enabled: Boolean) {
        context.diabloPrefsStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    suspend fun setSessionTimeout(minutes: Int) {
        context.diabloPrefsStore.edit { it[Keys.SESSION_TIMEOUT] = minutes.coerceIn(1, 60) }
    }

    suspend fun setBackendConfig(baseUrl: String, geminiModel: String, nvidiaModel: String, companionName: String) {
        context.diabloPrefsStore.edit {
            it[Keys.BACKEND_URL] = baseUrl.trim().trimEnd('/')
            it[Keys.BACKEND_MODEL] = geminiModel.trim()
            it[Keys.NVIDIA_MODEL] = nvidiaModel.trim()
            it[Keys.WINDOWS_NAME] = companionName.trim().ifBlank { "Desktop DIABLO Node" }
        }
    }

    suspend fun saveSessionToken(rawToken: String) {
        val encrypted = if (rawToken.isBlank()) "" else crypto.encrypt(rawToken.trim())
        context.diabloPrefsStore.edit { it[Keys.ENC_SESSION_TOKEN] = encrypted }
    }

    suspend fun getSessionToken(): String {
        val encrypted = context.diabloPrefsStore.data.first()[Keys.ENC_SESSION_TOKEN] ?: ""
        return if (encrypted.isBlank()) "" else crypto.decrypt(encrypted)
    }

    suspend fun hasSessionToken(): Boolean {
        return !(context.diabloPrefsStore.data.first()[Keys.ENC_SESSION_TOKEN].isNullOrBlank())
    }

    suspend fun revokeSessionToken() {
        context.diabloPrefsStore.edit {
            it[Keys.ENC_SESSION_TOKEN] = ""
        }
    }

    suspend fun recordUsage(success: Boolean, latencyMs: Long) {
        context.diabloPrefsStore.edit {
            it[Keys.TOTAL_REQUESTS] = (it[Keys.TOTAL_REQUESTS] ?: 0L) + 1L
            if (!success) {
                it[Keys.TOTAL_FAILURES] = (it[Keys.TOTAL_FAILURES] ?: 0L) + 1L
            }
            it[Keys.LAST_LATENCY] = latencyMs
        }
    }

    suspend fun recordSyncTimestamp(ts: Long = System.currentTimeMillis()) {
        context.diabloPrefsStore.edit { it[Keys.LAST_SYNC] = ts }
    }
}
