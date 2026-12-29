package com.example.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DiabloRepository
import com.example.domain.CropMode
import com.example.domain.ImageEditState
import com.example.domain.ImageEditorEngine
import com.example.domain.ImageFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class ImageSnapshot(
    val sourceBitmap: Bitmap,
    val editState: ImageEditState
)

class ImagesViewModel(
    private val repository: DiabloRepository
) : ViewModel() {

    private val _sourceBitmap = MutableStateFlow<Bitmap?>(null)
    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _editState = MutableStateFlow(ImageEditState())
    val editState: StateFlow<ImageEditState> = _editState.asStateFlow()

    private val undoStack = ArrayDeque<ImageSnapshot>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _isAiEditing = MutableStateFlow(false)
    val isAiEditing: StateFlow<Boolean> = _isAiEditing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var renderJob: Job? = null
    private var lastSliderPushAtMs: Long = 0L

    fun loadImage(context: Context, uri: Uri) {
        renderJob?.cancel()
        viewModelScope.launch {
            _errorMessage.value = null
            _statusMessage.value = null
            val bmp = withContext(Dispatchers.IO) {
                ImageEditorEngine.decodeScaledBitmap(context, uri)
            }
            if (bmp != null) {
                undoStack.clear()
                _canUndo.value = false
                _sourceBitmap.value = bmp
                _editState.value = ImageEditState()
                _previewBitmap.value = bmp
                _statusMessage.value = "Image loaded (${bmp.width}×${bmp.height})."
            } else {
                _errorMessage.value = "Unable to decode the selected image."
            }
        }
    }

    private fun pushUndoSnapshot(coalesceWindowMs: Long = 0L) {
        val src = _sourceBitmap.value ?: return
        val now = System.currentTimeMillis()
        if (coalesceWindowMs > 0L && now - lastSliderPushAtMs < coalesceWindowMs && undoStack.isNotEmpty()) {
            return
        }
        lastSliderPushAtMs = now
        if (undoStack.size >= MAX_UNDO_STEPS) {
            undoStack.removeFirst()
        }
        undoStack.addLast(ImageSnapshot(src, _editState.value))
        _canUndo.value = undoStack.isNotEmpty()
    }

    fun undo() {
        val snap = undoStack.removeLastOrNull() ?: return
        _canUndo.value = undoStack.isNotEmpty()
        _sourceBitmap.value = snap.sourceBitmap
        _editState.value = snap.editState
        rerender()
        _statusMessage.value = "Undid last edit."
    }

    fun rotate90() {
        pushUndoSnapshot()
        updateEdit { it.copy(rotationDegrees = (it.rotationDegrees + 90) % 360) }
    }

    fun setCropMode(mode: CropMode) {
        if (_editState.value.cropMode == mode) return
        pushUndoSnapshot()
        updateEdit { it.copy(cropMode = mode) }
    }

    fun setFilter(filter: ImageFilter) {
        if (_editState.value.filter == filter) return
        pushUndoSnapshot()
        updateEdit { it.copy(filter = filter) }
    }

    fun setBrightness(v: Float) {
        pushUndoSnapshot(coalesceWindowMs = 600L)
        updateEdit { it.copy(brightness = v) }
    }

    fun setContrast(v: Float) {
        pushUndoSnapshot(coalesceWindowMs = 600L)
        updateEdit { it.copy(contrast = v) }
    }

    fun setOverlayText(text: String) {
        pushUndoSnapshot(coalesceWindowMs = 800L)
        updateEdit { it.copy(overlayText = text) }
    }

    fun toggleTextPosition() {
        pushUndoSnapshot()
        updateEdit { it.copy(textAtBottom = !it.textAtBottom) }
    }

    fun toggleTextColor() {
        pushUndoSnapshot()
        updateEdit { it.copy(textIsCyan = !it.textIsCyan) }
    }

    fun resetEdits() {
        if (_sourceBitmap.value == null) return
        pushUndoSnapshot()
        _editState.value = ImageEditState()
        rerender()
    }

    private fun updateEdit(transform: (ImageEditState) -> ImageEditState) {
        _editState.value = transform(_editState.value)
        rerender()
    }

    private fun rerender() {
        val src = _sourceBitmap.value ?: return
        val state = _editState.value
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val rendered = withContext(Dispatchers.Default) {
                ensureActive()
                ImageEditorEngine.render(src, state)
            }
            ensureActive()
            _previewBitmap.value = rendered
        }
    }

    fun runAiEdit(instruction: String) {
        val current = _previewBitmap.value ?: run {
            _errorMessage.value = "Pick an image first before running AI editing."
            return
        }
        val clean = instruction.trim()
        if (clean.isEmpty()) {
            _errorMessage.value = "Enter an AI editing instruction."
            return
        }
        if (_isAiEditing.value) return

        viewModelScope.launch {
            _isAiEditing.value = true
            _errorMessage.value = null
            _statusMessage.value = "Sending to Gemini image model (may take 30–60s)..."
            try {
                val edited = repository.editImage(current, clean)
                pushUndoSnapshot()
                renderJob?.cancel()
                _sourceBitmap.value = edited
                _editState.value = ImageEditState()
                _previewBitmap.value = edited
                _statusMessage.value = "AI edit applied. Tap Undo to revert."
            } catch (e: TimeoutCancellationException) {
                _errorMessage.value = "AI image editing timed out after 60 seconds."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI image edit failed", e)
                _errorMessage.value = e.localizedMessage
                    ?: "AI image edit failed. Gemini image models require Firebase Blaze billing."
            } finally {
                _isAiEditing.value = false
            }
        }
    }

    fun saveToGallery(context: Context) {
        val bmp = _previewBitmap.value ?: run {
            _errorMessage.value = "Pick an image first."
            return
        }
        viewModelScope.launch {
            _errorMessage.value = null
            try {
                val path = withContext(Dispatchers.IO) {
                    ImageEditorEngine.saveToGallery(context, bmp)
                }
                _statusMessage.value = "Saved to gallery: $path"
            } catch (e: Exception) {
                _errorMessage.value = "Failed to save image: ${e.localizedMessage}"
            }
        }
    }

    companion object {
        private const val TAG = "ImagesViewModel"
        private const val MAX_UNDO_STEPS = 12
    }
}
