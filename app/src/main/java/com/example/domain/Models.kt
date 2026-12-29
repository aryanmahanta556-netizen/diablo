package com.example.domain

import org.json.JSONObject

const val PROVIDER_DOC_CARD = "doc_card"
const val PROVIDER_IMG_CARD = "img_card"

enum class AppTab(val label: String) {
    ASSISTANT("Assistant"),
    DOCUMENTS("Documents"),
    IMAGES("Images"),
    MEMORY("Memory"),
    SETTINGS("Settings")
}

enum class CoreState(val label: String) {
    IDLE("STANDBY"),
    LISTENING("LISTENING"),
    THINKING("PROCESSING"),
    SPEAKING("SPEAKING")
}

enum class AiProvider(val displayName: String, val subtitle: String) {
    FIREBASE_GEMINI(
        "Gemini (Firebase AI Logic)",
        "Active primary • App Check secured • No API key in APK"
    ),
    CENTRAL_BACKEND_GEMINI(
        "Central Backend (Gemini)",
        "Routes through your authenticated DIABLO HTTPS server"
    ),
    CENTRAL_BACKEND_NVIDIA(
        "Central Backend (NVIDIA NIM)",
        "Server-side NVIDIA_API_KEY • OpenAI-compatible proxy"
    )
}

enum class DiabloLanguage(
    val displayName: String,
    val nativeName: String,
    val bcp47: String
) {
    ENGLISH("English", "English", "en-US"),
    HINDI("Hindi", "हिन्दी", "hi-IN"),
    ASSAMESE("Assamese", "অসমীয়া", "as-IN")
}

enum class MemoryCategory(val displayName: String) {
    PERSONAL("Personal"),
    BUSINESS("Business"),
    CLIENT("Client")
}

enum class MemoryTag(val displayName: String) {
    PREFERENCE("Preference"),
    PROJECT("Project"),
    PERSON("Person"),
    NOTE("Note")
}

enum class DocumentType(val displayName: String, val shortLabel: String) {
    SOP("Statement of Purpose", "SOP"),
    MOTIVATION_LETTER("Motivation Letter", "Motivation"),
    COVER_LETTER("Cover Letter", "Cover Letter"),
    EUROPASS_CV("Europass-style CV", "Europass CV"),
    STUDY_PLAN("Study Plan", "Study Plan"),
    SCHOLARSHIP("Scholarship Application", "Scholarship"),
    SPONSORSHIP("Sponsorship Letter", "Sponsorship"),
    VISA_DRAFT("Visa Documentation Draft", "Visa Draft"),
    PROFESSIONAL_EMAIL("Professional Email", "Email")
}

data class ChatMessage(
    val id: Long = 0L,
    val conversationId: Long,
    val role: String, // "user", "model", "system"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerTag: String = ""
)

data class ChatDocCard(
    val draftId: Long,
    val type: DocumentType,
    val title: String,
    val content: String
) {
    fun toJson(): String = JSONObject()
        .put("draftId", draftId)
        .put("type", type.name)
        .put("title", title)
        .put("content", content)
        .toString()

    companion object {
        fun fromJson(raw: String): ChatDocCard? = runCatching {
            val o = JSONObject(raw)
            ChatDocCard(
                draftId = o.optLong("draftId", 0L),
                type = runCatching { DocumentType.valueOf(o.optString("type")) }.getOrDefault(DocumentType.SOP),
                title = o.optString("title", "Document"),
                content = o.optString("content", "")
            )
        }.getOrNull()
    }
}

data class ChatImageCard(
    val path: String,
    val undoPath: String = "",
    val instruction: String = "",
    val engine: String = "gemini" // "local" or "gemini"
) {
    fun toJson(): String = JSONObject()
        .put("path", path)
        .put("undoPath", undoPath)
        .put("instruction", instruction)
        .put("engine", engine)
        .toString()

    companion object {
        fun fromJson(raw: String): ChatImageCard? = runCatching {
            val o = JSONObject(raw)
            val path = o.optString("path", "")
            if (path.isBlank()) return@runCatching null
            ChatImageCard(
                path = path,
                undoPath = o.optString("undoPath", ""),
                instruction = o.optString("instruction", ""),
                engine = o.optString("engine", "gemini")
            )
        }.getOrNull()
    }
}

data class ConversationSummary(
    val id: Long,
    val title: String,
    val updatedAt: Long,
    val messageCount: Int = 0
)

data class MemoryItem(
    val id: Long = 0L,
    val title: String,
    val content: String,
    val category: MemoryCategory,
    val syncAllowed: Boolean = false,
    val approvedForAi: Boolean = false,
    val tag: MemoryTag = MemoryTag.NOTE,
    val updatedAt: Long = System.currentTimeMillis()
)

data class DocumentDraft(
    val id: Long = 0L,
    val type: DocumentType,
    val title: String,
    val content: String,
    val updatedAt: Long = System.currentTimeMillis()
)

data class UserProfile(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "",
    val education: String = "",
    val workExperience: String = "",
    val skills: String = "",
    val achievements: String = "",
    val targetInstitutionOrRole: String = "",
    val extraNotes: String = ""
)

data class AppPreferences(
    val activeProvider: AiProvider = AiProvider.FIREBASE_GEMINI,
    val autoFallback: Boolean = true,
    val language: DiabloLanguage = DiabloLanguage.ENGLISH,
    val conversationMode: Boolean = false,
    val autoSpeakReplies: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val ttsRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    val ttsVoiceName: String = "",
    val liveVoiceName: String = "CHARON",
    val startupChimeEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val sessionTimeoutMinutes: Int = 5,
    val backendBaseUrl: String = "",
    val backendModelOverride: String = "",
    val nvidiaModelOverride: String = "",
    val windowsCompanionName: String = "Desktop DIABLO Node",
    val deviceId: String = "",
    val lastSyncTimestamp: Long = 0L,
    val totalRequests: Long = 0L,
    val totalFailures: Long = 0L,
    val lastLatencyMs: Long = 0L
)

enum class ActionLogStatus(val label: String) {
    EXECUTED("Executed"),
    APPROVED("Approved"),
    DENIED("Denied"),
    BLOCKED("Blocked"),
    STOPPED("Stopped"),
    FAILED("Failed")
}

data class ActionLogEntry(
    val id: Long = 0L,
    val actionName: String,
    val summary: String,
    val status: ActionLogStatus,
    val requiresApproval: Boolean,
    val requiresBiometric: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

sealed class DeviceActionRequest(
    val toolName: String,
    val title: String,
    val summary: String,
    val requiresConfirmation: Boolean,
    val requiresBiometric: Boolean = false
) {
    data class OpenApp(val appName: String) :
        DeviceActionRequest(
            toolName = "open_app",
            title = "Open App",
            summary = "Launch installed app: $appName",
            requiresConfirmation = false
        )

    data class OpenDialer(val phoneNumber: String, val contactName: String = "") :
        DeviceActionRequest(
            toolName = "open_dialer",
            title = "Open Phone Dialler",
            summary = if (contactName.isNotBlank()) {
                "Open your phone dialler for $contactName ($phoneNumber). DIABLO never places the call directly."
            } else {
                "Open your phone dialler pre-filled with: $phoneNumber. DIABLO never places the call directly."
            },
            requiresConfirmation = true,
            requiresBiometric = true
        )

    data class CallContact(val query: String) :
        DeviceActionRequest(
            toolName = "call_contact",
            title = "Find Contact to Call",
            summary = "Look up \"$query\" in your contacts and ask before opening the dialler.",
            requiresConfirmation = false
        )

    data class DraftSms(val phoneNumber: String, val message: String) :
        DeviceActionRequest(
            toolName = "draft_sms",
            title = "Draft SMS Message",
            summary = "Prepare SMS draft to $phoneNumber:\n\n\"$message\"\n(Opens draft only — never sends automatically.)",
            requiresConfirmation = false
        )

    data class DraftEmail(val recipient: String, val subject: String, val body: String) :
        DeviceActionRequest(
            toolName = "draft_email",
            title = "Draft Email",
            summary = "Prepare email draft to $recipient\nSubject: $subject\n(Opens draft only — never sends automatically.)",
            requiresConfirmation = false
        )

    data class SetAlarm(val hour: Int, val minute: Int, val label: String) :
        DeviceActionRequest(
            toolName = "set_alarm",
            title = "Set Alarm",
            summary = "Set alarm for %02d:%02d (%s)".format(hour, minute, label.ifBlank { "DIABLO Alarm" }),
            requiresConfirmation = true
        )

    data class SetTimer(val seconds: Int, val label: String) :
        DeviceActionRequest(
            toolName = "set_timer",
            title = "Set Timer",
            summary = "Start timer for ${seconds}s (${label.ifBlank { "DIABLO Timer" }})",
            requiresConfirmation = true
        )

    data class Navigate(val destination: String) :
        DeviceActionRequest(
            toolName = "navigate",
            title = "Navigate",
            summary = "Open maps navigation to: $destination",
            requiresConfirmation = true
        )

    data class WebSearch(val query: String) :
        DeviceActionRequest(
            toolName = "web_search",
            title = "Web Search",
            summary = "Open browser web search for: $query",
            requiresConfirmation = true
        )

    data object ReadNotifications :
        DeviceActionRequest(
            toolName = "read_notifications",
            title = "Read Notifications",
            summary = "Read recent notifications captured by DIABLO Notification Reader (treated as untrusted data).",
            requiresConfirmation = false
        )

    data class SearchMemories(
        val query: String,
        val category: MemoryCategory?,
        val includeUnapproved: Boolean = false
    ) :
        DeviceActionRequest(
            toolName = "search_memories",
            title = when {
                category == MemoryCategory.PERSONAL && !includeUnapproved -> "Search Approved Personal Memory"
                category == MemoryCategory.BUSINESS || category == MemoryCategory.CLIENT ->
                    "Send ${category.displayName} Memory to AI?"
                category == null -> "Send Protected Memories to AI?"
                else -> "Search Unapproved Personal Memory?"
            },
            summary = buildString {
                append("Search local encrypted memories for \"${query.ifBlank { "all" }}\"")
                when {
                    category == MemoryCategory.PERSONAL && !includeUnapproved ->
                        append(" (approved Personal entries only).")
                    category == MemoryCategory.PERSONAL ->
                        append(" in Personal, including unapproved entries. Matching entries will be sent to the active AI model for this request only.")
                    category != null ->
                        append(" in ${category.displayName}. ${category.displayName} memories are protected and will be sent to the active AI model ONLY if you approve this request.")
                    else ->
                        append(" across ALL categories (Personal, Business, Client). Protected Business/Client and unapproved memories will be sent to the active AI model ONLY if you approve this request.")
                }
            },
            requiresConfirmation = (category != MemoryCategory.PERSONAL) || includeUnapproved
        )

    data class SaveMemory(
        val memoryTitle: String,
        val content: String,
        val category: MemoryCategory,
        val tag: MemoryTag = MemoryTag.NOTE
    ) : DeviceActionRequest(
        toolName = "save_memory",
        title = "Remember This?",
        summary = buildString {
            append("Save to ${category.displayName} • ${tag.displayName}\n")
            append("Title: $memoryTitle\n\n")
            append("$content\n\n")
            if (category == MemoryCategory.PERSONAL) {
                append("Local-only (never synced to your server). Approving lets DIABLO use this Personal memory to personalize replies; you can revoke or edit it anytime in Memory.")
            } else {
                append("Local-only (NEVER synced, and NEVER sent to the AI without your explicit approval).")
            }
        },
        requiresConfirmation = true
    )

    data class DeleteMemory(
        val memoryId: Long,
        val resolvedTitle: String = ""
    ) : DeviceActionRequest(
        toolName = "delete_memory",
        title = "Delete Memory",
        summary = "Permanently delete memory #$memoryId" +
            (if (resolvedTitle.isNotBlank()) " (\"$resolvedTitle\")" else "") +
            " from your encrypted vault. This cannot be undone.",
        requiresConfirmation = true,
        requiresBiometric = true
    )

    data class GenerateDocument(
        val docType: DocumentType,
        val docTitle: String,
        val targetContext: String
    ) : DeviceActionRequest(
        toolName = "generate_document",
        title = "Draft ${docType.shortLabel}",
        summary = "Generate ${docType.displayName}: $docTitle",
        requiresConfirmation = false
    )

    data class DeclareTaskPlan(
        val goal: String,
        val steps: List<TaskPlanStep>
    ) : DeviceActionRequest(
        toolName = "declare_task_plan",
        title = "Task Plan",
        summary = "Plan: $goal (${steps.size} step(s))",
        requiresConfirmation = false
    )
}

enum class TaskStepStatus(val label: String) {
    PENDING("Pending"),
    RUNNING("Running"),
    AWAITING_APPROVAL("Awaiting approval"),
    DONE("Done"),
    DENIED("Denied"),
    FAILED("Failed"),
    SKIPPED("Skipped")
}

data class TaskPlanStep(
    val index: Int,
    val label: String,
    val toolName: String = "",
    val requiresApproval: Boolean = false,
    val status: TaskStepStatus = TaskStepStatus.PENDING,
    val note: String = ""
)

data class TaskPlan(
    val goal: String,
    val steps: List<TaskPlanStep>,
    val isComplete: Boolean = false,
    val wasStopped: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class PendingApproval(
    val action: DeviceActionRequest,
    val expiresAtMs: Long,
    val totalInQueue: Int = 1
)

data class CapturedNotification(
    val key: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long
)

data class LanguageSupportStatus(
    val language: DiabloLanguage,
    val ttsAvailable: Boolean,
    val speechRecognizerLikelyAvailable: Boolean
)

data class ContactMatch(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val phoneLabel: String = ""
)

data class PendingContactChoice(
    val query: String,
    val matches: List<ContactMatch>
)

data class TtsVoiceOption(
    val name: String,
    val displayLabel: String,
    val localeTag: String,
    val isBritish: Boolean,
    val isNetworkRequired: Boolean
)

enum class LiveVoiceOption(
    val voiceId: String,
    val displayName: String,
    val style: String
) {
    CHARON("CHARON", "Charon", "Calm, deep, composed"),
    ORUS("ORUS", "Orus", "Firm, steady, crisp"),
    FENRIR("FENRIR", "Fenrir", "Rich, warm, resonant"),
    PUCK("PUCK", "Puck", "Clear, light, articulate")
}
