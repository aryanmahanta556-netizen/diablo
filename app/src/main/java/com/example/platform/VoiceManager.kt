package com.example.platform

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.domain.DiabloLanguage
import com.example.domain.LanguageSupportStatus
import com.example.domain.TtsVoiceOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Coordinates Android SpeechRecognizer (with real RMS dB waveform telemetry),
 * Android TextToSpeech (with British-English voice discovery, previewing, and
 * gentle speaking pulse), and an original synthesized startup chime.
 */
class VoiceManager(private val context: Context) : TextToSpeech.OnInitListener {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speakingPulseStep = 0

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f) // Normalized 0f..1f
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _partialText = MutableStateFlow("")
    val partialText: StateFlow<String> = _partialText.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _languageSupport = MutableStateFlow<List<LanguageSupportStatus>>(emptyList())
    val languageSupport: StateFlow<List<LanguageSupportStatus>> = _languageSupport.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<TtsVoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<TtsVoiceOption>> = _availableVoices.asStateFlow()

    private val _ttsReadyFlow = MutableStateFlow(false)
    val ttsReadyFlow: StateFlow<Boolean> = _ttsReadyFlow.asStateFlow()

    private var onSpeechResult: ((String) -> Unit)? = null
    private var onSpeechDoneSpeaking: (() -> Unit)? = null

    private val speakingPulseRunnable = object : Runnable {
        override fun run() {
            if (!_isSpeaking.value) {
                _rmsLevel.value = 0f
                return
            }
            speakingPulseStep += 1
            val wave = 0.28f + 0.42f * ((sin(speakingPulseStep * 0.55) + 1.0) / 2.0).toFloat()
            val accent = 0.14f * ((sin(speakingPulseStep * 1.17) + 1.0) / 2.0).toFloat()
            _rmsLevel.value = (wave + accent).coerceIn(0.15f, 0.88f)
            mainHandler.postDelayed(this, 110L)
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    private fun startSpeakingPulse() {
        runOnMain {
            speakingPulseStep = 0
            mainHandler.removeCallbacks(speakingPulseRunnable)
            mainHandler.post(speakingPulseRunnable)
        }
    }

    private fun stopSpeakingPulse() {
        runOnMain {
            mainHandler.removeCallbacks(speakingPulseRunnable)
            if (!_isListening.value) {
                _rmsLevel.value = 0f
            }
        }
    }

    init {
        try {
            tts = TextToSpeech(context.applicationContext, this)
        } catch (e: Exception) {
            Log.e(TAG, "TTS initialization failed", e)
        }
    }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        _ttsReadyFlow.value = ttsReady
        if (ttsReady) {
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    _isSpeaking.value = true
                    startSpeakingPulse()
                }

                override fun onDone(utteranceId: String?) {
                    _isSpeaking.value = false
                    stopSpeakingPulse()
                    val cb = onSpeechDoneSpeaking
                    onSpeechDoneSpeaking = null
                    if (cb != null) {
                        mainHandler.post { cb() }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    _isSpeaking.value = false
                    stopSpeakingPulse()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    _isSpeaking.value = false
                    stopSpeakingPulse()
                }
            })
            refreshLanguageSupport()
        }
    }

    fun refreshLanguageSupport() {
        val srAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val statuses = DiabloLanguage.entries.map { lang ->
            val locale = Locale.forLanguageTag(lang.bcp47)
            val ttsCode = if (ttsReady) {
                tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA
            } else {
                TextToSpeech.LANG_MISSING_DATA
            }
            val ttsOk = ttsCode == TextToSpeech.LANG_AVAILABLE ||
                ttsCode == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                ttsCode == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            LanguageSupportStatus(
                language = lang,
                ttsAvailable = ttsOk,
                speechRecognizerLikelyAvailable = srAvailable
            )
        }
        _languageSupport.value = statuses
        refreshAvailableVoices()
    }

    private fun refreshAvailableVoices() {
        if (!ttsReady) {
            _availableVoices.value = emptyList()
            return
        }
        val rawVoices = runCatching { tts?.voices.orEmpty() }.getOrDefault(emptyList())
        val englishVoices = rawVoices.filter { v ->
            v.locale.language.equals("en", ignoreCase = true)
        }

        // Prioritize British English (en-GB), offline-ready voices, and voices whose identifiers
        // commonly correspond to male/lower registers (note: Android TTS does not guarantee gender tags).
        val ranked = englishVoices
            .sortedWith(
                compareByDescending<Voice> { it.locale.country.equals("GB", ignoreCase = true) }
                    .thenByDescending { !it.isNetworkConnectionRequired }
                    .thenByDescending { maleScore(it) }
                    .thenBy { it.name }
            )
            .take(16)
            .mapIndexed { idx, voice ->
                val isGb = voice.locale.country.equals("GB", ignoreCase = true)
                val tag = voice.locale.toLanguageTag()
                val shortCode = buildReadableVoiceLabel(voice, isGb, idx + 1)
                TtsVoiceOption(
                    name = voice.name,
                    displayLabel = shortCode,
                    localeTag = tag,
                    isBritish = isGb,
                    isNetworkRequired = voice.isNetworkConnectionRequired
                )
            }
        _availableVoices.value = ranked
    }

    private fun maleScore(voice: Voice): Int {
        val n = voice.name.lowercase()
        val f = voice.features?.joinToString(" ")?.lowercase().orEmpty()
        var score = 0
        if ("male" in n && "female" !in n) score += 6
        if ("male" in f && "female" !in f) score += 6
        if ("female" in n || "female" in f) score -= 6
        // Common Google TTS British-English male voice identifiers (e.g. gbb/gbd/gbr)
        if (n.contains("-gbb-") || n.contains("-gbd-") || n.contains("-gbr-") || n.endsWith("#male")) score += 4
        if (n.contains("-gba-") || n.contains("-gbc-")) score -= 2
        if (voice.quality >= Voice.QUALITY_HIGH) score += 2
        return score
    }

    private fun buildReadableVoiceLabel(voice: Voice, isGb: Boolean, index: Int): String {
        val region = when {
            isGb -> "UK"
            voice.locale.country.equals("US", ignoreCase = true) -> "US"
            voice.locale.country.equals("IN", ignoreCase = true) -> "IN"
            voice.locale.country.isNotBlank() -> voice.locale.country.uppercase()
            else -> "EN"
        }
        val offline = if (voice.isNetworkConnectionRequired) " · Online" else ""
        val hint = if (maleScore(voice) >= 4) " (male-leaning)" else ""
        val shortName = voice.name
            .substringAfterLast('-')
            .substringBefore('#')
            .take(10)
            .replaceFirstChar { it.uppercase() }
        return if (shortName.length >= 2) {
            "$region Voice $index · $shortName$hint$offline"
        } else {
            "$region Voice $index$hint$offline"
        }
    }

    private fun resolveVoiceForEnglish(preferredVoiceName: String): Voice? {
        val voices = runCatching { tts?.voices.orEmpty() }.getOrDefault(emptyList())
        if (voices.isEmpty()) return null
        if (preferredVoiceName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredVoiceName }?.let { return it }
        }
        // Otherwise pick the best available British-English offline/male-leaning voice.
        return voices
            .filter { it.locale.language.equals("en", ignoreCase = true) }
            .maxByOrNull { v ->
                var s = maleScore(v)
                if (v.locale.country.equals("GB", ignoreCase = true)) s += 20
                if (!v.isNetworkConnectionRequired) s += 8
                s
            }
    }

    fun startListening(
        language: DiabloLanguage,
        onResult: (String) -> Unit
    ) {
        runOnMain {
            startListeningOnMain(language, onResult)
        }
    }

    private fun startListeningOnMain(
        language: DiabloLanguage,
        onResult: (String) -> Unit
    ) {
        stopSpeaking()
        _voiceError.value = null
        _partialText.value = ""
        onSpeechResult = onResult

        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _voiceError.value = "Speech recognition service is not available on this device."
            return
        }

        try {
            if (speechRecognizer == null) {
                speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                    setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) {
                            _isListening.value = true
                        }

                        override fun onBeginningOfSpeech() {
                            _isListening.value = true
                        }

                        override fun onRmsChanged(rmsdB: Float) {
                            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                            _rmsLevel.value = normalized
                        }

                        override fun onBufferReceived(buffer: ByteArray?) = Unit

                        override fun onEndOfSpeech() {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                        }

                        override fun onError(error: Int) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            val msg = when (error) {
                                SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                                SpeechRecognizer.ERROR_CLIENT -> "Speech client error."
                                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required."
                                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                    "Network error during speech recognition."
                                SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that. Try again."
                                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is busy."
                                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                                SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                    "${language.displayName} voice input is not installed on this device."
                                else -> "Speech recognition error ($error)."
                            }
                            _voiceError.value = msg
                        }

                        override fun onResults(results: Bundle?) {
                            _isListening.value = false
                            _rmsLevel.value = 0f
                            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val text = matches?.firstOrNull().orEmpty().trim()
                            _partialText.value = ""
                            if (text.isNotBlank()) {
                                onSpeechResult?.invoke(text)
                            }
                        }

                        override fun onPartialResults(partialResults: Bundle?) {
                            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            _partialText.value = matches?.firstOrNull().orEmpty()
                        }

                        override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    })
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.bcp47)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.bcp47)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            _isListening.value = false
            _voiceError.value = e.localizedMessage ?: "Failed to start microphone."
        }
    }

    fun stopListening() {
        runOnMain {
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    fun speak(
        text: String,
        language: DiabloLanguage,
        rate: Float = 1.0f,
        pitch: Float = 1.0f,
        preferredVoiceName: String = "",
        onComplete: (() -> Unit)? = null
    ) {
        if (!ttsReady || text.isBlank()) {
            onComplete?.invoke()
            return
        }
        onSpeechDoneSpeaking = onComplete
        val cleanText = text
            .replace(Regex("[*_`#]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(1800)

        if (language == DiabloLanguage.ENGLISH) {
            val chosenVoice = resolveVoiceForEnglish(preferredVoiceName)
            if (chosenVoice != null) {
                runCatching { tts?.voice = chosenVoice }
                    .onFailure { tts?.language = Locale.UK }
            } else {
                val ukAvail = tts?.isLanguageAvailable(Locale.UK) ?: TextToSpeech.LANG_MISSING_DATA
                tts?.language = if (ukAvail >= TextToSpeech.LANG_AVAILABLE) Locale.UK else Locale.US
            }
        } else {
            val locale = Locale.forLanguageTag(language.bcp47)
            val avail = tts?.isLanguageAvailable(locale) ?: TextToSpeech.LANG_MISSING_DATA
            if (avail == TextToSpeech.LANG_AVAILABLE ||
                avail == TextToSpeech.LANG_COUNTRY_AVAILABLE ||
                avail == TextToSpeech.LANG_COUNTRY_VAR_AVAILABLE
            ) {
                tts?.language = locale
            } else {
                tts?.language = Locale.UK
            }
        }

        tts?.setSpeechRate(rate.coerceIn(0.6f, 1.8f))
        tts?.setPitch(pitch.coerceIn(0.6f, 1.6f))
        tts?.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun previewVoice(
        voiceName: String,
        rate: Float,
        pitch: Float
    ) {
        speak(
            text = "At your service, sir. All systems are standing by.",
            language = DiabloLanguage.ENGLISH,
            rate = rate,
            pitch = pitch,
            preferredVoiceName = voiceName
        )
    }

    /**
     * Plays a brief, original two-note ascending crystalline chime synthesized via PCM AudioTrack.
     * Zero copyrighted audio assets. Safe to call from any thread.
     */
    fun playStartupChime() {
        Thread {
            runCatching {
                val sampleRate = 44100
                val durationMs = 460
                val totalSamples = (sampleRate * durationMs) / 1000
                val pcm = ShortArray(totalSamples)

                for (i in 0 until totalSamples) {
                    val t = i.toDouble() / sampleRate.toDouble()
                    // Gentle D5 -> A5 interval (clean, calm, refined; original harmonic blend)
                    val note1 = if (t < 0.28) {
                        val env = (1.0 - exp(-t * 90.0)) * exp(-t * 10.5)
                        val body = sin(2.0 * PI * 587.33 * t) * 0.65 +
                            sin(2.0 * PI * 1174.66 * t) * 0.18
                        body * env
                    } else 0.0

                    val note2 = if (t >= 0.11) {
                        val dt = t - 0.11
                        val env = (1.0 - exp(-dt * 85.0)) * exp(-dt * 7.8)
                        val body = sin(2.0 * PI * 880.0 * dt) * 0.60 +
                            sin(2.0 * PI * 1760.0 * dt) * 0.16
                        body * env
                    } else 0.0

                    val mixed = ((note1 + note2) * 0.22 * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    pcm[i] = mixed.toShort()
                }

                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                Thread.sleep((durationMs + 120).toLong())
                track.stop()
                track.release()
            }.onFailure { err ->
                Log.w(TAG, "Startup chime skipped", err)
            }
        }.start()
    }

    fun stopSpeaking() {
        onSpeechDoneSpeaking = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        stopSpeakingPulse()
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        runOnMain {
            try {
                speechRecognizer?.destroy()
                speechRecognizer = null
            } catch (_: Exception) {
            }
        }
        try {
            tts?.stop()
            tts?.shutdown()
            tts = null
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "VoiceManager"
    }
}
