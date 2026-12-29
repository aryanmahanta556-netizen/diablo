package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AppTab
import com.example.domain.ConversationSummary
import java.util.Calendar

private data class ConversationDateGroup(
    val label: String,
    val items: List<ConversationSummary>
)

private fun groupConversationsByDate(conversations: List<ConversationSummary>): List<ConversationDateGroup> {
    if (conversations.isEmpty()) return emptyList()
    val cal = Calendar.getInstance()
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    val startOfToday = cal.timeInMillis
    val startOfYesterday = startOfToday - 24L * 60L * 60L * 1000L
    val startOfWeek = startOfToday - 7L * 24L * 60L * 60L * 1000L

    val today = mutableListOf<ConversationSummary>()
    val yesterday = mutableListOf<ConversationSummary>()
    val week = mutableListOf<ConversationSummary>()
    val older = mutableListOf<ConversationSummary>()

    conversations.sortedByDescending { it.updatedAt }.forEach { conv ->
        when {
            conv.updatedAt >= startOfToday -> today.add(conv)
            conv.updatedAt >= startOfYesterday -> yesterday.add(conv)
            conv.updatedAt >= startOfWeek -> week.add(conv)
            else -> older.add(conv)
        }
    }

    return buildList {
        if (today.isNotEmpty()) add(ConversationDateGroup("Today", today))
        if (yesterday.isNotEmpty()) add(ConversationDateGroup("Yesterday", yesterday))
        if (week.isNotEmpty()) add(ConversationDateGroup("Previous 7 days", week))
        if (older.isNotEmpty()) add(ConversationDateGroup("Older", older))
    }
}

/**
 * Polished side navigation drawer with chat history grouped by date,
 * followed by Documents, Images, Memory, Action Log, and Settings.
 */
@Composable
fun DiabloSideDrawerContent(
    activeTab: AppTab,
    conversations: List<ConversationSummary>,
    activeConversationId: Long?,
    actionLogCount: Int,
    onNewChat: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onRenameConversation: (Long, String) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onSelectTab: (AppTab) -> Unit,
    onOpenActionLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    var renameTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    var deleteTarget by remember { mutableStateOf<ConversationSummary?>(null) }
    val grouped = remember(conversations) { groupConversationsByDate(conversations) }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(300.dp)
            .padding(horizontal = 14.dp, vertical = 16.dp)
    ) {
        // Minimal Brand Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = cs.primaryContainer,
                shape = CircleShape,
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "D",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.primary
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "DIABLO",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface
            )
        }

        Spacer(Modifier.height(16.dp))

        // Refined New Chat action
        Surface(
            color = cs.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onNewChat() }
                .testTag("drawer_new_chat_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "New chat",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface
                )
            }
        }

        Spacer(Modifier.height(18.dp))

        // Date-grouped Chat History
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (grouped.isEmpty()) {
                item {
                    Text(
                        text = "No conversations yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)
                    )
                }
            } else {
                grouped.forEach { group ->
                    item(key = "hdr_${group.label}") {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant.copy(alpha = 0.78f),
                            modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(group.items, key = { it.id }) { conv ->
                        val isSelected = activeTab == AppTab.ASSISTANT && conv.id == activeConversationId
                        Surface(
                            color = if (isSelected) cs.surfaceContainerHigh else cs.surface.copy(alpha = 0f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onSelectConversation(conv.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = conv.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal
                                    ),
                                    color = if (isSelected) cs.onSurface else cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { renameTarget = conv }) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Rename chat",
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(onClick = { deleteTarget = conv }) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete chat",
                                        tint = cs.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            color = cs.outlineVariant,
            modifier = Modifier.padding(vertical = 10.dp)
        )

        val navColors = NavigationDrawerItemDefaults.colors(
            selectedContainerColor = cs.primaryContainer,
            selectedIconColor = cs.primary,
            selectedTextColor = cs.onSurface,
            unselectedIconColor = cs.onSurfaceVariant,
            unselectedTextColor = cs.onSurface
        )

        NavigationDrawerItem(
            label = { Text("Documents", style = MaterialTheme.typography.bodyMedium) },
            selected = activeTab == AppTab.DOCUMENTS,
            onClick = { onSelectTab(AppTab.DOCUMENTS) },
            icon = {
                Icon(
                    if (activeTab == AppTab.DOCUMENTS) Icons.Filled.Description else Icons.Outlined.Description,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = navColors,
            modifier = Modifier.testTag("drawer_nav_documents")
        )
        NavigationDrawerItem(
            label = { Text("Images", style = MaterialTheme.typography.bodyMedium) },
            selected = activeTab == AppTab.IMAGES,
            onClick = { onSelectTab(AppTab.IMAGES) },
            icon = {
                Icon(
                    if (activeTab == AppTab.IMAGES) Icons.Filled.Image else Icons.Outlined.Image,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = navColors,
            modifier = Modifier.testTag("drawer_nav_images")
        )
        NavigationDrawerItem(
            label = { Text("Memory", style = MaterialTheme.typography.bodyMedium) },
            selected = activeTab == AppTab.MEMORY,
            onClick = { onSelectTab(AppTab.MEMORY) },
            icon = {
                Icon(
                    if (activeTab == AppTab.MEMORY) Icons.Filled.Memory else Icons.Outlined.Memory,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = navColors,
            modifier = Modifier.testTag("drawer_nav_memory")
        )
        NavigationDrawerItem(
            label = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Action Log",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    if (actionLogCount > 0) {
                        Text(
                            text = actionLogCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            },
            selected = false,
            onClick = onOpenActionLog,
            icon = {
                Icon(
                    Icons.Filled.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = navColors,
            modifier = Modifier.testTag("drawer_nav_action_log")
        )
        NavigationDrawerItem(
            label = { Text("Settings", style = MaterialTheme.typography.bodyMedium) },
            selected = activeTab == AppTab.SETTINGS,
            onClick = { onSelectTab(AppTab.SETTINGS) },
            icon = {
                Icon(
                    if (activeTab == AppTab.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            shape = RoundedCornerShape(12.dp),
            colors = navColors,
            modifier = Modifier.testTag("drawer_nav_settings")
        )
    }

    renameTarget?.let { conv ->
        var newName by remember(conv.id) { mutableStateOf(conv.title) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = cs.surfaceContainer,
            title = { Text("Rename chat", style = MaterialTheme.typography.titleLarge, color = cs.onSurface) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    label = { Text("Title") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameConversation(conv.id, newName)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = cs.onSurfaceVariant)
                }
            }
        )
    }

    deleteTarget?.let { conv ->
        DiabloConfirmDialog(
            title = "Delete chat?",
            message = "Permanently delete \"${conv.title}\" and all its encrypted messages?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                onDeleteConversation(conv.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}
