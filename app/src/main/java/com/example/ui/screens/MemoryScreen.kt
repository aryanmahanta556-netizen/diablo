package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.MemoryCategory
import com.example.domain.MemoryItem
import com.example.domain.MemoryTag
import com.example.ui.components.DiabloConfirmDialog
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.DiabloNavy
import com.example.ui.theme.DiabloNavyBorder
import com.example.ui.theme.DiabloVoid
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.IceMuted
import com.example.ui.theme.IceWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald

@Composable
fun MemoryScreen(viewModel: MemoryViewModel) {
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedCategory.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val chatResults by viewModel.chatSearchResults.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()

    var showEditor by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MemoryItem?>(null) }
    var deleteTarget by remember { mutableStateOf<MemoryItem?>(null) }

    val filteredMemories = remember(memories, selectedCategory, searchQuery) {
        memories.filter { item ->
            val catOk = selectedCategory == null || item.category == selectedCategory
            val qOk = searchQuery.isBlank() ||
                item.title.contains(searchQuery, ignoreCase = true) ||
                item.content.contains(searchQuery, ignoreCase = true)
            catOk && qOk
        }
    }

    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_memory_vault)
    } else null

    Box(modifier = Modifier.fillMaxSize().background(DiabloVoid)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .aspectRatio(16f / 7.5f)
                ) {
                    AsyncImage(
                        model = R.drawable.img_memory_vault,
                        contentDescription = "Encrypted memory vault banner",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(DiabloVoid.copy(alpha = 0.92f), Color.Transparent)
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(16.dp)
                            .fillMaxWidth(0.72f)
                    ) {
                        Text("MEMORY VAULT", style = MaterialTheme.typography.headlineMedium, color = IceWhite)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = StatusEmerald, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Android Keystore AES-256-GCM",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "AI-approved lets DIABLO use a Personal memory automatically. Sync is separate. Business & Client never sync and are never sent to the AI without your approval.",
                            style = MaterialTheme.typography.bodySmall,
                            color = IceMuted
                        )
                    }
                }
            }

            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::updateSearch,
                        placeholder = { Text("Search encrypted memories & chat history...", color = IceMuted) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = ElectricBlue) },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricBlue,
                            unfocusedBorderColor = DiabloNavyBorder,
                            focusedContainerColor = DiabloNavy,
                            unfocusedContainerColor = DiabloNavy,
                            focusedTextColor = IceWhite,
                            unfocusedTextColor = IceWhite
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("memory_search_input")
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.syncAuthorized() },
                            enabled = !isSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue, contentColor = DiabloVoid),
                            modifier = Modifier.testTag("sync_memories_button")
                        ) {
                            if (isSyncing) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = DiabloVoid)
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Authorized (${memories.count { it.syncAllowed && it.category == MemoryCategory.PERSONAL }})")
                        }
                        Surface(
                            color = DiabloNavy,
                            border = BorderStroke(1.dp, DiabloNavyBorder),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "AI-approved (${memories.count { it.approvedForAi && it.category == MemoryCategory.PERSONAL }})",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusEmerald,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    if (!syncStatus.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Surface(
                            color = ElectricBlueContainer,
                            border = BorderStroke(1.dp, ElectricBlue.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(syncStatus.orEmpty(), style = MaterialTheme.typography.bodySmall, color = IceWhite, modifier = Modifier.padding(10.dp))
                        }
                    }
                }
            }

            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { viewModel.selectCategory(null) },
                            label = { Text("All (${memories.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElectricBlueContainer,
                                selectedLabelColor = ElectricBlue,
                                labelColor = IceMuted
                            )
                        )
                    }
                    items(MemoryCategory.entries) { cat ->
                        val count = memories.count { it.category == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { viewModel.selectCategory(cat) },
                            label = { Text("${cat.displayName} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = when (cat) {
                                    MemoryCategory.PERSONAL -> ElectricBlueContainer
                                    MemoryCategory.BUSINESS -> DiabloNavyBorder
                                    MemoryCategory.CLIENT -> CrimsonContainer
                                },
                                selectedLabelColor = IceWhite,
                                labelColor = IceMuted
                            )
                        )
                    }
                }
            }

            if (filteredMemories.isEmpty()) {
                item {
                    Surface(
                        color = DiabloNavy,
                        border = BorderStroke(1.dp, DiabloNavyBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = ElectricBlue.copy(alpha = 0.7f), modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(8.dp))
                            Text("No encrypted memories here yet", color = IceWhite, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tap + to store personal, business, or client context securely on this device.",
                                color = IceMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            } else {
                items(filteredMemories, key = { it.id }) { mem ->
                    Surface(
                        color = DiabloNavy,
                        border = BorderStroke(
                            1.dp,
                            when (mem.category) {
                                MemoryCategory.PERSONAL -> ElectricBlue.copy(alpha = 0.4f)
                                MemoryCategory.BUSINESS -> StatusAmber.copy(alpha = 0.45f)
                                MemoryCategory.CLIENT -> CrimsonRed.copy(alpha = 0.55f)
                            }
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        val isPersonal = mem.category == MemoryCategory.PERSONAL
                        val effectiveSync = mem.syncAllowed && isPersonal
                        val effectiveApproved = mem.approvedForAi && isPersonal
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = when (mem.category) {
                                        MemoryCategory.PERSONAL -> ElectricBlueContainer
                                        MemoryCategory.BUSINESS -> DiabloNavyBorder
                                        MemoryCategory.CLIENT -> CrimsonContainer
                                    },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = mem.category.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IceWhite,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    color = DiabloNavyBorder.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = mem.tag.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = IceMuted,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = mem.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IceWhite,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(mem.content, style = MaterialTheme.typography.bodyMedium, color = IceMuted)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = when {
                                        !isPersonal -> "Protected • Ask before AI access"
                                        effectiveApproved -> "Approved for AI"
                                        else -> "Not shared with AI"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        !isPersonal -> StatusAmber
                                        effectiveApproved -> StatusEmerald
                                        else -> IceMuted
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.toggleApprovedForAi(mem) },
                                    modifier = Modifier.testTag("toggle_ai_memory_${mem.id}")
                                ) {
                                    Icon(
                                        imageVector = if (effectiveApproved) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                        contentDescription = when {
                                            !isPersonal -> "Hidden from AI (${mem.category.displayName} requires approval per request)"
                                            effectiveApproved -> "Approved for DIABLO AI — tap to revoke"
                                            else -> "Hidden from DIABLO AI — tap to approve"
                                        },
                                        tint = if (effectiveApproved) ElectricBlue else IceMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.toggleSync(mem) }
                                ) {
                                    Icon(
                                        imageVector = if (effectiveSync) Icons.Filled.CloudSync else Icons.Filled.CloudOff,
                                        contentDescription = when {
                                            !isPersonal -> "Local only (${mem.category.displayName} never syncs)"
                                            effectiveSync -> "Sync enabled"
                                            else -> "Local only"
                                        },
                                        tint = if (effectiveSync) StatusEmerald else IceMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(onClick = {
                                    editingItem = mem
                                    showEditor = true
                                }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Edit memory", tint = ElectricBlue, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { deleteTarget = mem }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete memory", tint = CrimsonRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (searchQuery.isNotBlank() && chatResults.isNotEmpty()) {
                item {
                    Text(
                        "CHAT HISTORY MATCHES (${chatResults.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricBlue,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                items(chatResults, key = { "chat_${it.id}" }) { msg ->
                    Surface(
                        color = DiabloNavy.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, DiabloNavyBorder),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.role.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.role == "user") ElectricBlue else CrimsonRed
                            )
                            Text(
                                text = msg.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = IceWhite,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                editingItem = null
                showEditor = true
            },
            containerColor = CrimsonRed,
            contentColor = IceWhite,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_memory_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add encrypted memory")
        }
    }

    if (showEditor) {
        val existing = editingItem
        var title by remember(existing) { mutableStateOf(existing?.title ?: "") }
        var content by remember(existing) { mutableStateOf(existing?.content ?: "") }
        var category by remember(existing) { mutableStateOf(existing?.category ?: MemoryCategory.PERSONAL) }
        var tag by remember(existing) { mutableStateOf(existing?.tag ?: MemoryTag.NOTE) }
        var syncAllowed by remember(existing) { mutableStateOf(existing?.syncAllowed ?: false) }
        var approvedForAi by remember(existing) { mutableStateOf(existing?.approvedForAi ?: false) }

        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = DiabloNavy,
            title = { Text(if (existing == null) "New Encrypted Memory" else "Edit Memory", color = IceWhite) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(content, { content = it }, label = { Text("Content") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MemoryCategory.entries) { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = {
                                    category = cat
                                    if (cat != MemoryCategory.PERSONAL) {
                                        syncAllowed = false
                                        approvedForAi = false
                                    }
                                },
                                label = { Text(cat.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MemoryTag.entries) { t ->
                            FilterChip(
                                selected = tag == t,
                                onClick = { tag = t },
                                label = { Text(t.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (category == MemoryCategory.PERSONAL) {
                                "Approve for DIABLO AI personalization"
                            } else {
                                "Protected (${category.displayName} requires approval per request)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = IceMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = approvedForAi && category == MemoryCategory.PERSONAL,
                            enabled = category == MemoryCategory.PERSONAL,
                            onCheckedChange = { approvedForAi = it },
                            modifier = Modifier.testTag("memory_approve_ai_switch")
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (category == MemoryCategory.PERSONAL) {
                                "Allow central backend sync"
                            } else {
                                "Local-only (${category.displayName} never syncs)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = IceMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = syncAllowed && category == MemoryCategory.PERSONAL,
                            enabled = category == MemoryCategory.PERSONAL,
                            onCheckedChange = { syncAllowed = it }
                        )
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val isPersonal = category == MemoryCategory.PERSONAL
                    val safeSync = syncAllowed && isPersonal
                    val safeApproved = approvedForAi && isPersonal
                    if (existing == null) {
                        viewModel.addMemory(title, content, category, safeSync, safeApproved, tag)
                    } else {
                        viewModel.updateMemory(
                            existing.copy(
                                title = title,
                                content = content,
                                category = category,
                                tag = tag,
                                syncAllowed = safeSync,
                                approvedForAi = safeApproved
                            )
                        )
                    }
                    showEditor = false
                }) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showEditor = false }) { Text("Cancel") }
            }
        )
    }

    deleteTarget?.let { mem ->
        DiabloConfirmDialog(
            title = "Delete Memory?",
            message = "Permanently remove \"${mem.title}\" from your encrypted vault?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteMemory(mem.id)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null }
        )
    }
}
