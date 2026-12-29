package com.example.ui.screens

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DiabloRepository
import com.example.domain.DocumentDraft
import com.example.domain.DocumentExporter
import com.example.domain.DocumentType
import com.example.domain.ExportedFileResult
import com.example.domain.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DocumentsViewModel(
    private val repository: DiabloRepository
) : ViewModel() {

    val drafts: StateFlow<List<DocumentDraft>> = repository.observeDrafts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val profile: StateFlow<UserProfile> = repository.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserProfile())

    private val _selectedType = MutableStateFlow(DocumentType.SOP)
    val selectedType: StateFlow<DocumentType> = _selectedType.asStateFlow()

    private val _draftId = MutableStateFlow(0L)
    private val _title = MutableStateFlow(DocumentType.SOP.displayName)
    val title: StateFlow<String> = _title.asStateFlow()

    private val _content = MutableStateFlow("")
    val content: StateFlow<String> = _content.asStateFlow()

    private val _targetContext = MutableStateFlow("")
    val targetContext: StateFlow<String> = _targetContext.asStateFlow()

    private val _hasUnsavedChanges = MutableStateFlow(false)
    val hasUnsavedChanges: StateFlow<Boolean> = _hasUnsavedChanges.asStateFlow()

    private var savedTitle: String = DocumentType.SOP.displayName
    private var savedContent: String = ""

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _lastExport = MutableStateFlow<ExportedFileResult?>(null)
    val lastExport: StateFlow<ExportedFileResult?> = _lastExport.asStateFlow()

    private fun refreshDirty() {
        _hasUnsavedChanges.value = _content.value.trim().isNotEmpty() &&
            (_content.value != savedContent || _title.value != savedTitle)
    }

    fun selectType(type: DocumentType) {
        _selectedType.value = type
        if (_draftId.value == 0L) {
            _title.value = type.displayName
            refreshDirty()
        }
    }

    fun updateTitle(v: String) {
        _title.value = v
        refreshDirty()
    }
    fun updateContent(v: String) {
        _content.value = v
        refreshDirty()
    }
    fun updateTargetContext(v: String) { _targetContext.value = v }

    fun saveProfile(newProfile: UserProfile) {
        viewModelScope.launch {
            repository.saveProfile(newProfile)
            _statusMessage.value = "Personal details encrypted and saved locally."
        }
    }

    fun generateDocument() {
        if (_isGenerating.value) return
        viewModelScope.launch {
            _isGenerating.value = true
            _errorMessage.value = null
            _statusMessage.value = null
            _content.value = ""
            _draftId.value = 0L
            val type = _selectedType.value
            _title.value = type.displayName

            try {
                val prefs = repository.preferences.first()
                val curProfile = repository.getProfile()
                val generated = repository.generateDocument(
                    type = type,
                    profile = curProfile,
                    targetPrompt = _targetContext.value,
                    language = prefs.language
                ) { partial ->
                    _content.value = partial
                }
                if (generated.isBlank()) {
                    _errorMessage.value = "Model returned empty content. Please try again."
                } else {
                    refreshDirty()
                    _statusMessage.value = "Draft ready. Review [PLACEHOLDERS] before exporting."
                }
            } catch (e: TimeoutCancellationException) {
                _errorMessage.value = "Generation timed out. Try a shorter prompt or retry."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document generation failed", e)
                _errorMessage.value = e.localizedMessage ?: "Failed to generate document."
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun saveCurrentDraft() {
        val text = _content.value.trim()
        if (text.isEmpty()) {
            _errorMessage.value = "Nothing to save yet."
            return
        }
        viewModelScope.launch {
            val effectiveTitle = _title.value.ifBlank { _selectedType.value.displayName }
            val id = repository.saveDraft(
                DocumentDraft(
                    id = _draftId.value,
                    type = _selectedType.value,
                    title = effectiveTitle,
                    content = text
                )
            )
            _draftId.value = id
            savedTitle = effectiveTitle
            savedContent = text
            _title.value = effectiveTitle
            _content.value = text
            _hasUnsavedChanges.value = false
            _statusMessage.value = "Draft saved to encrypted local storage."
        }
    }

    fun loadDraft(draft: DocumentDraft) {
        _draftId.value = draft.id
        _selectedType.value = draft.type
        _title.value = draft.title
        _content.value = draft.content
        savedTitle = draft.title
        savedContent = draft.content
        _hasUnsavedChanges.value = false
        _statusMessage.value = "Loaded draft: ${draft.title}"
    }

    fun deleteDraft(id: Long) {
        viewModelScope.launch {
            repository.deleteDraft(id)
            if (_draftId.value == id) {
                _draftId.value = 0L
                _content.value = ""
                savedTitle = _selectedType.value.displayName
                savedContent = ""
                _hasUnsavedChanges.value = false
            }
            _statusMessage.value = "Draft deleted."
        }
    }

    fun exportPdf(context: Context) {
        val text = _content.value.trim()
        if (text.isEmpty()) {
            _errorMessage.value = "Generate or write content before exporting PDF."
            return
        }
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    DocumentExporter.exportPdf(context, _title.value.ifBlank { "DIABLO_Document" }, text)
                }
                _lastExport.value = res
                _statusMessage.value = "PDF exported to ${res.savedLocation}"
            } catch (e: Exception) {
                _errorMessage.value = "PDF export failed: ${e.localizedMessage}"
            }
        }
    }

    fun exportDocx(context: Context) {
        val text = _content.value.trim()
        if (text.isEmpty()) {
            _errorMessage.value = "Generate or write content before exporting DOCX."
            return
        }
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    DocumentExporter.exportDocx(context, _title.value.ifBlank { "DIABLO_Document" }, text)
                }
                _lastExport.value = res
                _statusMessage.value = "DOCX exported to ${res.savedLocation}"
            } catch (e: Exception) {
                _errorMessage.value = "DOCX export failed: ${e.localizedMessage}"
            }
        }
    }

    fun shareLastExport(context: Context) {
        val last = _lastExport.value ?: return
        try {
            DocumentExporter.shareFile(context, last)
        } catch (e: Exception) {
            _errorMessage.value = "Unable to share file: ${e.localizedMessage}"
        }
    }

    fun clearNotices() {
        _statusMessage.value = null
        _errorMessage.value = null
    }

    companion object {
        private const val TAG = "DocumentsViewModel"
    }
}
