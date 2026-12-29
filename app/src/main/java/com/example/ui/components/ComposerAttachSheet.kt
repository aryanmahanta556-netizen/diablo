package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.DiabloLanguage
import com.example.domain.DocumentType

/**
 * Clean, refined '+' attachment & tools sheet inside the floating composer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposerAttachSheet(
    activeLanguage: DiabloLanguage,
    conversationMode: Boolean,
    actionLogCount: Int,
    onTakePhoto: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickDocumentType: () -> Unit,
    onSelectLanguage: (DiabloLanguage) -> Unit,
    onToggleConversationMode: () -> Unit,
    onStartLiveVoice: () -> Unit,
    onOpenActionLog: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surfaceContainer
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp)
        ) {
            Text(
                text = "Add to chat",
                style = MaterialTheme.typography.titleMedium,
                color = cs.onSurface
            )
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AttachTile(
                    label = "Camera",
                    icon = Icons.Filled.CameraAlt,
                    onClick = {
                        onDismiss()
                        onTakePhoto()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_sheet_camera")
                )
                AttachTile(
                    label = "Photos",
                    icon = Icons.Filled.PhotoLibrary,
                    onClick = {
                        onDismiss()
                        onPickPhoto()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_sheet_photos")
                )
                AttachTile(
                    label = "Document",
                    icon = Icons.Filled.Description,
                    onClick = {
                        onDismiss()
                        onPickDocumentType()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("attach_sheet_document")
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = cs.outlineVariant)
            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        onDismiss()
                        onStartLiveVoice()
                    }
                    .padding(vertical = 4.dp)
                    .testTag("attach_sheet_live_voice"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.RecordVoiceOver,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live voice", style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Text("Natural two-way voice you can interrupt", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable { onToggleConversationMode() }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.GraphicEq,
                    contentDescription = null,
                    tint = if (conversationMode) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Voice loop", style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Text("Listen again after each spoken reply", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
                Switch(
                    checked = conversationMode,
                    onCheckedChange = { onToggleConversationMode() }
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clickable {
                        onDismiss()
                        onOpenActionLog()
                    }
                    .padding(vertical = 4.dp)
                    .testTag("attach_sheet_action_log"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Action Log", style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                    Text("$actionLogCount encrypted audit event(s)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Language",
                style = MaterialTheme.typography.labelMedium,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DiabloLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = activeLanguage == lang,
                        onClick = { onSelectLanguage(lang) },
                        label = { Text(lang.displayName, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cs.primaryContainer,
                            selectedLabelColor = cs.onPrimaryContainer,
                            labelColor = cs.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeLanguage == lang,
                            selectedBorderColor = cs.primary.copy(alpha = 0.4f),
                            borderColor = cs.outlineVariant
                        )
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun AttachTile(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        color = cs.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .heightIn(min = 88.dp)
            .clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = cs.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface
            )
        }
    }
}

@Composable
fun QuickDocumentPickerDialog(
    onPick: (DocumentType) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val quickTypes = listOf(
        DocumentType.SOP,
        DocumentType.MOTIVATION_LETTER,
        DocumentType.COVER_LETTER,
        DocumentType.EUROPASS_CV,
        DocumentType.STUDY_PLAN,
        DocumentType.PROFESSIONAL_EMAIL
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainer,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text("Create a document", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quickTypes.forEach { docType ->
                    Surface(
                        color = cs.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onPick(docType) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Description,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = docType.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = cs.onSurfaceVariant)
            }
        }
    )
}
