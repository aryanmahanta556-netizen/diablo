package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.local.ActionLogEntity
import com.example.data.local.ConversationEntity
import com.example.data.local.DiabloDao
import com.example.data.local.DocumentDraftEntity
import com.example.data.local.MemoryEntity
import com.example.data.local.MessageEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.UserProfileEntity
import com.example.data.remote.AgentToolResult
import com.example.data.remote.BackendTestResult
import com.example.data.remote.DiabloBackendClient
import com.example.data.remote.FirebaseAiService
import com.example.data.remote.StreamEvent
import com.example.domain.ActionLogEntry
import com.example.domain.ActionLogStatus
import kotlinx.coroutines.CancellationException
import com.example.domain.AiProvider
import com.example.domain.AppPreferences
import com.example.domain.ChatMessage
import com.example.domain.ConversationSummary
import com.example.domain.DeviceActionRequest
import com.example.domain.DiabloLanguage
import com.example.domain.DocumentDraft
import com.example.domain.DocumentType
import com.example.domain.MemoryCategory
import com.example.domain.MemoryItem
import com.example.domain.MemoryTag
import com.example.domain.UserProfile
import com.example.security.CryptoManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

class DiabloRepository(
    private val dao: DiabloDao,
    private val crypto: CryptoManager,
    private val prefsRepo: PreferencesRepository,
    private val firebaseAi: FirebaseAiService,
    private val backendClient: DiabloBackendClient
) {
    val preferences: Flow<AppPreferences> = prefsRepo.preferences

    // --- Conversations ---
    fun observeConversations(): Flow<List<ConversationSummary>> =
        dao.observeConversations().map { list ->
            list.map { entity ->
                ConversationSummary(
                    id = entity.id,
                    title = crypto.decrypt(entity.encryptedTitle),
                    updatedAt = entity.updatedAt,
                    messageCount = dao.countMessages(entity.id)
                )
            }
        }

    fun observeMessages(conversationId: Long): Flow<List<ChatMessage>> =
        dao.observeMessages(conversationId).map { list ->
            list.map { it.toDomain() }
        }

    suspend fun createConversation(title: String = "New Session"): Long {
        val now = System.currentTimeMillis()
        return dao.insertConversation(
            ConversationEntity(
                encryptedTitle = crypto.encrypt(title),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun renameConversation(id: Long, newTitle: String) {
        val safe = newTitle.trim().ifBlank { "Untitled Session" }
        dao.updateConversationTitle(id, crypto.encrypt(safe), System.currentTimeMillis())
    }

    suspend fun deleteConversation(id: Long) = dao.deleteConversation(id)

    suspend fun saveMessage(
        conversationId: Long,
        role: String,
        content: String,
        providerTag: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val id = dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role,
                encryptedContent = crypto.encrypt(content),
                providerTag = providerTag,
                timestamp = now
            )
        )
        dao.touchConversation(conversationId, now)
        return id
    }

    suspend fun updateMessageContent(id: Long, plainContent: String) {
        dao.updateMessageContent(id, crypto.encrypt(plainContent))
    }

    suspend fun deleteMessagesFrom(conversationId: Long, fromId: Long) {
        dao.deleteMessagesFrom(conversationId, fromId)
    }

    suspend fun getMessages(conversationId: Long): List<ChatMessage> =
        dao.getMessagesForConversation(conversationId).map { it.toDomain() }

    suspend fun searchAllMessages(query: String): List<ChatMessage> {
        if (query.isBlank()) return emptyList()
        val q = query.trim().lowercase()
        return dao.getAllMessages()
            .map { it.toDomain() }
            .filter { it.content.lowercase().contains(q) }
            .take(40)
    }

    // --- Encrypted Memory Vault ---
    fun observeMemories(): Flow<List<MemoryItem>> =
        dao.observeMemories().map { list ->
            list.map { it.toDomain() }
        }

    suspend fun getMemoryById(id: Long): MemoryItem? =
        dao.getMemoryById(id)?.toDomain()

    suspend fun searchMemories(
        query: String,
        category: MemoryCategory?,
        includeUnapproved: Boolean = false
    ): List<MemoryItem> {
        val q = query.trim().lowercase()
        val enforceApprovedOnly = category == MemoryCategory.PERSONAL && !includeUnapproved
        return dao.getAllMemories()
            .map { it.toDomain() }
            .filter { item ->
                val catOk = category == null || item.category == category
                val approvalOk = !enforceApprovedOnly || item.approvedForAi
                val qOk = q.isEmpty() ||
                    item.title.lowercase().contains(q) ||
                    item.content.lowercase().contains(q) ||
                    item.tag.displayName.lowercase().contains(q)
                catOk && approvalOk && qOk
            }
            .take(25)
    }

    suspend fun addMemory(
        title: String,
        content: String,
        category: MemoryCategory,
        syncAllowed: Boolean,
        approvedForAi: Boolean = false,
        tag: MemoryTag = MemoryTag.NOTE
    ): Long {
        // Hard privacy invariants: Business & Client memories can NEVER sync or auto-send to AI.
        val isPersonal = category == MemoryCategory.PERSONAL
        val effectiveSync = syncAllowed && isPersonal
        val effectiveApproved = approvedForAi && isPersonal
        return dao.insertMemory(
            MemoryEntity(
                encryptedTitle = crypto.encrypt(title.trim()),
                encryptedContent = crypto.encrypt(content.trim()),
                category = category.name,
                syncAllowed = effectiveSync,
                approvedForAi = effectiveApproved,
                tag = tag.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun updateMemory(item: MemoryItem) {
        val isPersonal = item.category == MemoryCategory.PERSONAL
        val effectiveSync = item.syncAllowed && isPersonal
        val effectiveApproved = item.approvedForAi && isPersonal
        dao.updateMemory(
            MemoryEntity(
                id = item.id,
                encryptedTitle = crypto.encrypt(item.title.trim()),
                encryptedContent = crypto.encrypt(item.content.trim()),
                category = item.category.name,
                syncAllowed = effectiveSync,
                approvedForAi = effectiveApproved,
                tag = item.tag.name,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(id: Long) = dao.deleteMemory(id)

    suspend fun syncAuthorizedMemories(): BackendTestResult {
        val prefs = prefsRepo.preferences.first()
        val token = prefsRepo.getSessionToken()
        val deviceId = prefsRepo.ensureDeviceId()
        // Hard privacy boundary: NEVER upload Business, Client, or local-only memories.
        val allowed = dao.getAllMemories()
            .map { it.toDomain() }
            .filter { it.syncAllowed && it.category == MemoryCategory.PERSONAL }
        val result = backendClient.syncMemories(prefs.backendBaseUrl, token, deviceId, allowed)
        if (result.ok) {
            prefsRepo.recordSyncTimestamp()
        }
        return result
    }

    // --- Encrypted Action Log ---
    fun observeActionLogs(): Flow<List<ActionLogEntry>> =
        dao.observeActionLogs().map { list ->
            list.map { it.toDomain() }
        }

    suspend fun logAction(
        actionName: String,
        summary: String,
        status: ActionLogStatus,
        requiresApproval: Boolean,
        requiresBiometric: Boolean
    ) {
        dao.insertActionLog(
            ActionLogEntity(
                actionName = actionName,
                encryptedSummary = crypto.encrypt(summary),
                status = status.name,
                requiresApproval = requiresApproval,
                requiresBiometric = requiresBiometric,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    suspend fun clearActionLogs() = dao.clearActionLogs()

    // --- Documents & Profile ---
    fun observeDrafts(): Flow<List<DocumentDraft>> =
        dao.observeDrafts().map { list -> list.map { it.toDomain() } }

    suspend fun saveDraft(draft: DocumentDraft): Long {
        val entity = DocumentDraftEntity(
            id = draft.id,
            type = draft.type.name,
            encryptedTitle = crypto.encrypt(draft.title.trim().ifBlank { draft.type.displayName }),
            encryptedContent = crypto.encrypt(draft.content),
            updatedAt = System.currentTimeMillis()
        )
        return if (draft.id == 0L) {
            dao.insertDraft(entity)
        } else {
            dao.updateDraft(entity)
            draft.id
        }
    }

    suspend fun deleteDraft(id: Long) = dao.deleteDraft(id)

    fun observeProfile(): Flow<UserProfile> =
        dao.observeProfile().map { entity -> entity?.let { decodeProfile(it.encryptedJson) } ?: UserProfile() }

    suspend fun getProfile(): UserProfile =
        dao.getProfile()?.let { decodeProfile(it.encryptedJson) } ?: UserProfile()

    suspend fun saveProfile(profile: UserProfile) {
        val json = JSONObject()
            .put("fullName", profile.fullName)
            .put("email", profile.email)
            .put("phone", profile.phone)
            .put("location", profile.location)
            .put("education", profile.education)
            .put("workExperience", profile.workExperience)
            .put("skills", profile.skills)
            .put("achievements", profile.achievements)
            .put("target", profile.targetInstitutionOrRole)
            .put("extraNotes", profile.extraNotes)
            .toString()
        dao.upsertProfile(
            UserProfileEntity(
                id = 1,
                encryptedJson = crypto.encrypt(json),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    // --- AI Chat Routing with Multi-Step Agent Loop & Automatic Fallback ---
    suspend fun streamAssistantReply(
        history: List<ChatMessage>,
        userPrompt: String,
        executeTool: suspend (DeviceActionRequest) -> AgentToolResult,
        onEvent: suspend (StreamEvent) -> Unit
    ): Pair<String, String> {
        val prefs = prefsRepo.preferences.first()
        // Privacy boundary: NEVER send unapproved, Business, or Client memories to cloud models automatically.
        val authorizedMemories = dao.getAllMemories()
            .map { it.toDomain() }
            .filter { it.approvedForAi && it.category == MemoryCategory.PERSONAL }
        val profile = getProfile()
        val sysPrompt = firebaseAi.buildSystemPrompt(prefs.language, authorizedMemories, profile)
        val start = System.currentTimeMillis()

        return try {
            val result = when (prefs.activeProvider) {
                AiProvider.FIREBASE_GEMINI -> {
                    firebaseAi.streamChat(history, userPrompt, prefs.language, authorizedMemories, profile, executeTool, onEvent)
                }
                AiProvider.CENTRAL_BACKEND_GEMINI, AiProvider.CENTRAL_BACKEND_NVIDIA -> {
                    val token = prefsRepo.getSessionToken()
                    val backendProvider = if (prefs.activeProvider == AiProvider.CENTRAL_BACKEND_NVIDIA) "nvidia" else "gemini"
                    val modelOverride = if (backendProvider == "nvidia") prefs.nvidiaModelOverride else prefs.backendModelOverride
                    if (prefs.backendBaseUrl.isBlank()) {
                        if (prefs.autoFallback) {
                            firebaseAi.streamChat(history, userPrompt, prefs.language, authorizedMemories, profile, executeTool, onEvent)
                        } else {
                            throw IllegalStateException("Central backend URL is not configured in Settings.")
                        }
                    } else {
                        var emittedAny = false
                        try {
                            val text = backendClient.streamChat(
                                baseUrl = prefs.backendBaseUrl,
                                sessionToken = token,
                                provider = backendProvider,
                                modelOverride = modelOverride,
                                systemPrompt = sysPrompt,
                                history = history,
                                userPrompt = userPrompt,
                                onDelta = { acc ->
                                    emittedAny = true
                                    onEvent(StreamEvent.TextDelta("", acc))
                                }
                            )
                            val tag = if (backendProvider == "nvidia") "backend:nvidia" else "backend:gemini"
                            onEvent(StreamEvent.Completed(text, tag))
                            text to tag
                        } catch (e: CancellationException) {
                            throw e
                        } catch (backendErr: Exception) {
                            if (!emittedAny && prefs.autoFallback) {
                                firebaseAi.streamChat(history, userPrompt, prefs.language, authorizedMemories, profile, executeTool, onEvent)
                            } else {
                                throw backendErr
                            }
                        }
                    }
                }
            }
            prefsRepo.recordUsage(true, System.currentTimeMillis() - start)
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            prefsRepo.recordUsage(false, System.currentTimeMillis() - start)
            throw e
        }
    }

    suspend fun generateDocument(
        type: DocumentType,
        profile: UserProfile,
        targetPrompt: String,
        language: DiabloLanguage,
        onChunk: suspend (String) -> Unit
    ): String {
        val start = System.currentTimeMillis()
        return try {
            val out = firebaseAi.streamDocument(type, profile, targetPrompt, language, onChunk)
            prefsRepo.recordUsage(true, System.currentTimeMillis() - start)
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            prefsRepo.recordUsage(false, System.currentTimeMillis() - start)
            throw e
        }
    }

    suspend fun analyzeImage(
        inputBitmap: Bitmap,
        question: String,
        language: DiabloLanguage,
        onChunk: suspend (String) -> Unit
    ): Pair<String, String> {
        val start = System.currentTimeMillis()
        return try {
            val out = firebaseAi.streamAnalyzeImage(inputBitmap, question, language, onChunk)
            prefsRepo.recordUsage(true, System.currentTimeMillis() - start)
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            prefsRepo.recordUsage(false, System.currentTimeMillis() - start)
            throw e
        }
    }

    internal suspend fun buildAuthorizedSystemPrompt(): String {
        val prefs = prefsRepo.preferences.first()
        val authorizedMemories = dao.getAllMemories()
            .map { it.toDomain() }
            .filter { it.approvedForAi && it.category == MemoryCategory.PERSONAL }
        val profile = getProfile()
        return firebaseAi.buildSystemPrompt(prefs.language, authorizedMemories, profile)
    }

    internal fun deviceTools() = firebaseAi.buildDeviceTools()
    internal fun parseToolCall(call: com.google.firebase.ai.type.FunctionCallPart) = firebaseAi.parseFunctionCall(call)

    suspend fun editImage(inputBitmap: Bitmap, instruction: String): Bitmap {
        val start = System.currentTimeMillis()
        return try {
            val out = firebaseAi.editImageWithAi(inputBitmap, instruction)
            prefsRepo.recordUsage(true, System.currentTimeMillis() - start)
            out
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            prefsRepo.recordUsage(false, System.currentTimeMillis() - start)
            throw e
        }
    }

    // --- Backend Settings Passthrough ---
    suspend fun fetchBackendModels(): Pair<List<String>, String> {
        val prefs = prefsRepo.preferences.first()
        return backendClient.fetchModels(prefs.backendBaseUrl, prefsRepo.getSessionToken())
    }

    suspend fun saveSelectedNvidiaModel(modelId: String) {
        val prefs = prefsRepo.preferences.first()
        prefsRepo.setBackendConfig(
            prefs.backendBaseUrl,
            prefs.backendModelOverride,
            modelId,
            prefs.windowsCompanionName
        )
    }

    suspend fun testBackendConnection(): BackendTestResult {
        val prefs = prefsRepo.preferences.first()
        return backendClient.testConnection(prefs.backendBaseUrl, prefsRepo.getSessionToken())
    }

    suspend fun registerDevice(): BackendTestResult {
        val prefs = prefsRepo.preferences.first()
        val id = prefsRepo.ensureDeviceId()
        return backendClient.registerDevice(
            prefs.backendBaseUrl,
            prefsRepo.getSessionToken(),
            id,
            android.os.Build.MODEL ?: "Android Device"
        )
    }

    // --- Mappers ---
    private fun MessageEntity.toDomain() = ChatMessage(
        id = id,
        conversationId = conversationId,
        role = role,
        content = crypto.decrypt(encryptedContent),
        timestamp = timestamp,
        providerTag = providerTag
    )

    private fun MemoryEntity.toDomain() = MemoryItem(
        id = id,
        title = crypto.decrypt(encryptedTitle),
        content = crypto.decrypt(encryptedContent),
        category = runCatching { MemoryCategory.valueOf(category) }.getOrDefault(MemoryCategory.PERSONAL),
        syncAllowed = syncAllowed,
        approvedForAi = approvedForAi && runCatching { MemoryCategory.valueOf(category) }.getOrDefault(MemoryCategory.PERSONAL) == MemoryCategory.PERSONAL,
        tag = runCatching { MemoryTag.valueOf(tag) }.getOrDefault(MemoryTag.NOTE),
        updatedAt = updatedAt
    )

    private fun DocumentDraftEntity.toDomain() = DocumentDraft(
        id = id,
        type = runCatching { DocumentType.valueOf(type) }.getOrDefault(DocumentType.SOP),
        title = crypto.decrypt(encryptedTitle),
        content = crypto.decrypt(encryptedContent),
        updatedAt = updatedAt
    )

    private fun ActionLogEntity.toDomain() = ActionLogEntry(
        id = id,
        actionName = actionName,
        summary = crypto.decrypt(encryptedSummary),
        status = runCatching { ActionLogStatus.valueOf(status) }.getOrDefault(ActionLogStatus.EXECUTED),
        requiresApproval = requiresApproval,
        requiresBiometric = requiresBiometric,
        timestamp = timestamp
    )

    private fun decodeProfile(encryptedJson: String): UserProfile {
        val raw = crypto.decrypt(encryptedJson)
        if (raw.isBlank() || raw.startsWith("[Encrypted")) return UserProfile()
        return runCatching {
            val o = JSONObject(raw)
            UserProfile(
                fullName = o.optString("fullName"),
                email = o.optString("email"),
                phone = o.optString("phone"),
                location = o.optString("location"),
                education = o.optString("education"),
                workExperience = o.optString("workExperience"),
                skills = o.optString("skills"),
                achievements = o.optString("achievements"),
                targetInstitutionOrRole = o.optString("target"),
                extraNotes = o.optString("extraNotes")
            )
        }.getOrDefault(UserProfile())
    }
}
