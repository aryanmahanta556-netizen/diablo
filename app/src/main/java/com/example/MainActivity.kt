package com.example

import android.Manifest
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.di.AppContainer
import com.example.domain.AppTab
import com.example.platform.DiabloWidgetProvider
import com.example.platform.WakeWordService
import com.example.platform.WakeWordState
import com.example.security.AuthAvailability
import com.example.security.BiometricAuthManager
import com.example.security.configureAppCheck
import com.example.ui.components.DiabloSideDrawerContent
import com.example.ui.components.LockScreen
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AssistantViewModel
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.DocumentsViewModel
import com.example.ui.screens.ImagesScreen
import com.example.ui.screens.ImagesViewModel
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.MemoryViewModel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsViewModel
import com.example.ui.theme.DiabloTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

private enum class AuthGateState {
    CHECKING,
    LOCKED,
    UNLOCKED
}

/**
 * Process-scoped holder so AppContainer and ViewModels survive Activity recreation
 * (e.g. screen rotation) without interrupting active streaming replies.
 */
private object DiabloContainerHolder {
    // Unique per OS process lifetime — changes whenever Android kills & restarts the process.
    val processSessionId: String = UUID.randomUUID().toString()

    @Volatile
    var sessionUnlocked: Boolean = false

    @Volatile
    private var instance: AppContainer? = null

    fun get(context: Context): AppContainer {
        return instance ?: synchronized(this) {
            instance ?: AppContainer(context.applicationContext).also { instance = it }
        }
    }
}

class MainActivity : FragmentActivity() {

    private val appContainer: AppContainer by lazy { DiabloContainerHolder.get(applicationContext) }

    private val viewModelFactory by lazy {
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(AssistantViewModel::class.java) ->
                        AssistantViewModel(
                            appContainer.repository,
                            appContainer.preferencesRepository,
                            appContainer.voiceManager
                        ) as T
                    modelClass.isAssignableFrom(DocumentsViewModel::class.java) ->
                        DocumentsViewModel(appContainer.repository) as T
                    modelClass.isAssignableFrom(ImagesViewModel::class.java) ->
                        ImagesViewModel(appContainer.repository) as T
                    modelClass.isAssignableFrom(MemoryViewModel::class.java) ->
                        MemoryViewModel(appContainer.repository) as T
                    modelClass.isAssignableFrom(SettingsViewModel::class.java) ->
                        SettingsViewModel(
                            appContainer.repository,
                            appContainer.preferencesRepository,
                            appContainer.voiceManager
                        ) as T
                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }
    }

    private val assistantVm: AssistantViewModel by viewModels { viewModelFactory }
    private val documentsVm: DocumentsViewModel by viewModels { viewModelFactory }
    private val imagesVm: ImagesViewModel by viewModels { viewModelFactory }
    private val memoryVm: MemoryViewModel by viewModels { viewModelFactory }
    private val settingsVm: SettingsViewModel by viewModels { viewModelFactory }

    private val autoStartListening = mutableStateOf(false)
    // Start in CHECKING state so chats NEVER flash on screen before biometric lock is evaluated.
    private val authGate = mutableStateOf(AuthGateState.CHECKING)
    private val lockError = mutableStateOf<String?>(null)
    private var lastBackgroundAt: Long = 0L
    private var unlockPromptActive: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE any UI, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        // STEP 2: Enable full-bleed edge-to-edge display
        enableEdgeToEdge()

        if (savedInstanceState == null && isListenTriggerIntent(intent)) {
            autoStartListening.value = true
            handleWakeScreenTurnOn(intent)
        }

        // Re-check app lock on fresh launch OR after Android killed and recreated the process.
        val savedProcessId = savedInstanceState?.getString(KEY_PROCESS_ID)
        val sameProcess = savedProcessId != null && savedProcessId == DiabloContainerHolder.processSessionId
        val wasLocked = savedInstanceState?.getBoolean(KEY_IS_LOCKED, true) ?: true

        if (savedInstanceState == null || !sameProcess) {
            // Fresh launch or process death -> fail closed while checking DataStore.
            DiabloContainerHolder.sessionUnlocked = false
            authGate.value = AuthGateState.CHECKING
            evaluateInitialLockGate()
        } else if (!wasLocked && DiabloContainerHolder.sessionUnlocked) {
            // Pure configuration change (e.g. rotation) within the SAME unlocked process.
            authGate.value = AuthGateState.UNLOCKED
        } else {
            authGate.value = AuthGateState.LOCKED
            evaluateInitialLockGate()
        }

        setContent {
            DiabloTheme {
                val gate by authGate
                val error by lockError
                val listenTrigger by autoStartListening

                when (gate) {
                    AuthGateState.CHECKING -> AuthCheckingSplash()
                    AuthGateState.LOCKED -> LockScreen(
                        errorMessage = error,
                        onUnlockClick = { promptUnlock() }
                    )
                    AuthGateState.UNLOCKED -> DiabloShell(
                        assistantVm = assistantVm,
                        documentsVm = documentsVm,
                        imagesVm = imagesVm,
                        memoryVm = memoryVm,
                        settingsVm = settingsVm,
                        autoStartListening = listenTrigger,
                        onAutoStartHandled = { autoStartListening.value = false },
                        onLockNow = {
                            assistantVm.stopVoiceForLock()
                            DiabloContainerHolder.sessionUnlocked = false
                            authGate.value = AuthGateState.LOCKED
                            promptUnlock()
                        }
                    )
                }
            }
        }
    }

    private fun evaluateInitialLockGate() {
        lifecycleScope.launch {
            val prefs = appContainer.preferencesRepository.preferences.first()
            if (prefs.appLockEnabled &&
                BiometricAuthManager.checkAvailability(this@MainActivity) is AuthAvailability.Available
            ) {
                DiabloContainerHolder.sessionUnlocked = false
                authGate.value = AuthGateState.LOCKED
                promptUnlock()
            } else {
                DiabloContainerHolder.sessionUnlocked = true
                authGate.value = AuthGateState.UNLOCKED
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PROCESS_ID, DiabloContainerHolder.processSessionId)
        outState.putBoolean(
            KEY_IS_LOCKED,
            authGate.value != AuthGateState.UNLOCKED || !DiabloContainerHolder.sessionUnlocked
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isListenTriggerIntent(intent)) {
            autoStartListening.value = true
            handleWakeScreenTurnOn(intent)
        }
    }

    private fun isListenTriggerIntent(intent: Intent?): Boolean {
        if (intent == null) return false
        return intent.getBooleanExtra(DiabloWidgetProvider.EXTRA_START_LISTENING, false) ||
            intent.getBooleanExtra(WakeWordService.EXTRA_WAKE_WORD_TRIGGERED, false)
    }

    private fun handleWakeScreenTurnOn(intent: Intent?) {
        if (intent?.getBooleanExtra(WakeWordService.EXTRA_WAKE_WORD_TRIGGERED, false) != true) return
        WakeWordService.clearWakeAlert(this)
        // Wake the screen so the user sees the prompt, while strictly keeping keyguard/App Lock enforced.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            lastBackgroundAt = System.currentTimeMillis()
            assistantVm.cancelPendingStartupGreeting()
            val keyguardLocked = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            if (keyguardLocked) {
                assistantVm.stopVoiceForLock()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        WakeWordService.clearWakeAlert(this)
        val elapsedMs = if (lastBackgroundAt > 0L) System.currentTimeMillis() - lastBackgroundAt else 0L
        lastBackgroundAt = 0L
        lifecycleScope.launch {
            val prefs = appContainer.preferencesRepository.preferences.first()
            if (elapsedMs > 0L) {
                val timeoutMs = prefs.sessionTimeoutMinutes * 60_000L
                if (prefs.appLockEnabled &&
                    elapsedMs >= timeoutMs &&
                    BiometricAuthManager.checkAvailability(this@MainActivity) is AuthAvailability.Available
                ) {
                    assistantVm.stopVoiceForLock()
                    DiabloContainerHolder.sessionUnlocked = false
                    authGate.value = AuthGateState.LOCKED
                    promptUnlock()
                }
            }
            // Start on-device wake word service ONLY while DIABLO is visible (Android 14+ rule).
            if (prefs.wakeWordEnabled &&
                WakeWordService.status.value.state == WakeWordState.OFF &&
                ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED &&
                WakeWordService.isOnDeviceAvailable(this@MainActivity)
            ) {
                runCatching { WakeWordService.start(this@MainActivity) }
            }
        }
    }

    private fun promptUnlock() {
        if (isFinishing || isDestroyed || unlockPromptActive) return
        unlockPromptActive = true
        lockError.value = null
        BiometricAuthManager.authenticate(
            activity = this,
            onSuccess = {
                unlockPromptActive = false
                DiabloContainerHolder.sessionUnlocked = true
                authGate.value = AuthGateState.UNLOCKED
                lockError.value = null
            },
            onError = { err ->
                unlockPromptActive = false
                lockError.value = err
            }
        )
    }

    companion object {
        private const val KEY_IS_LOCKED = "diablo_key_is_locked"
        private const val KEY_PROCESS_ID = "diablo_key_process_id"
    }
}

@Composable
private fun AuthCheckingSplash() {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "DIABLO",
                style = MaterialTheme.typography.headlineMedium,
                color = cs.onBackground
            )
            Spacer(modifier = Modifier.height(16.dp))
            CircularProgressIndicator(color = cs.primary, strokeWidth = 2.dp)
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Verifying security lock...",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DiabloShell(
    assistantVm: AssistantViewModel,
    documentsVm: DocumentsViewModel,
    imagesVm: ImagesViewModel,
    memoryVm: MemoryViewModel,
    settingsVm: SettingsViewModel,
    autoStartListening: Boolean,
    onAutoStartHandled: () -> Unit,
    onLockNow: () -> Unit
) {
    var activeTab by rememberSaveable { mutableStateOf(AppTab.ASSISTANT) }
    var actionLogTrigger by remember { mutableIntStateOf(0) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val context = LocalContext.current
    val conversations by assistantVm.conversations.collectAsStateWithLifecycle()
    val activeConvId by assistantVm.activeConversationId.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        assistantVm.playStartupGreetingIfNeeded(context, skipForAutoListen = autoStartListening)
    }
    val actionLogs by assistantVm.actionLogs.collectAsStateWithLifecycle()

    LaunchedEffect(autoStartListening) {
        if (autoStartListening) {
            activeTab = AppTab.ASSISTANT
        }
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
    BackHandler(enabled = !drawerState.isOpen && activeTab != AppTab.ASSISTANT) {
        activeTab = AppTab.ASSISTANT
    }

    val drawerContent: @Composable () -> Unit = {
        DiabloSideDrawerContent(
            activeTab = activeTab,
            conversations = conversations,
            activeConversationId = activeConvId,
            actionLogCount = actionLogs.size,
            onNewChat = {
                activeTab = AppTab.ASSISTANT
                assistantVm.startNewConversation()
                scope.launch { drawerState.close() }
            },
            onSelectConversation = { id ->
                activeTab = AppTab.ASSISTANT
                assistantVm.selectConversation(id)
                scope.launch { drawerState.close() }
            },
            onRenameConversation = { id, newTitle ->
                assistantVm.renameConversation(id, newTitle)
            },
            onDeleteConversation = { id ->
                assistantVm.deleteConversation(id)
            },
            onSelectTab = { tab ->
                activeTab = tab
                scope.launch { drawerState.close() }
            },
            onOpenActionLog = {
                activeTab = AppTab.ASSISTANT
                actionLogTrigger++
                scope.launch { drawerState.close() }
            },
            modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val cs = MaterialTheme.colorScheme
        val usePermanentDrawer = maxWidth >= 840.dp

        val mainContent: @Composable () -> Unit = {
            Scaffold(
                containerColor = cs.background,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (activeTab != AppTab.ASSISTANT) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { activeTab = AppTab.ASSISTANT },
                                modifier = Modifier.testTag("secondary_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back to chat",
                                    tint = cs.onBackground
                                )
                            }
                            Text(
                                text = activeTab.label,
                                style = MaterialTheme.typography.titleLarge,
                                color = cs.onBackground,
                                modifier = Modifier.weight(1f)
                            )
                            if (!usePermanentDrawer) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("secondary_menu_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Menu,
                                        contentDescription = "Open menu",
                                        tint = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = cs.outlineVariant)
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (activeTab) {
                            AppTab.ASSISTANT -> AssistantScreen(
                                viewModel = assistantVm,
                                autoStartListening = autoStartListening,
                                onAutoStartHandled = onAutoStartHandled,
                                onOpenMenu = { scope.launch { drawerState.open() } },
                                showMenuButton = !usePermanentDrawer,
                                openActionLogTrigger = actionLogTrigger
                            )
                            AppTab.DOCUMENTS -> DocumentsScreen(documentsVm)
                            AppTab.IMAGES -> ImagesScreen(imagesVm)
                            AppTab.MEMORY -> MemoryScreen(memoryVm)
                            AppTab.SETTINGS -> SettingsScreen(settingsVm, onLockNow)
                        }
                    }
                }
            }
        }

        if (usePermanentDrawer) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        drawerContainerColor = cs.surface,
                        modifier = Modifier.width(300.dp)
                    ) {
                        drawerContent()
                    }
                },
                content = mainContent
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = cs.surface,
                        modifier = Modifier.width(300.dp)
                    ) {
                        drawerContent()
                    }
                },
                content = mainContent
            )
        }
    }
}
