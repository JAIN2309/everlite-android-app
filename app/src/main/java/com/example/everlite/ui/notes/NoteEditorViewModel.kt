package com.example.everlite.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NoteRepository
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Note
import com.example.everlite.data.model.Notebook
import com.example.everlite.utils.PdfManager // ✅ Import PdfManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject
import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth // ✅ Import FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R
import java.text.SimpleDateFormat // ✅ Import SimpleDateFormat

/**
 * [NoteEditorViewModel]
 * The "brain" for the [NoteEditorFragment].
 */
@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val notebookRepository: NotebookRepository,
    private val pdfManager: PdfManager, // ✅ Inject PdfManager
    @ApplicationContext private val context: Context
) : ViewModel() {

    // --- UI State Flows ---
    private val _uiState = MutableStateFlow<NoteEditorUiState>(NoteEditorUiState.Loading)
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    private val _notebooks = MutableStateFlow<List<Notebook>>(emptyList())
    val notebooks: StateFlow<List<Notebook>> = _notebooks.asStateFlow()

    // --- Internal State ---
    private var currentNote: Note? = null

    fun loadNote(noteId: Long) {
        viewModelScope.launch {
            _uiState.value = NoteEditorUiState.Loading
            try {
                val note = noteRepository.getNoteById(noteId)
                currentNote = note
                _uiState.value = if (note != null) {
                    NoteEditorUiState.Loaded(
                        id = note.id,
                        title = note.title,
                        content = note.content,
                        isNewNote = false,
                        createdAt = note.createdAt,
                        updatedAt = note.updatedAt
                    )
                } else {
                    NoteEditorUiState.Error("Note not found")
                }
            } catch (e: Exception) {
                _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to load note")
            }
        }
    }

    fun createNewNote() {
        currentNote = null
        _uiState.value = NoteEditorUiState.Loaded(
            id = 0,
            title = "",
            content = "",
            isNewNote = true,
            createdAt = null,
            updatedAt = null
        )
    }

    fun loadNotebooks() {
        viewModelScope.launch {
            try {
                notebookRepository.getAllNotebooks().collect { notebooks ->
                    _notebooks.value = notebooks
                }
            } catch (e: Exception) {
                Log.e("NoteEditorViewModel", "Failed to load notebooks list", e)
            }
        }
    }

    suspend fun saveNote(title: String, content: String, notebookId: Long? = null): Boolean {
        return try {
            _uiState.value = NoteEditorUiState.Loading
            val now = System.currentTimeMillis()
            val note = currentNote?.copy(
                title = title,
                content = content,
                updatedAt = now,
                notebookId = notebookId
            ) ?: Note(
                title = title,
                content = content,
                notebookId = notebookId
            )

            val originalNotebookId = currentNote?.notebookId
            val isNewNote = currentNote == null

            if (isNewNote) {
                noteRepository.insertNote(note)
                notebookId?.let { updateNotebookCount(it, 1) }
                _uiState.value = NoteEditorUiState.Saved(context.getString(R.string.note_created))
            } else {
                noteRepository.updateNote(note)
                if (originalNotebookId != notebookId) {
                    originalNotebookId?.let { updateNotebookCount(it, -1) }
                    notebookId?.let { updateNotebookCount(it, 1) }
                }
                _uiState.value = NoteEditorUiState.Saved(context.getString(R.string.note_updated))
            }
            true
        } catch (e: Exception) {
            _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to save note")
            false
        }
    }

    /**
     * 📄 EXPORT TO PDF
     * Constructs filename: username_notetitle_timestamp.pdf
     */
    fun downloadNoteAsPdf(currentTitle: String, currentContent: String) {
        viewModelScope.launch {
            // 1. Show loading state to prevent double-taps
            _uiState.value = NoteEditorUiState.Loading

            try {
                // 2. Generate Consistent Filename (Everlite_Note_Title_Date.pdf)
                val fileName = pdfManager.generateFileName(currentTitle, "Note")

                // 3. Create and Save PDF
                val success = pdfManager.createAndSavePdf(
                    fileName = fileName,
                    title = currentTitle.ifBlank { "Untitled Note" },
                    content = currentContent,
                    reportType = "Note Report"
                )

                // 4. Notify UI
                if (success) {
                    _uiState.value = NoteEditorUiState.PdfExported("📄 Saved: $fileName")
                } else {
                    _uiState.value = NoteEditorUiState.Error("Failed to generate PDF")
                }
            } catch (e: Exception) {
                _uiState.value = NoteEditorUiState.Error("Export Error: ${e.message}")
            }
        }
    }

    private suspend fun updateNotebookCount(notebookId: Long, increment: Int) {
        try {
            val notebook = notebookRepository.getNotebookById(notebookId)
            notebook?.let {
                val updatedNotebook = it.copy(
                    noteCount = maxOf(0, it.noteCount + increment),
                    updatedAt = System.currentTimeMillis()
                )
                notebookRepository.updateNotebook(updatedNotebook)
            }
        } catch (e: Exception) {
            Log.e("NoteEditorViewModel", "Failed to update notebook count", e)
        }
    }

    suspend fun deleteNote(): Boolean {
        return try {
            val noteToDelete = currentNote
            if (noteToDelete != null) {
                noteToDelete.notebookId?.let { updateNotebookCount(it, -1) }
                noteRepository.deleteNote(noteToDelete)
                _uiState.value = NoteEditorUiState.Deleted(context.getString(R.string.note_deleted))
                true
            } else {
                true
            }
        } catch (e: Exception) {
            _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to delete note")
            false
        }
    }
}

/**
 * Defines all possible states for the [NoteEditorFragment] UI.
 */
sealed class NoteEditorUiState {
    object Loading : NoteEditorUiState()

    data class Loaded(
        val id: Long,
        val title: String,
        val content: String,
        val isNewNote: Boolean,
        val createdAt: Long? = null,
        val updatedAt: Long? = null
    ) : NoteEditorUiState()

    data class Saved(val message: String) : NoteEditorUiState()
    data class Deleted(val message: String) : NoteEditorUiState()
    data class Error(val message: String) : NoteEditorUiState()

    // ✅ New State for PDF Export
    data class PdfExported(val message: String) : NoteEditorUiState()
}