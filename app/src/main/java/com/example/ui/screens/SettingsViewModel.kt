package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.repository.DiabloRepository
import com.example.domain.AiProvider
import com.example.domain.AppPreferences
import com.example.domain.DiabloLanguage
import com.example.domain.LanguageSupportStatus
import com.example.domain.TtsVoiceOption
import com.example.platform.VoiceManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val repository: DiabloRepository,
    private val prefsRepo: PreferencesRepository,
    private val voiceManager: VoiceManager
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = repository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val languageSupport: StateFlow<List<LanguageSupportStatus>> = voiceManager.languageSupport
    val availableVoices: StateFlow<List<TtsVoiceOption>> = voiceManager.availableVoices

    private val _hasSessionToken = MutableStateFlow(false)
    val hasSessionToken: StateFlow<Boolean> = _hasSessionToken.asStateFlow()

    private val _backendStatus = MutableStateFlow<String?>(null)
    val backendStatus: StateFlow<String?> = _backendStatus.asStateFlow()

    private val _isTestingBackend = MutableStateFlow(false)
    val isTestingBackend: StateFlow<Boolean> = _isTestingBackend.asStateFlow()

    private val _backendModels = MutableStateFlow<List<String>>(emptyList())
    val backendModels: StateFlow<List<String>> = _backendModels.asStateFlow()

    private val _isFetchingModels = MutableStateFlow(false)
    val isFetchingModels: StateFlow<Boolean> = _isFetchingModels.asStateFlow()

    init {
        viewModelScope.launch {
            prefsRepo.ensureDeviceId()
            _hasSessionToken.value = prefsRepo.hasSessionToken()
            voiceManager.refreshLanguageSupport()
        }
    }

    fun setProvider(provider: AiProvider) {
        viewModelScope.launch { prefsRepo.setProvider(provider) }
    }

    fun setAutoFallback(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoFallback(enabled) }
    }

    fun setLanguage(lang: DiabloLanguage) {
        viewModelScope.launch { prefsRepo.setLanguage(lang) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAutoSpeak(enabled) }
    }

    fun setConversationMode(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setConversationMode(enabled) }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setWakeWordEnabled(enabled) }
    }

    fun setTtsRate(rate: Float) {
        viewModelScope.launch { prefsRepo.setTtsRate(rate) }
    }

    fun setTtsPitch(pitch: Float) {
        viewModelScope.launch { prefsRepo.setTtsPitch(pitch) }
    }

    fun setTtsVoiceName(voiceName: String) {
        viewModelScope.launch { prefsRepo.setTtsVoiceName(voiceName) }
    }

    fun setLiveVoiceName(voiceId: String) {
        viewModelScope.launch { prefsRepo.setLiveVoiceName(voiceId) }
    }

    fun setStartupChimeEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setStartupChimeEnabled(enabled) }
    }

    fun previewTtsVoice(voiceName: String) {
        val p = preferences.value
        voiceManager.previewVoice(voiceName, p.ttsRate, p.ttsPitch)
    }

    fun previewCurrentVoice() {
        val p = preferences.value
        voiceManager.previewVoice(p.ttsVoiceName, p.ttsRate, p.ttsPitch)
    }

    fun previewStartupChime() {
        voiceManager.playStartupChime()
    }

    fun resetCalmBritishVoiceDefaults() {
        viewModelScope.launch {
            prefsRepo.setTtsVoiceName("")
            prefsRepo.setTtsRate(0.96f)
            prefsRepo.setTtsPitch(0.88f)
            prefsRepo.setLiveVoiceName("CHARON")
        }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch { prefsRepo.setAppLockEnabled(enabled) }
    }

    fun setSessionTimeout(minutes: Int) {
        viewModelScope.launch { prefsRepo.setSessionTimeout(minutes) }
    }

    fun saveBackendConfig(baseUrl: String, geminiModel: String, nvidiaModel: String, companionName: String, token: String) {
        viewModelScope.launch {
            prefsRepo.setBackendConfig(baseUrl, geminiModel, nvidiaModel, companionName)
            if (token.isNotBlank()) {
                prefsRepo.saveSessionToken(token)
                _hasSessionToken.value = true
            }
            _backendStatus.value = "Configuration saved. Session token encrypted via Android Keystore."
        }
    }

    fun revokeToken() {
        viewModelScope.launch {
            prefsRepo.revokeSessionToken()
            _hasSessionToken.value = false
            _backendStatus.value = "Local session token revoked and wiped."
        }
    }

    fun testBackendConnection() {
        if (_isTestingBackend.value) return
        viewModelScope.launch {
            _isTestingBackend.value = true
            val res = repository.testBackendConnection()
            _backendStatus.value = res.message
            _isTestingBackend.value = false
        }
    }

    fun registerDevice() {
        if (_isTestingBackend.value) return
        viewModelScope.launch {
            _isTestingBackend.value = true
            val res = repository.registerDevice()
            _backendStatus.value = res.message
            _isTestingBackend.value = false
        }
    }

    fun fetchBackendModels() {
        if (_isFetchingModels.value) return
        viewModelScope.launch {
            _isFetchingModels.value = true
            val (models, msg) = repository.fetchBackendModels()
            _backendModels.value = models
            _backendStatus.value = msg
            _isFetchingModels.value = false
        }
    }

    fun selectNvidiaModel(modelId: String) {
        viewModelScope.launch {
            repository.saveSelectedNvidiaModel(modelId)
            _backendStatus.value = "Selected backend model: $modelId"
        }
    }

    fun refreshVoiceDiagnostics() {
        voiceManager.refreshLanguageSupport()
    }
}
