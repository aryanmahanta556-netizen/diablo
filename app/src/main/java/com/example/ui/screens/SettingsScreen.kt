package com.example.ui.screens

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.AiProvider
import com.example.domain.DiabloLanguage
import com.example.domain.LiveVoiceOption
import com.example.platform.DiabloNotificationListener
import com.example.platform.DiabloWidgetProvider
import com.example.platform.WakeWordService
import com.example.platform.WakeWordState
import com.example.security.AuthAvailability
import com.example.security.BiometricAuthManager
import com.example.ui.theme.StatusAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onLockNow: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val hasToken by viewModel.hasSessionToken.collectAsStateWithLifecycle()
    val backendStatus by viewModel.backendStatus.collectAsStateWithLifecycle()
    val isTesting by viewModel.isTestingBackend.collectAsStateWithLifecycle()
    val langStatuses by viewModel.languageSupport.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val backendModels by viewModel.backendModels.collectAsStateWithLifecycle()
    val isFetchingModels by viewModel.isFetchingModels.collectAsStateWithLifecycle()

    var backendUrl by remember(prefs.backendBaseUrl) { mutableStateOf(prefs.backendBaseUrl) }
    var geminiModel by remember(prefs.backendModelOverride) { mutableStateOf(prefs.backendModelOverride) }
    var nvidiaModel by remember(prefs.nvidiaModelOverride) { mutableStateOf(prefs.nvidiaModelOverride) }
    var companionName by remember(prefs.windowsCompanionName) { mutableStateOf(prefs.windowsCompanionName) }
    var sessionToken by remember { mutableStateOf("") }

    val authAvailability = remember { BiometricAuthManager.checkAvailability(context) }
    var notifGranted by remember { mutableStateOf(DiabloNotificationListener.isPermissionGranted(context)) }
    val wakeStatus by WakeWordService.status.collectAsStateWithLifecycle()
    val onDeviceAvailable = remember(context) { WakeWordService.isOnDeviceAvailable(context) }
    var fullScreenAllowed by remember { mutableStateOf(WakeWordService.canUseFullScreenIntent(context)) }
    var batteryUnrestricted by remember { mutableStateOf(WakeWordService.isIgnoringBatteryOptimizations(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifGranted = DiabloNotificationListener.isPermissionGranted(context)
                fullScreenAllowed = WakeWordService.canUseFullScreenIntent(context)
                batteryUnrestricted = WakeWordService.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val wakePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            if (!WakeWordService.isOnDeviceAvailable(context)) {
                Toast.makeText(
                    context,
                    "On-device speech recognition is not installed on this phone. No cloud fallback is used.",
                    Toast.LENGTH_LONG
                ).show()
                viewModel.setWakeWordEnabled(false)
            } else {
                viewModel.setWakeWordEnabled(true)
                runCatching { WakeWordService.start(context) }
                    .onFailure { err ->
                        Toast.makeText(context, "Could not start wake word: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        viewModel.setWakeWordEnabled(false)
                    }
            }
        } else {
            Toast.makeText(context, "Microphone permission is required for 'Hey Diablo'.", Toast.LENGTH_SHORT).show()
            viewModel.setWakeWordEnabled(false)
        }
    }

    fun enableWakeWord() {
        if (!WakeWordService.isOnDeviceAvailable(context)) {
            Toast.makeText(
                context,
                "On-device speech recognition is unavailable (requires Android 12+ offline pack). No audio leaves your phone.",
                Toast.LENGTH_LONG
            ).show()
            viewModel.setWakeWordEnabled(false)
            return
        }
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (needed.isNotEmpty()) {
            wakePermLauncher.launch(needed.toTypedArray())
        } else {
            viewModel.setWakeWordEnabled(true)
            runCatching { WakeWordService.start(context) }
                .onFailure { err ->
                    Toast.makeText(context, "Could not start wake word: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                    viewModel.setWakeWordEnabled(false)
                }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Voice & Language (includes primary language selector removed from top bar)
        SettingsCard(title = "Voice and language", icon = Icons.Filled.RecordVoiceOver) {
            Text(
                text = "Language",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiabloLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = prefs.language == lang,
                        onClick = { viewModel.setLanguage(lang) },
                        label = { Text(lang.displayName, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cs.primaryContainer,
                            selectedLabelColor = cs.onPrimaryContainer,
                            labelColor = cs.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = prefs.language == lang,
                            selectedBorderColor = cs.primary.copy(alpha = 0.4f),
                            borderColor = cs.outlineVariant
                        ),
                        modifier = Modifier.testTag("settings_lang_${lang.name.lowercase()}")
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Conversation mode (listen after reply)", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
                Switch(checked = prefs.conversationMode, onCheckedChange = viewModel::setConversationMode)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Auto-speak typed replies", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
                Switch(checked = prefs.autoSpeakReplies, onCheckedChange = viewModel::setAutoSpeak)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Startup chime and greeting", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Text("Original tone + calm greeting once per launch", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                TextButton(
                    onClick = { viewModel.previewStartupChime() },
                    modifier = Modifier.testTag("preview_startup_chime_button")
                ) {
                    Text("Test", color = cs.primary)
                }
                Switch(
                    checked = prefs.startupChimeEnabled,
                    onCheckedChange = viewModel::setStartupChimeEnabled,
                    modifier = Modifier.testTag("toggle_startup_chime")
                )
            }

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Live voice (Gemini Live)",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LiveVoiceOption.entries.forEach { option ->
                    val selected = prefs.liveVoiceName.equals(option.voiceId, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.setLiveVoiceName(option.voiceId) },
                        label = { Text(option.displayName, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cs.primaryContainer,
                            selectedLabelColor = cs.onPrimaryContainer,
                            labelColor = cs.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = cs.primary.copy(alpha = 0.4f),
                            borderColor = cs.outlineVariant
                        ),
                        modifier = Modifier.testTag("live_voice_${option.voiceId.lowercase()}")
                    )
                }
            }
            val activeLive = LiveVoiceOption.entries.firstOrNull {
                it.voiceId.equals(prefs.liveVoiceName, ignoreCase = true)
            } ?: LiveVoiceOption.CHARON
            Text(
                text = "${activeLive.displayName}: ${activeLive.style}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Spoken reply voice (phone TTS)",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
            if (availableVoices.isEmpty()) {
                Text(
                    text = "No English TTS voices reported yet. Install a British English voice in Android Settings → Text-to-speech, then tap Re-check.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StatusAmber
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setTtsVoiceName("") }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(
                            selected = prefs.ttsVoiceName.isBlank(),
                            onClick = { viewModel.setTtsVoiceName("") }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-pick best British English voice", style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
                            Text("Prefers offline UK male-leaning voice", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        IconButton(
                            onClick = { viewModel.previewTtsVoice("") },
                            modifier = Modifier.testTag("preview_voice_auto")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Preview auto voice", tint = cs.primary)
                        }
                    }

                    availableVoices.take(8).forEach { voice ->
                        val selected = prefs.ttsVoiceName == voice.name
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setTtsVoiceName(voice.name) }
                                .padding(vertical = 2.dp)
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { viewModel.setTtsVoiceName(voice.name) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = voice.displayLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = voice.localeTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { viewModel.previewTtsVoice(voice.name) },
                                modifier = Modifier.testTag("preview_voice_${voice.name.take(18)}")
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Preview ${voice.displayLabel}", tint = cs.primary)
                            }
                        }
                    }
                }
            }

            Text("Speech rate (${"%.2f".format(prefs.ttsRate)}x)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Slider(value = prefs.ttsRate, onValueChange = viewModel::setTtsRate, valueRange = 0.6f..1.8f)
            Text("Voice pitch (${"%.2f".format(prefs.ttsPitch)}x)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Slider(value = prefs.ttsPitch, onValueChange = viewModel::setTtsPitch, valueRange = 0.6f..1.6f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.previewCurrentVoice() },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    modifier = Modifier.weight(1f).testTag("preview_current_voice_button")
                ) {
                    Text("Test voice")
                }
                OutlinedButton(
                    onClick = { viewModel.resetCalmBritishVoiceDefaults() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.weight(1f).testTag("reset_calm_voice_button")
                ) {
                    Text("Calm default", color = cs.onSurface)
                }
            }

            Surface(
                color = cs.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Android Text-to-Speech cannot use Gemini Live's neural voice model, so normal replies use your phone's closest installed British-English voice. Android also does not always label voice gender — tap the play icon to pick one you like.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            langStatuses.forEach { st ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${st.language.displayName} (${st.language.nativeName})",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        if (st.ttsAvailable) "Ready" else "Install voice pack",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (st.ttsAvailable) cs.tertiary else StatusAmber
                    )
                }
            }
            OutlinedButton(
                onClick = { viewModel.refreshVoiceDiagnostics() },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Re-check voice packs", color = cs.onSurface)
            }
        }

        // 2. Wake Word ("Hey Diablo") & Integrations
        SettingsCard(title = "Wake word and integrations", icon = Icons.Filled.Widgets) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "On-device \"Hey Diablo\" (screen off)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Text(
                        text = when {
                            wakeStatus.state == WakeWordState.LISTENING_ON_DEVICE -> wakeStatus.detail
                            wakeStatus.state == WakeWordState.UNAVAILABLE || !onDeviceAvailable ->
                                "On-device speech pack unavailable (no cloud fallback)"
                            wakeStatus.state == WakeWordState.ERROR -> wakeStatus.detail
                            else -> "Off · Foreground service with permanent notification"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = when (wakeStatus.state) {
                            WakeWordState.LISTENING_ON_DEVICE -> cs.tertiary
                            WakeWordState.UNAVAILABLE, WakeWordState.ERROR -> StatusAmber
                            WakeWordState.OFF -> cs.onSurfaceVariant
                        }
                    )
                }
                Switch(
                    checked = prefs.wakeWordEnabled && wakeStatus.state != WakeWordState.UNAVAILABLE,
                    onCheckedChange = { enable ->
                        if (enable) {
                            enableWakeWord()
                        } else {
                            viewModel.setWakeWordEnabled(false)
                            runCatching { WakeWordService.stop(context) }
                        }
                    },
                    modifier = Modifier.testTag("toggle_wake_word")
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Full-screen wake alert", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Text(
                        text = if (fullScreenAllowed) "Allowed · wakes screen to App Lock" else "Not enabled — tap to allow",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fullScreenAllowed) cs.tertiary else StatusAmber
                    )
                }
                OutlinedButton(
                    onClick = { WakeWordService.openFullScreenIntentSettings(context) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.testTag("wake_fullscreen_settings_button")
                ) {
                    Text(if (fullScreenAllowed) "Manage" else "Enable", color = cs.onSurface)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Keep listening past 1 hour", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                    Text(
                        text = if (batteryUnrestricted) "Battery unrestricted · wake lock renews every 40m" else "Restricted by Doze — set DIABLO to Unrestricted",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (batteryUnrestricted) cs.tertiary else StatusAmber
                    )
                }
                OutlinedButton(
                    onClick = { WakeWordService.openBatteryOptimizationSettings(context) },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.testTag("wake_battery_settings_button")
                ) {
                    Text(if (batteryUnrestricted) "Manage" else "Allow", color = cs.onSurface)
                }
            }

            OutlinedButton(
                onClick = { WakeWordService.openDefaultAssistantSettings(context) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("default_assistant_settings_button")
            ) {
                Text("Default digital assistant settings", color = cs.onSurface)
            }

            Surface(
                color = cs.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Uses strictly on-device recognition (API 31+) with a permanent notification, Turn Off button, and renewing wake lock. Zero audio leaves your phone before \"Hey Diablo\". Waking never bypasses App Lock, and active voice stops when the app or screen locks. Android restricts true DSP hotword APIs to system apps, so this is the closest real option for a sideloaded app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = if (notifGranted) cs.tertiary else cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (notifGranted) "Notification access: Enabled" else "Notification access: Off",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Open notification access settings", color = cs.onSurface)
            }

            Button(
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        val awm = context.getSystemService(AppWidgetManager::class.java)
                        val provider = ComponentName(context, DiabloWidgetProvider::class.java)
                        if (awm?.isRequestPinAppWidgetSupported == true) {
                            awm.requestPinAppWidget(provider, null, null)
                        } else {
                            Toast.makeText(context, "Long-press your home screen → Widgets → DIABLO", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Toast.makeText(context, "Long-press your home screen → Widgets → DIABLO", Toast.LENGTH_LONG).show()
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                modifier = Modifier.fillMaxWidth().testTag("pin_widget_button")
            ) {
                Text("Add home-screen listen widget")
            }
        }

        // 3. Security & Biometrics
        SettingsCard(title = "Security and biometrics", icon = Icons.Filled.Fingerprint) {
            when (authAvailability) {
                is AuthAvailability.Available -> {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Lock DIABLO with fingerprint or screen lock", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
                        Switch(
                            checked = prefs.appLockEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    viewModel.setAppLockEnabled(true)
                                } else {
                                    val activity = context as? FragmentActivity
                                    if (activity == null) {
                                        Toast.makeText(context, "Unable to verify identity.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        BiometricAuthManager.authenticate(
                                            activity = activity,
                                            title = "Disable App Lock",
                                            subtitle = "Verify your identity to turn off DIABLO lock",
                                            onSuccess = { viewModel.setAppLockEnabled(false) },
                                            onError = { err ->
                                                Toast.makeText(context, "App Lock stays on: $err", Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.testTag("toggle_app_lock")
                        )
                    }
                    Text("Auto-lock after ${prefs.sessionTimeoutMinutes} min in background", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Slider(
                        value = prefs.sessionTimeoutMinutes.toFloat(),
                        onValueChange = { viewModel.setSessionTimeout(it.toInt()) },
                        valueRange = 1f..30f
                    )
                    Button(
                        onClick = onLockNow,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                        modifier = Modifier.fillMaxWidth().testTag("lock_now_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lock app now")
                    }
                }
                is AuthAvailability.Unavailable -> {
                    Text(authAvailability.reason, style = MaterialTheme.typography.bodySmall, color = StatusAmber)
                }
            }
        }

        // 4. AI Providers & Telemetry
        SettingsCard(title = "AI providers", icon = Icons.Filled.Security) {
            AiProvider.entries.forEach { provider ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setProvider(provider) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = prefs.activeProvider == provider,
                        onClick = { viewModel.setProvider(provider) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(provider.displayName, style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                        Text(provider.subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Automatic fallback to Gemini on error", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface, modifier = Modifier.weight(1f))
                Switch(checked = prefs.autoFallback, onCheckedChange = viewModel::setAutoFallback)
            }
            Spacer(Modifier.height(4.dp))
            Surface(
                color = cs.surfaceContainerLow,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TelemetryStat("Requests", prefs.totalRequests.toString())
                    TelemetryStat("Failures", prefs.totalFailures.toString())
                    TelemetryStat("Last latency", if (prefs.lastLatencyMs > 0) "${prefs.lastLatencyMs}ms" else "—")
                }
            }
        }

        // 5. Central Backend & Windows Companion
        SettingsCard(title = "Central backend and desktop node", icon = Icons.Filled.Computer) {
            Text(
                "Zero provider API keys are packaged in this APK. Keep GEMINI_API_KEY, NVIDIA_API_KEY, and NVIDIA_BASE_URL=https://integrate.api.nvidia.com/v1 strictly on your central server.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { viewModel.fetchBackendModels() },
                enabled = !isFetchingModels,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth().testTag("fetch_backend_models_button")
            ) {
                if (isFetchingModels) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Fetch verified backend models", color = cs.onSurface)
            }
            if (backendModels.isNotEmpty()) {
                backendModels.take(8).forEach { modelId ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectNvidiaModel(modelId) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = prefs.nvidiaModelOverride == modelId,
                            onClick = { viewModel.selectNvidiaModel(modelId) }
                        )
                        Text(modelId, style = MaterialTheme.typography.bodySmall, color = cs.onSurface, maxLines = 1)
                    }
                }
            }
            Text("Device ID: ${prefs.deviceId.ifBlank { "Generating..." }}", style = MaterialTheme.typography.labelSmall, color = cs.primary)
            OutlinedTextField(
                value = backendUrl,
                onValueChange = { backendUrl = it },
                label = { Text("Central backend HTTPS URL") },
                placeholder = { Text("https://diablo.yourdomain.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = sessionToken,
                onValueChange = { sessionToken = it },
                label = { Text(if (hasToken) "Session token (encrypted — enter to replace)" else "Bearer session token") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = geminiModel,
                onValueChange = { geminiModel = it },
                label = { Text("Backend Gemini model override (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = nvidiaModel,
                onValueChange = { nvidiaModel = it },
                label = { Text("NVIDIA NIM model ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = companionName,
                onValueChange = { companionName = it },
                label = { Text("Windows companion label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        viewModel.saveBackendConfig(backendUrl, geminiModel, nvidiaModel, companionName, sessionToken)
                        sessionToken = ""
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).testTag("save_backend_config")
                ) { Text("Save") }
                OutlinedButton(
                    onClick = { viewModel.testBackendConnection() },
                    enabled = !isTesting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.weight(1f).testTag("test_backend_button")
                ) {
                    if (isTesting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Test", color = cs.onSurface)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { viewModel.registerDevice() },
                    enabled = !isTesting,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.weight(1f)
                ) { Text("Register device", color = cs.onSurface) }
                if (hasToken) {
                    OutlinedButton(
                        onClick = { viewModel.revokeToken() },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.5f)),
                        modifier = Modifier.weight(1f)
                    ) { Text("Revoke token", color = cs.error) }
                }
            }
            if (!backendStatus.isNullOrBlank()) {
                Text(backendStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = cs.primary)
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            }
            content()
        }
    }
}

@Composable
private fun TelemetryStat(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = cs.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
    }
}
