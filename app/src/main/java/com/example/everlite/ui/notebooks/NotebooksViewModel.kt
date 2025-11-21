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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.text.SimpleDateFormat
import java.util.*

@HiltViewModel
class NotebooksViewModel @Inject constructor(
    private val notebookRepository: NotebookRepository,
    private val pdfManager: PdfManager // ✅ Inject
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotebooksUiState())
    val uiState: StateFlow<NotebooksUiState> = _uiState.asStateFlow()

    private var allNotebooks = emptyList<Notebook>()

    init {
        loadAllNotebooks()
    }

    private fun loadAllNotebooks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                notebookRepository.getAllNotebooks().collectLatest { notebooks ->
                    allNotebooks = notebooks
                    val isFirstLoad = _uiState.value.isLoading
                    _uiState.update { state ->
                        state.copy(
                            notebooks = notebooks,
                            filteredNotebooks = if (state.currentSearchQuery.isNotBlank()) {
                                filterNotebooks(notebooks, state.currentSearchQuery)
                            } else {
                                notebooks
                            },
                            isLoading = false,
                            error = null,
                            isRefreshing = !isFirstLoad
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    fun searchNotebooks(query: String) {
        _uiState.update { it.copy(filteredNotebooks = filterNotebooks(allNotebooks, query), currentSearchQuery = query) }
    }

    private fun filterNotebooks(notebooks: List<Notebook>, query: String): List<Notebook> {
        if (query.isBlank()) return notebooks
        val lowercaseQuery = query.lowercase()
        return notebooks.filter { notebook ->
            notebook.name.lowercase().contains(lowercaseQuery) ||
                    notebook.description.lowercase().contains(lowercaseQuery)
        }
    }

    suspend fun deleteNotebook(notebook: Notebook) {
        try {
            notebookRepository.deleteNotebook(notebook)
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.message) }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }

    // ✅ RENAMED: This must be 'downloadNotebookPdf' to match the Fragment call
    fun downloadNotebookPdf(notebook: Notebook) {
        viewModelScope.launch {
            try {
                // 1. Get User Name
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")

                // 2. Get Notebook Name
                val safeTitle = notebook.name.ifBlank { "Untitled_Notebook" }.replace(" ", "_")

                // 3. Get Timestamp
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())

                // 4. Construct Filename
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                // 5. Format PDF Content
                val pdfContent = """
                    Notebook: ${notebook.name}
                    Notes: ${notebook.noteCount}
                    
                    Description:
                    ${notebook.description}
                """.trimIndent()

                // 6. Generate PDF
                val success = pdfManager.createAndSavePdf(fileName, notebook.name, pdfContent,"Notebooks Report")

                // 7. Update UI
                if (success) {
                    _uiState.update { it.copy(successMessage = "📄 Saved: $fileName") }
                } else {
                    _uiState.update { it.copy(error = "Failed to generate PDF") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Export Error: ${e.message}") }
            }
        }
    }
}

data class NotebooksUiState(
    val notebooks: List<Notebook> = emptyList(),
    val filteredNotebooks: List<Notebook> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null // ✅ Added
)