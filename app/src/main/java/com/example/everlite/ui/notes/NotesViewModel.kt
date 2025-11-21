package com.example.everlite.ui.notes

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NoteRepository
import com.example.everlite.data.model.Note
import com.example.everlite.utils.PdfManager // ✅ Import PdfManager
import com.google.firebase.auth.FirebaseAuth // ✅ Import Auth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat // ✅ Import DateFormat
import java.util.*
import javax.inject.Inject

@HiltViewModel
class NotesViewModel @Inject constructor(
    private val noteRepository: NoteRepository,
    private val pdfManager: PdfManager // ✅ Inject PdfManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotesUiState())
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    private var allNotes = emptyList<Note>()

    init {
        loadAllNotes()
    }

    private fun loadAllNotes() {
        viewModelScope.launch {
            Log.d("NotesViewModel", "Starting to load notes")
            _uiState.update { it.copy(isLoading = true) }
            try {
                noteRepository.getAllNotes().collectLatest { notes ->
                    allNotes = notes
                    val isFirstLoad = _uiState.value.isLoading
                    _uiState.update { state ->
                        state.copy(
                            notes = notes,
                            filteredNotes = if (state.currentSearchQuery.isNotBlank()) {
                                filterNotes(notes, state.currentSearchQuery)
                            } else {
                                notes
                            },
                            isLoading = false,
                            error = null,
                            isRefreshing = !isFirstLoad
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { state ->
                    state.copy(isLoading = false, error = e.message ?: "Failed to load notes")
                }
            }
        }
    }

    // ... (searchNotes, filterNotes, addNewNote, updateNote, deleteNote remain the same) ...
    fun searchNotes(query: String) {
        _uiState.update { state ->
            state.copy(filteredNotes = filterNotes(allNotes, query), currentSearchQuery = query)
        }
    }

    private fun filterNotes(notes: List<Note>, query: String): List<Note> {
        if (query.isBlank()) return notes
        val lowercaseQuery = query.lowercase()
        return notes.filter { note ->
            note.title.lowercase().contains(lowercaseQuery) ||
                    note.content.lowercase().contains(lowercaseQuery)
        }
    }

    suspend fun deleteNote(note: Note) {
        try {
            noteRepository.deleteNote(note)
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.message) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    // ✅ NEW FUNCTION: Download PDF from List View
    fun downloadNotePdf(note: Note) {
        viewModelScope.launch {
            try {
                // 1. Get Username
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")

                // 2. Get Page Name
                val title = note.title.ifBlank { "Untitled" }
                val safePageName = title.replace(" ", "_").replace(Regex("[^a-zA-Z0-9_]"), "")

                // 3. Get Timestamp
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())

                // 4. Construct Filename
                val fileName = "${safeUserName}_${safePageName}_${timestamp}.pdf"

                // 5. Generate PDF
                val success = pdfManager.createAndSavePdf(
                    fileName = fileName,
                    title = title,
                    content = note.content,
                    "Notes Report"
                )

                // 6. Notify UI
                if (success) {
                    _uiState.update { it.copy(successMessage = "📄 PDF saved: $fileName") }
                } else {
                    _uiState.update { it.copy(error = "Failed to generate PDF") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "PDF Export Error: ${e.message}") }
            }
        }
    }

    // Helper to clear success message after showing it
    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }
}

/**
 * [NotesUiState]
 */
data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val filteredNotes: List<Note> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null // ✅ Added for PDF success snackbar
)