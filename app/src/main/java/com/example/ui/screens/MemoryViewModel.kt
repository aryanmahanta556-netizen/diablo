package com.example.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DiabloRepository
import com.example.domain.ChatMessage
import com.example.domain.MemoryCategory
import com.example.domain.MemoryItem
import com.example.domain.MemoryTag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MemoryViewModel(
    private val repository: DiabloRepository
) : ViewModel() {

    val memories: StateFlow<List<MemoryItem>> = repository.observeMemories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedCategory = MutableStateFlow<MemoryCategory?>(null) // null = All
    val selectedCategory: StateFlow<MemoryCategory?> = _selectedCategory.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _chatSearchResults = MutableStateFlow<List<ChatMessage>>(emptyList())
    val chatSearchResults: StateFlow<List<ChatMessage>> = _chatSearchResults.asStateFlow()

    private val _syncStatus = MutableStateFlow<String?>(null)
    val syncStatus: StateFlow<String?> = _syncStatus.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    fun selectCategory(category: MemoryCategory?) {
        _selectedCategory.value = category
    }

    fun updateSearch(query: String) {
        _searchQuery.value = query
        if (query.isBlank()) {
            _chatSearchResults.value = emptyList()
            return
        }
        viewModelScope.launch {
            _chatSearchResults.value = repository.searchAllMessages(query)
        }
    }

    fun addMemory(
        title: String,
        content: String,
        category: MemoryCategory,
        syncAllowed: Boolean,
        approvedForAi: Boolean = false,
        tag: MemoryTag = MemoryTag.NOTE
    ) {
        if (title.isBlank() && content.isBlank()) return
        val isPersonal = category == MemoryCategory.PERSONAL
        val effectiveSync = syncAllowed && isPersonal
        val effectiveApproved = approvedForAi && isPersonal
        viewModelScope.launch {
            repository.addMemory(
                title = title.ifBlank { "Note" },
                content = content,
                category = category,
                syncAllowed = effectiveSync,
                approvedForAi = effectiveApproved,
                tag = tag
            )
            _syncStatus.value = "Memory encrypted (AES-256-GCM) and saved locally."
        }
    }

    fun updateMemory(item: MemoryItem) {
        val isPersonal = item.category == MemoryCategory.PERSONAL
        val effectiveSync = item.syncAllowed && isPersonal
        val effectiveApproved = item.approvedForAi && isPersonal
        viewModelScope.launch {
            repository.updateMemory(item.copy(syncAllowed = effectiveSync, approvedForAi = effectiveApproved))
            _syncStatus.value = "Memory updated and re-encrypted."
        }
    }

    fun toggleApprovedForAi(item: MemoryItem) {
        if (item.category != MemoryCategory.PERSONAL) {
            _syncStatus.value = "${item.category.displayName} memories are never sent to the AI automatically. They require your approval per request."
            return
        }
        val next = !item.approvedForAi
        viewModelScope.launch {
            repository.updateMemory(item.copy(approvedForAi = next))
            _syncStatus.value = if (next) {
                "Approved \"${item.title}\" for DIABLO AI personalization."
            } else {
                "Revoked AI access for \"${item.title}\". It stays safely encrypted locally."
            }
        }
    }

    fun toggleSync(item: MemoryItem) {
        if (item.category != MemoryCategory.PERSONAL) {
            _syncStatus.value = "${item.category.displayName} memories stay strictly local and can never sync."
            return
        }
        viewModelScope.launch {
            repository.updateMemory(item.copy(syncAllowed = !item.syncAllowed))
        }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch {
            repository.deleteMemory(id)
            _syncStatus.value = "Memory deleted permanently from local vault."
        }
    }

    fun syncAuthorized() {
        if (_isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            val res = repository.syncAuthorizedMemories()
            _syncStatus.value = res.message
            _isSyncing.value = false
        }
    }

    fun clearStatus() {
        _syncStatus.value = null
    }
}
