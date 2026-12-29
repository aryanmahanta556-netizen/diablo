package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.ActionLogStatus
import com.example.domain.ChatDocCard
import com.example.domain.ChatImageCard
import com.example.domain.ChatMessage
import com.example.domain.CoreState
import com.example.domain.DiabloQuotes
import com.example.domain.PROVIDER_DOC_CARD
import com.example.domain.PROVIDER_IMG_CARD
import com.example.platform.GeminiLivePhase
import com.example.ui.components.ComposerAttachSheet
import com.example.ui.components.DiabloConfirmDialog
import com.example.ui.components.DiabloCore
import com.example.ui.components.DiabloMarkdownText
import com.example.ui.components.DiabloWaveform
import com.example.ui.components.DocumentChatCard
import com.example.ui.components.DocumentEditDialog
import com.example.ui.components.DocumentPreviewDialog
import com.example.ui.components.ImageChatCard
import com.example.ui.components.QuickDocumentPickerDialog
import com.example.ui.components.TaskPlanCard
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantScreen(
    viewModel: AssistantViewModel,
    autoStartListening: Boolean,
    onAutoStartHandled: () -> Unit,
    onOpenMenu: () -> Unit,
    showMenuButton: Boolean,
    openActionLogTrigger: Int
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()

    val coreState by viewModel.coreState.collectAsStateWithLifecycle()
    val rmsLevel by viewModel.rmsLevel.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()
    val agentStatus by viewModel.agentStatus.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val actionLogs by viewModel.actionLogs.collectAsStateWithLifecycle()
    val activeConvId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    val canRetry by viewModel.canRetry.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
    val partialVoice by viewModel.partialVoiceText.collectAsStateWithLifecycle()
    val actionBanner by viewModel.actionBanner.collectAsStateWithLifecycle()
    val lastDocExport by viewModel.lastDocExport.collectAsStateWithLifecycle()
    val attachedImage by viewModel.attachedImage.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingApproval.collectAsStateWithLifecycle()
    val pendingContactChoice by viewModel.pendingContactChoice.collectAsStateWithLifecycle()
    val activeTaskPlan by viewModel.activeTaskPlan.collectAsStateWithLifecycle()
    val contactPermissionRequest by viewModel.contactPermissionRequest.collectAsStateWithLifecycle()
    val geminiLiveState by viewModel.geminiLiveState.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    var quoteEpoch by rememberSaveable { mutableIntStateOf(0) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showDocPicker by remember { mutableStateOf(false) }
    var showActionLogSheet by remember { mutableStateOf(false) }
    var confirmClearLogs by remember { mutableStateOf(false) }
    var previewDocTarget by remember { mutableStateOf<Pair<Long, ChatDocCard>?>(null) }
    var editDocTarget by remember { mutableStateOf<Pair<Long, ChatDocCard>?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(openActionLogTrigger) {
        if (openActionLogTrigger > 0) {
            showActionLogSheet = true
        }
    }

    val isBusyOrVoiceActive = isThinking ||
        coreState == CoreState.LISTENING ||
        coreState == CoreState.SPEAKING

    val listState = rememberLazyListState()
    val isAtBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 2
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(context, uri)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.attachImage(context, uri)
        }
    }

    fun launchCamera() {
        runCatching {
            val dir = File(context.cacheDir, "shared").apply { if (!exists()) mkdirs() }
            val photoFile = File(dir, "diablo_cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile
            )
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure { err ->
            Toast.makeText(
                context,
                "Could not open camera: ${err.localizedMessage ?: "unavailable"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceInput(context)
        } else {
            Toast.makeText(context, "Microphone permission is required for voice input.", Toast.LENGTH_SHORT).show()
        }
    }

    val liveMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startGeminiLive(context)
        } else {
            Toast.makeText(context, "Microphone permission is required for live voice.", Toast.LENGTH_SHORT).show()
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onContactsPermissionResult(granted)
        if (!granted) {
            Toast.makeText(context, "Contacts permission is needed to find who to call.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(contactPermissionRequest) {
        if (contactPermissionRequest > 0) {
            val alreadyGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
                PackageManager.PERMISSION_GRANTED
            if (alreadyGranted) {
                viewModel.onContactsPermissionResult(true)
            } else {
                contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
            }
        }
    }

    fun triggerMic() {
        if (coreState == CoreState.LISTENING) {
            viewModel.stopVoiceInput()
            return
        }
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceInput(context)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun triggerGeminiLive() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startGeminiLive(context)
        } else {
            liveMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(autoStartListening) {
        if (autoStartListening) {
            onAutoStartHandled()
            triggerMic()
        }
    }

    LaunchedEffect(messages.size, streamingText.length) {
        val totalItems = messages.size + if (streamingText.isNotEmpty()) 1 else 0
        if (totalItems > 0 && isAtBottom) {
            listState.scrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .imePadding()
    ) {
        // Minimal Top Bar: Menu | DIABLO | Voice | New chat
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showMenuButton) {
                IconButton(
                    onClick = onOpenMenu,
                    modifier = Modifier.testTag("open_menu_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Menu,
                        contentDescription = "Open menu",
                        tint = cs.onBackground
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(12.dp))
            }

            Text(
                text = "DIABLO",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontWeight = FontWeight.SemiBold
                ),
                color = cs.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            )

            IconButton(
                onClick = { triggerGeminiLive() },
                modifier = Modifier.testTag("start_gemini_live_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = "Start live voice",
                    tint = if (geminiLiveState.phase == GeminiLivePhase.ACTIVE) cs.primary else cs.onSurfaceVariant
                )
            }

            IconButton(
                onClick = {
                    quoteEpoch += 1
                    viewModel.startNewConversation()
                },
                modifier = Modifier.testTag("new_conversation_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.EditNote,
                    contentDescription = "New chat",
                    tint = cs.onBackground
                )
            }
        }

        // Action banner
        AnimatedVisibility(
            visible = !actionBanner.isNullOrBlank(),
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)) + slideInVertically { -it / 4 },
            exit = fadeOut(tween(if (reducedMotion) 0 else 160))
        ) {
            Surface(
                color = cs.primaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = actionBanner.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onPrimaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (lastDocExport != null) {
                        TextButton(
                            onClick = { viewModel.shareLastDocExport(context) },
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("share_export_button")
                        ) {
                            Text("Share", color = cs.primary)
                        }
                    }
                    IconButton(onClick = { viewModel.clearBanner() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss",
                            tint = cs.onPrimaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Error banner (red reserved strictly for errors & STOP)
        val shownError = errorMsg ?: voiceError
        AnimatedVisibility(
            visible = !shownError.isNullOrBlank(),
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)) + slideInVertically { -it / 4 },
            exit = fadeOut(tween(if (reducedMotion) 0 else 160))
        ) {
            Surface(
                color = cs.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = shownError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (canRetry && !isThinking && errorMsg != null) {
                        TextButton(
                            onClick = { viewModel.retryLastMessage(context) },
                            modifier = Modifier
                                .padding(horizontal = 4.dp)
                                .testTag("retry_message_button")
                        ) {
                            Text("Retry", color = cs.onErrorContainer)
                        }
                    }
                    IconButton(onClick = { viewModel.clearError() }) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss error",
                            tint = cs.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Main Canvas: Quiet Empty Greeting OR Open Full-Width Conversation
        if (messages.isEmpty() && streamingText.isEmpty()) {
            val greeting = remember(activeConvId, quoteEpoch) {
                DiabloQuotes.timeBasedGreeting()
            }
            val quote = remember(activeConvId, quoteEpoch) {
                DiabloQuotes.forSeed(((activeConvId ?: 0L).toInt()) + quoteEpoch)
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                DiabloCore(
                    state = coreState,
                    rmsLevel = rmsLevel,
                    size = 64.dp,
                    showStatusLabel = false,
                    onClick = { triggerMic() }
                )
                Spacer(modifier = Modifier.height(22.dp))
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = cs.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = quote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 320.dp)
                )
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                items(messages, key = { it.id }) { msg ->
                    MessageEntryMotion(key = msg.id, reducedMotion = reducedMotion) {
                        when (msg.providerTag) {
                            PROVIDER_DOC_CARD -> {
                                val docCard = remember(msg.content) { ChatDocCard.fromJson(msg.content) }
                                if (docCard != null) {
                                    DocumentChatCard(
                                        card = docCard,
                                        onOpen = { previewDocTarget = msg.id to docCard },
                                        onEdit = { editDocTarget = msg.id to docCard },
                                        onExportPdf = { viewModel.exportDocCardPdf(context, docCard.title, docCard.content) },
                                        onExportWord = { viewModel.exportDocCardDocx(context, docCard.title, docCard.content) }
                                    )
                                } else {
                                    ChatMessageRow(
                                        message = msg,
                                        onCopy = {},
                                        onSpeak = {},
                                        onRegenerate = { viewModel.regenerateFrom(msg, context) }
                                    )
                                }
                            }
                            PROVIDER_IMG_CARD -> {
                                val imgCard = remember(msg.content) { ChatImageCard.fromJson(msg.content) }
                                if (imgCard != null) {
                                    ImageChatCard(
                                        card = imgCard,
                                        onSave = { viewModel.saveImageCard(context, imgCard) },
                                        onUndo = { viewModel.undoImageCard(msg.id, imgCard) }
                                    )
                                } else {
                                    ChatMessageRow(
                                        message = msg,
                                        onCopy = {},
                                        onSpeak = {},
                                        onRegenerate = { viewModel.regenerateFrom(msg, context) }
                                    )
                                }
                            }
                            else -> {
                                ChatMessageRow(
                                    message = msg,
                                    onCopy = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("DIABLO", msg.content))
                                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    },
                                    onSpeak = { viewModel.speakMessage(msg.content) },
                                    onRegenerate = { viewModel.regenerateFrom(msg, context) }
                                )
                            }
                        }
                    }
                }

                if (streamingText.isNotEmpty()) {
                    item(key = "streaming_reply") {
                        ChatMessageRow(
                            message = ChatMessage(
                                id = -1L,
                                conversationId = activeConvId ?: -1L,
                                role = "model",
                                content = "$streamingText ▌",
                                providerTag = "streaming"
                            ),
                            onCopy = {},
                            onSpeak = {},
                            onRegenerate = {},
                            isStreaming = true
                        )
                    }
                }
            }
        }

        // Real multi-step task plan card (Part 1: Take charge of a task)
        AnimatedVisibility(
            visible = activeTaskPlan != null,
            enter = if (reducedMotion) fadeIn(tween(0)) else fadeIn(tween(200)) + slideInVertically { it / 5 },
            exit = fadeOut(tween(if (reducedMotion) 0 else 160))
        ) {
            activeTaskPlan?.let { plan ->
                TaskPlanCard(
                    plan = plan,
                    onDismiss = { viewModel.dismissTaskPlan() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }

        // Subtle live status strip only while listening, thinking, speaking, or running a tool
        AnimatedVisibility(
            visible = coreState != CoreState.IDLE || !agentStatus.isNullOrBlank() || partialVoice.isNotBlank(),
            enter = fadeIn(tween(if (reducedMotion) 0 else 180)),
            exit = fadeOut(tween(if (reducedMotion) 0 else 160))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (coreState == CoreState.LISTENING) cs.error else cs.primary)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = when {
                        partialVoice.isNotBlank() -> partialVoice
                        !agentStatus.isNullOrBlank() -> agentStatus.orEmpty()
                        coreState == CoreState.LISTENING -> "Listening..."
                        coreState == CoreState.SPEAKING -> "Speaking..."
                        else -> "Thinking..."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (coreState == CoreState.LISTENING || coreState == CoreState.SPEAKING) {
                    Spacer(Modifier.width(10.dp))
                    DiabloWaveform(
                        state = coreState,
                        rmsLevel = rmsLevel,
                        barCount = 12,
                        modifier = Modifier.width(68.dp)
                    )
                }
            }
        }

        // Floating Rounded Composer: + | text | ONE right button (Mic / Send / Stop)
        Surface(
            color = cs.surfaceContainer,
            border = BorderStroke(
                width = 1.dp,
                color = if (attachedImage != null) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant
            ),
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AnimatedVisibility(visible = attachedImage != null) {
                    attachedImage?.let { bmp ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 2.dp)
                                .testTag("attached_photo_preview"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(60.dp)) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Attached photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Surface(
                                    color = cs.background.copy(alpha = 0.88f),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(2.dp)
                                        .minimumInteractiveComponentSize()
                                        .size(22.dp)
                                        .testTag("remove_attached_photo_button")
                                        .clickable { viewModel.clearAttachedImage() }
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove attached photo",
                                            tint = cs.onBackground,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "Ask a question about this photo, or describe how to edit it.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(
                        onClick = { showAttachSheet = true },
                        enabled = !isThinking,
                        modifier = Modifier.testTag("attach_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add photo or tool",
                            tint = if (attachedImage != null) cs.primary else cs.onSurfaceVariant
                        )
                    }

                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = when {
                                    coreState == CoreState.LISTENING -> "Listening..."
                                    attachedImage != null -> "Ask or describe an edit..."
                                    else -> "Message DIABLO"
                                },
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        },
                        singleLine = false,
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = cs.onSurface,
                            unfocusedTextColor = cs.onSurface,
                            cursorColor = cs.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_input_field")
                    )

                    val showStop = isBusyOrVoiceActive
                    val showSend = !showStop && inputText.isNotBlank()

                    Surface(
                        color = when {
                            showStop -> cs.error
                            showSend -> cs.primary
                            else -> cs.surfaceContainerHigh
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .padding(bottom = 2.dp)
                            .size(48.dp)
                            .testTag(
                                when {
                                    showStop -> "composer_stop_button"
                                    showSend -> "send_message_button"
                                    else -> "mic_button"
                                }
                            )
                            .clickable {
                                when {
                                    showStop -> viewModel.stopEverything()
                                    showSend -> {
                                        val text = inputText
                                        if (viewModel.sendMessage(text, context)) {
                                            inputText = ""
                                        }
                                    }
                                    else -> triggerMic()
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = when {
                                    showStop -> Icons.Filled.Stop
                                    showSend -> Icons.AutoMirrored.Filled.Send
                                    else -> Icons.Filled.Mic
                                },
                                contentDescription = when {
                                    showStop -> "Stop"
                                    showSend -> "Send"
                                    else -> "Voice input"
                                },
                                tint = when {
                                    showStop -> cs.onError
                                    showSend -> cs.onPrimary
                                    else -> cs.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ComposerAttachSheet(
            activeLanguage = prefs.language,
            conversationMode = prefs.conversationMode,
            actionLogCount = actionLogs.size,
            onTakePhoto = { launchCamera() },
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onPickDocumentType = { showDocPicker = true },
            onSelectLanguage = { viewModel.setLanguage(it) },
            onToggleConversationMode = { viewModel.toggleConversationMode() },
            onStartLiveVoice = { triggerGeminiLive() },
            onOpenActionLog = { showActionLogSheet = true },
            onDismiss = { showAttachSheet = false }
        )
    }

    if (showDocPicker) {
        QuickDocumentPickerDialog(
            onPick = { docType ->
                showDocPicker = false
                viewModel.sendMessage("Generate a ${docType.displayName} for me using my saved profile.", context)
            },
            onDismiss = { showDocPicker = false }
        )
    }

    // Encrypted Action Log Sheet
    if (showActionLogSheet) {
        val logSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }
        ModalBottomSheet(
            onDismissRequest = { showActionLogSheet = false },
            sheetState = logSheetState,
            containerColor = cs.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Action Log",
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface
                        )
                        Text(
                            text = "${actionLogs.size} recorded event(s) · Encrypted",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (actionLogs.isNotEmpty()) {
                        TextButton(onClick = { confirmClearLogs = true }) {
                            Text("Clear", color = cs.error)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (actionLogs.isEmpty()) {
                    Surface(
                        color = cs.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No actions recorded yet. Every memory lookup, document draft, photo edit, approval, denial, biometric block, and stop command is logged here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(actionLogs, key = { it.id }) { entry ->
                            val badgeColor = when (entry.status) {
                                ActionLogStatus.EXECUTED, ActionLogStatus.APPROVED -> StatusEmerald
                                ActionLogStatus.DENIED, ActionLogStatus.STOPPED -> StatusAmber
                                ActionLogStatus.BLOCKED, ActionLogStatus.FAILED -> cs.error
                            }
                            Surface(
                                color = cs.surfaceContainerHigh,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = entry.actionName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = cs.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            color = badgeColor.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = entry.status.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = badgeColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = entry.summary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = buildString {
                                            append(timeFmt.format(Date(entry.timestamp)))
                                            if (entry.requiresApproval) append(" · Approval gate")
                                            if (entry.requiresBiometric) append(" · Unlock required")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    if (confirmClearLogs) {
        DiabloConfirmDialog(
            title = "Clear Action Log?",
            message = "Permanently erase all ${actionLogs.size} encrypted audit entries from this device?",
            confirmLabel = "Clear log",
            isDestructive = true,
            onConfirm = {
                viewModel.clearActionLogs()
                confirmClearLogs = false
            },
            onDismiss = { confirmClearLogs = false }
        )
    }

    previewDocTarget?.let { (msgId, docCard) ->
        DocumentPreviewDialog(
            card = docCard,
            onEdit = {
                previewDocTarget = null
                editDocTarget = msgId to docCard
            },
            onExportPdf = { viewModel.exportDocCardPdf(context, docCard.title, docCard.content) },
            onExportWord = { viewModel.exportDocCardDocx(context, docCard.title, docCard.content) },
            onDismiss = { previewDocTarget = null }
        )
    }

    editDocTarget?.let { (msgId, docCard) ->
        DocumentEditDialog(
            card = docCard,
            onSave = { newTitle, newContent ->
                viewModel.updateDocCard(msgId, docCard, newTitle, newContent)
                editDocTarget = null
            },
            onDismiss = { editDocTarget = null }
        )
    }

    // Contact Disambiguation Dialog
    pendingContactChoice?.let { choice ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissContactChoice() },
            containerColor = cs.surfaceContainer,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = "Which \"${choice.query}\" would you like to call?",
                    style = MaterialTheme.typography.titleMedium,
                    color = cs.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    choice.matches.forEach { match ->
                        Surface(
                            color = cs.surfaceContainerHigh,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .clickable { viewModel.selectContactChoice(match) }
                                .testTag("contact_choice_${match.id}_${match.phoneNumber.filter { it.isDigit() }}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Phone,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = match.displayName,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = listOfNotNull(
                                            match.phoneLabel.takeIf { it.isNotBlank() },
                                            match.phoneNumber
                                        ).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        text = "After picking a contact, DIABLO will still ask your approval and unlock before opening the dialler.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { viewModel.dismissContactChoice() }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            }
        )
    }

    // Gemini Live two-way voice overlay sheet
    if (geminiLiveState.phase != GeminiLivePhase.IDLE) {
        val liveSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                if (geminiLiveState.phase == GeminiLivePhase.ERROR) {
                    viewModel.clearGeminiLiveError()
                } else {
                    viewModel.stopGeminiLive()
                }
            },
            sheetState = liveSheetState,
            containerColor = cs.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Live voice",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = geminiLiveState.statusText.ifBlank { "Two-way voice session" },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (geminiLiveState.phase == GeminiLivePhase.ERROR) cs.error else cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))
                DiabloCore(
                    state = when (geminiLiveState.phase) {
                        GeminiLivePhase.CONNECTING -> CoreState.THINKING
                        GeminiLivePhase.ACTIVE -> CoreState.SPEAKING
                        else -> CoreState.IDLE
                    },
                    rmsLevel = if (geminiLiveState.phase == GeminiLivePhase.ACTIVE) 0.55f else 0.1f,
                    size = 104.dp,
                    showStatusLabel = false,
                    onClick = {
                        if (geminiLiveState.phase == GeminiLivePhase.ERROR) {
                            triggerGeminiLive()
                        } else {
                            viewModel.stopGeminiLive()
                        }
                    }
                )
                Spacer(Modifier.height(20.dp))

                if (geminiLiveState.liveUserTranscript.isNotBlank()) {
                    Surface(
                        color = cs.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "You: ${geminiLiveState.liveUserTranscript}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onPrimaryContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (geminiLiveState.liveModelTranscript.isNotBlank()) {
                    Surface(
                        color = cs.surfaceContainerHigh,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "DIABLO: ${geminiLiveState.liveModelTranscript}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                geminiLiveState.errorMessage?.let { err ->
                    Surface(
                        color = cs.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onErrorContainer,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (geminiLiveState.phase == GeminiLivePhase.ERROR) {
                        OutlinedButton(
                            onClick = { viewModel.clearGeminiLiveError() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Close", color = cs.onSurface)
                        }
                        Button(
                            onClick = { triggerGeminiLive() },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Retry")
                        }
                    } else {
                        Button(
                            onClick = { viewModel.stopGeminiLive() },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("end_gemini_live_button")
                        ) {
                            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("End live voice")
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "You can interrupt anytime. Tool calls keep the same approval and unlock rules.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    // Security confirmation dialog placed last so it stacks cleanly over active sheets
    pendingApproval?.let { pending ->
        val action = pending.action
        var remainingSeconds by remember(pending.expiresAtMs) {
            mutableIntStateOf(((pending.expiresAtMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0))
        }
        LaunchedEffect(pending.expiresAtMs) {
            while (remainingSeconds > 0) {
                delay(1000L)
                remainingSeconds = ((pending.expiresAtMs - System.currentTimeMillis()) / 1000L)
                    .toInt()
                    .coerceAtLeast(0)
            }
        }
        val securityNote = buildString {
            if (action.requiresBiometric) {
                append("Biometric or screen lock required after you approve (voice alone cannot bypass). ")
            }
            append("Say \"yes\" or tap Approve. Silence means no (${remainingSeconds}s left).")
        }
        DiabloConfirmDialog(
            title = action.title,
            message = action.summary,
            confirmLabel = if (action.requiresBiometric) "Unlock & proceed" else "Approve",
            cancelLabel = "Deny",
            isDestructive = action.requiresBiometric,
            securityNote = securityNote,
            onConfirm = { viewModel.confirmPendingAction(context) },
            onDismiss = { viewModel.dismissPendingAction() }
        )
    }
}

@Composable
private fun MessageEntryMotion(
    key: Long,
    reducedMotion: Boolean,
    content: @Composable () -> Unit
) {
    val alpha = remember(key) { Animatable(if (reducedMotion) 1f else 0f) }
    val offsetY = remember(key) { Animatable(if (reducedMotion) 0f else 12f) }

    LaunchedEffect(key, reducedMotion) {
        if (reducedMotion) {
            alpha.snapTo(1f)
            offsetY.snapTo(0f)
        } else {
            launch {
                alpha.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                )
            }
            launch {
                offsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                )
            }
        }
    }

    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha.value
            this.translationY = offsetY.value
        }
    ) {
        content()
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessage,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: () -> Unit,
    isStreaming: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    val isUser = message.role == "user"
    if (isUser) {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            Surface(
                color = cs.primaryContainer,
                shape = RoundedCornerShape(
                    topStart = 22.dp,
                    topEnd = 22.dp,
                    bottomStart = 22.dp,
                    bottomEnd = 6.dp
                ),
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxWidth()) {
            DiabloMarkdownText(
                markdown = message.content,
                textColor = cs.onBackground
            )
            if (!isStreaming) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = cs.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Speak reply",
                            tint = cs.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    IconButton(onClick = onRegenerate) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "Regenerate reply",
                            tint = cs.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}
