package com.example.platform

import android.annotation.SuppressLint
import android.util.Log
import com.example.data.remote.AgentToolResult
import com.example.data.repository.DiabloRepository
import com.example.domain.DeviceActionRequest
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ActivityDetectionConfig
import com.google.firebase.ai.type.AudioTranscriptionConfig
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.LiveAudioConversationConfig
import com.google.firebase.ai.type.LiveSession
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.RealtimeInputConfig
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.liveGenerationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

enum class GeminiLivePhase {
    IDLE,
    CONNECTING,
    ACTIVE,
    ERROR
}

data class GeminiLiveUiState(
    val phase: GeminiLivePhase = GeminiLivePhase.IDLE,
    val statusText: String = "",
    val liveUserTranscript: String = "",
    val liveModelTranscript: String = "",
    val errorMessage: String? = null
)

/**
 * Natural two-way voice conversation powered by Gemini Live (`gemini-3.8-live`)
 * through Firebase AI Logic (App Check secured, zero API key in APK).
 *
 * - Real barge-in interruption via `enableInterruptions = true` & `ActivityHandling.INTERRUPT`.
 * - Reuses the exact same tool declarations and approval/biometric gates as text chat.
 */
@OptIn(PublicPreviewAPI::class)
class GeminiLiveManager(
    private val repository: DiabloRepository
) {
    private val _state = MutableStateFlow(GeminiLiveUiState())
    val state: StateFlow<GeminiLiveUiState> = _state.asStateFlow()

    private var activeSession: LiveSession? = null
    private var sessionJob: Job? = null
    private val userBuffer = StringBuilder()
    private val modelBuffer = StringBuilder()

    @SuppressLint("MissingPermission")
    fun startSession(
        scope: CoroutineScope,
        liveVoiceName: String = "CHARON",
        executeTool: suspend (DeviceActionRequest) -> AgentToolResult,
        onTurnSaved: (userText: String, modelText: String) -> Unit
    ) {
        if (_state.value.phase == GeminiLivePhase.CONNECTING || _state.value.phase == GeminiLivePhase.ACTIVE) {
            return
        }
        userBuffer.clear()
        modelBuffer.clear()
        _state.value = GeminiLiveUiState(
            phase = GeminiLivePhase.CONNECTING,
            statusText = "Connecting to live voice..."
        )

        val chosenVoice = liveVoiceName.trim().uppercase().ifBlank { "CHARON" }
        sessionJob?.cancel()
        sessionJob = scope.launch(Dispatchers.IO) {
            try {
                val basePrompt = repository.buildAuthorizedSystemPrompt()
                val livePrompt = buildString {
                    appendLine(basePrompt)
                    appendLine()
                    appendLine("LIVE VOICE RULES:")
                    appendLine("- Maintain a calm, sharp, loyal British-English style delivery with light dry wit. Address the user as \"sir\".")
                    appendLine("- Short spoken turns: confirm, act, report. For multi-step commands, call declare_task_plan, run safe steps immediately, pause only where approval is needed, and briefly report what was done and what wasn't.")
                    appendLine("- Say \"Right away, sir.\" only when actually running a tool or task. Briefly warn about risks or better options. Never claim a task is done unless a tool confirms success.")
                    appendLine("- The user may interrupt you at any time — stop cleanly and adapt immediately.")
                    appendLine("- For calls by name ('Call Ma'), use call_contact. For deletions, alarms, timers, web search, navigation, saving memories, or any Business/Client/unapproved memory access, tell the user you are requesting approval and wait for the tool response.")
                    appendLine("- Use only approved Personal memories; suggest saving lasting preferences, projects, or people via save_memory, and save only after the user agrees.")
                }

                val liveModel = Firebase.ai.liveModel(
                    modelName = MODEL_GEMINI_LIVE,
                    generationConfig = liveGenerationConfig {
                        responseModality = ResponseModality.AUDIO
                        speechConfig = SpeechConfig(voice = Voice(chosenVoice))
                        inputAudioTranscription = AudioTranscriptionConfig()
                        outputAudioTranscription = AudioTranscriptionConfig()
                        realtimeInputConfig = RealtimeInputConfig.builder()
                            .setAutomaticActivityDetection(
                                ActivityDetectionConfig.builder()
                                    .setStartSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                                    .setEndSensitivity(ActivityDetectionConfig.Sensitivity.LOW)
                                    .setPrefixPaddingMs(20)
                                    .setSilenceDurationMs(550)
                                    .build()
                            )
                            .setActivityHandling(RealtimeInputConfig.ActivityHandling.INTERRUPT)
                            .build()
                    },
                    tools = listOf(repository.deviceTools()),
                    systemInstruction = content { text(livePrompt) }
                )

                val session = liveModel.connect()
                activeSession = session
                _state.value = GeminiLiveUiState(
                    phase = GeminiLivePhase.ACTIVE,
                    statusText = "Live — speak naturally, interrupt anytime"
                )

                val config = LiveAudioConversationConfig.Builder()
                    .setEnableInterruptions(true)
                    .setFunctionCallHandler { call: FunctionCallPart ->
                        val parsed = repository.parseToolCall(call)
                        if (parsed == null) {
                            FunctionResponsePart(
                                name = call.name,
                                response = buildJsonObject {
                                    put("ok", false)
                                    put("error", "Unsupported or malformed arguments for '${call.name}'.")
                                },
                                id = call.id
                            )
                        } else {
                            _state.value = _state.value.copy(
                                statusText = if (parsed.requiresConfirmation) {
                                    "Awaiting approval: ${parsed.title}"
                                } else {
                                    "Running: ${parsed.title}"
                                }
                            )
                            // Routes through the exact same AssistantViewModel approval + biometric gate!
                            val toolResult = runBlocking {
                                executeTool(parsed)
                            }
                            _state.value = _state.value.copy(
                                statusText = "Live — speak naturally, interrupt anytime"
                            )
                            FunctionResponsePart(
                                name = call.name,
                                response = toolResult.payload,
                                id = call.id
                            )
                        }
                    }
                    .setTranscriptHandler { input, output ->
                        val inText = input?.text
                        if (!inText.isNullOrBlank()) {
                            userBuffer.append(inText)
                            _state.value = _state.value.copy(
                                liveUserTranscript = userBuffer.toString().trim()
                            )
                        }
                        val outText = output?.text
                        if (!outText.isNullOrBlank()) {
                            modelBuffer.append(outText)
                            _state.value = _state.value.copy(
                                liveModelTranscript = modelBuffer.toString().trim()
                            )
                        }
                    }
                    .setGoAwayHandler {
                        flushTranscripts(onTurnSaved)
                        _state.value = _state.value.copy(
                            statusText = "Live session ending soon — reconnect to continue."
                        )
                    }
                    .build()

                session.startAudioConversation(config)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Gemini Live session error", e)
                _state.value = GeminiLiveUiState(
                    phase = GeminiLivePhase.ERROR,
                    statusText = "Live voice unavailable",
                    errorMessage = e.localizedMessage
                        ?: "Failed to start Gemini Live ($MODEL_GEMINI_LIVE). Check internet and App Check."
                )
            } finally {
                flushTranscripts(onTurnSaved)
                activeSession = null
            }
        }
    }

    fun stopSession(scope: CoroutineScope) {
        val session = activeSession
        activeSession = null
        sessionJob?.cancel()
        sessionJob = null
        runCatching { session?.stopAudioConversation() }
        if (session != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { session.close() }
            }
        }
        _state.value = GeminiLiveUiState(phase = GeminiLivePhase.IDLE)
    }

    fun clearError() {
        if (_state.value.phase == GeminiLivePhase.ERROR) {
            _state.value = GeminiLiveUiState(phase = GeminiLivePhase.IDLE)
        }
    }

    private fun flushTranscripts(onTurnSaved: (userText: String, modelText: String) -> Unit) {
        val u = userBuffer.toString().trim()
        val m = modelBuffer.toString().trim()
        userBuffer.clear()
        modelBuffer.clear()
        if (u.isNotBlank() || m.isNotBlank()) {
            onTurnSaved(u, m)
        }
    }

    companion object {
        private const val TAG = "GeminiLiveManager"
        const val MODEL_GEMINI_LIVE = "gemini-3.8-live"
    }
}
