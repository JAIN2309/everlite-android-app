package com.example.everlite.ui.notebooks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Notebook
import com.example.everlite.utils.PdfManager // ✅ Import
import com.google.firebase.auth.FirebaseAuth // ✅ Import
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.text.SimpleDateFormat
import java.util.*

@HiltViewModel
class NotebookEditorViewModel @Inject constructor(
    private val notebookRepository: NotebookRepository,
    private val pdfManager: PdfManager, // ✅ Inject PdfManager
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<NotebookEditorUiState>(NotebookEditorUiState.Loading)
    val uiState: StateFlow<NotebookEditorUiState> = _uiState.asStateFlow()
    private var currentNotebook: Notebook? = null

    fun loadNotebook(notebookId: Long) {
        viewModelScope.launch {
            _uiState.value = NotebookEditorUiState.Loading
            try {
                val notebook = notebookRepository.getNotebookById(notebookId)
                currentNotebook = notebook
                _uiState.value = if (notebook != null) {
                    NotebookEditorUiState.Loaded(
                        id = notebook.id,
                        name = notebook.name,
                        description = notebook.description,
                        isNewNotebook = false,
                        createdAt = notebook.createdAt,
                        updatedAt = notebook.updatedAt
                    )
                } else {
                    NotebookEditorUiState.Error("Notebook not found")
                }
            } catch (e: Exception) {
                _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to load notebook")
            }
        }
    }

    fun createNewNotebook() {
        currentNotebook = null
        _uiState.value = NotebookEditorUiState.Loaded(
            id = 0, name = "", description = "", isNewNotebook = true, createdAt = null, updatedAt = null
        )
    }

    suspend fun saveNotebook(name: String, description: String): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val notebook = currentNotebook?.copy(
                name = name, description = description, updatedAt = now
            ) ?: Notebook(name = name, description = description)

            if (currentNotebook == null) {
                notebookRepository.insertNotebook(notebook)
                _uiState.value = NotebookEditorUiState.Saved("🎉 Notebook created successfully")
            } else {
                notebookRepository.updateNotebook(notebook)
                _uiState.value = NotebookEditorUiState.Saved("✨ Notebook updated successfully")
            }
            true
        } catch (e: Exception) {
            _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to save notebook")
            false
        }
    }

    suspend fun deleteNotebook(): Boolean {
        return try {
            currentNotebook?.let { notebookRepository.deleteNotebook(it) }
            _uiState.value = NotebookEditorUiState.Deleted("🗑️ Notebook deleted successfully")
            true
        } catch (e: Exception) {
            _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to delete notebook")
            false
        }
    }

    /**
     * 📄 Download Notebook PDF
     * Filename: username_NotebookName_timestamp.pdf
     */
    fun downloadNotebookAsPdf(name: String, description: String) {
        viewModelScope.launch {
            try {
                // 1. Generate Filename
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")
                val safeTitle = if (name.isBlank()) "Untitled_Notebook" else name.replace(" ", "_")
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                // 2. Format Content
                val noteCount = currentNotebook?.noteCount ?: 0
                val pdfContent = """
                    Contains $noteCount Notes.
                    
                    Description:
                    $description
                """.trimIndent()

                // 3. Create PDF
                val success = pdfManager.createAndSavePdf(fileName, name, pdfContent,"Notebooks Report")

                // 4. Update UI
                if (success) {
                    _uiState.value = NotebookEditorUiState.PdfExported("📄 Notebook saved to Downloads: $fileName")
                } else {
                    _uiState.value = NotebookEditorUiState.Error("Failed to generate PDF")
                }
            } catch (e: Exception) {
                _uiState.value = NotebookEditorUiState.Error("Export Error: ${e.message}")
            }
        }
    }
}

// ✅ Update UI State
sealed class NotebookEditorUiState {
    object Loading : NotebookEditorUiState()
    data class Loaded(
        val id: Long, val name: String, val description: String,
        val isNewNotebook: Boolean, val createdAt: Long?, val updatedAt: Long?
    ) : NotebookEditorUiState()
    data class Saved(val message: String) : NotebookEditorUiState()
    data class Deleted(val message: String) : NotebookEditorUiState()
    data class Error(val message: String) : NotebookEditorUiState()

    // New State
    data class PdfExported(val message: String) : NotebookEditorUiState()
}