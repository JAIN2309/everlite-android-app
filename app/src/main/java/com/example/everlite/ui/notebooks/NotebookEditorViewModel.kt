package com.example.everlite.ui.notebooks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Notebook
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R

/**
 * Defines all possible states for the [NotebookEditorFragment] UI.
 *
 * Using a 'sealed class' is a best practice for state management in MVVM.
 * It makes the state *explicit* and *type-safe*. The 'when' block
 * in the Fragment can be forced by the compiler to handle *every single one*
 * of these states, preventing bugs where a state (like 'Loading') is not handled.
 */
sealed class NotebookEditorUiState {

    /**
     * The "waiting" state. The UI should show a loading indicator.
     * We use 'data object' for states that don't hold any data.
     */
    data object Loading : NotebookEditorUiState()

    /**
     * The "main" state. Data is loaded and ready for the user to view/edit.
     * This 'data class' holds all the data the UI needs to display.
     */
    data class Loaded(
        val id: Long,
        val name: String,
        val description: String,
        val isNewNotebook: Boolean, // Flag to tell the UI if this is "Create" or "Edit" mode
        val createdAt: Long?,   // The original creation timestamp
        val updatedAt: Long?    // The last-updated timestamp
    ) : NotebookEditorUiState()

    /**
     * A "transient" (temporary) state. Emitted *after* a successful save.
     * The UI should react to this by showing a 'Snackbar' and navigating back.
     */
    data class Saved(val message: String) : NotebookEditorUiState()

    /**
     * A "transient" state. Emitted *after* a successful delete.
     * The UI should react by showing a 'Snackbar' and navigating back.
     */
    data class Deleted(val message: String) : NotebookEditorUiState()

    /**
     * An "error" state. The UI should show this 'message' in a 'Snackbar' or dialog.
     */
    data class Error(val message: String) : NotebookEditorUiState()
}

/**
 * The [ViewModel] for the [NotebookEditorFragment].
 *
 * This class holds and manages all the "business logic" and "state"
 * for the editor screen. It is responsible for:
 * 1. Loading the notebook to be edited.
 * 2. Setting up the state for a new notebook.
 * 3. Saving changes (either updating or inserting).
 * 4. Deleting the notebook.
 *
 * It communicates with the Fragment (the "View") via [uiState].
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and that Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the 'NotebookRepository'
// and the 'ApplicationContext'.
class NotebookEditorViewModel @Inject constructor(
    private val notebookRepository: NotebookRepository, // The data layer (Firebase, Room, etc.)
    @ApplicationContext private val context: Context // Used for getting string resources
) : ViewModel() {

    // --- UI State Flow ---

    // '_uiState' is the *private*, *mutable* state.
    // Only the ViewModel can change this value.
    // It starts in the 'Loading' state by default.
    private val _uiState = MutableStateFlow<NotebookEditorUiState>(NotebookEditorUiState.Loading)

    // 'uiState' is the *public*, *read-only* state (it's a 'StateFlow', not 'Mutable').
    // The Fragment 'collects' (observes) this flow to get UI updates.
    // This is the "single source of truth" for the editor's UI.
    val uiState: StateFlow<NotebookEditorUiState> = _uiState.asStateFlow()

    // --- Internal State ---

    // This holds the *original* notebook that was loaded.
    // We use this to know if we are in "Edit Mode" (not null) or
    // "Create Mode" (null), and to get the original 'id' for updating.
    private var currentNotebook: Notebook? = null

    /**
     * Loads an existing notebook from the repository.
     * This is called by the Fragment in "Edit Mode".
     */
    fun loadNotebook(notebookId: Long) {
        // Launch a new coroutine in the 'viewModelScope'.
        // This scope is 'lifecycle-aware' and will be automatically
        // cancelled if the ViewModel is destroyed, preventing leaks.
        viewModelScope.launch {

            // 1. Emit the 'Loading' state to the UI (e.g., show a progress bar)
            _uiState.value = NotebookEditorUiState.Loading

            // 2. Use a 'try/catch' block for safe error handling.
            try {
                // 'notebookRepository.getNotebookById(notebookId)' is a 'suspend'
                // function. The coroutine will "pause" here until the
                // repository returns with the data (e.g., from Firebase).
                val notebook = notebookRepository.getNotebookById(notebookId)

                // 3. Store the loaded notebook internally.
                currentNotebook = notebook

                // 4. Emit the 'Loaded' or 'Error' state based on the result.
                _uiState.value = if (notebook != null) {
                    // --- Success ---
                    // Emit the 'Loaded' state with the notebook's data.
                    NotebookEditorUiState.Loaded(
                        id = notebook.id,
                        name = notebook.name,
                        description = notebook.description,
                        isNewNotebook = false, // It's not new, we just loaded it.
                        createdAt = notebook.createdAt,
                        updatedAt = notebook.updatedAt
                    )
                } else {
                    // --- Not Found ---
                    // Emit an 'Error' state if the ID was valid but no notebook was found.
                    NotebookEditorUiState.Error("Notebook not found")
                }

            } catch (e: Exception) {
                // --- Failure ---
                // Emit an 'Error' state if the 'try' block crashed (e.g., no internet).
                _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to load notebook")
            }
        }
    }

    /**
     * Sets the UI state to "Create Mode".
     * This is called by the Fragment when 'notebookId' is 0.
     */
    fun createNewNotebook() {
        // Set the internal state to 'null' to signify "new".
        currentNotebook = null

        // Emit a 'Loaded' state with empty data.
        _uiState.value = NotebookEditorUiState.Loaded(
            id = 0, // ID is 0 because it doesn't exist yet
            name = "",
            description = "",
            isNewNotebook = true, // Set the "new" flag to true
            createdAt = null,
            updatedAt = null
        )

    }

    /**
     * Saves the notebook (either as a new one or an update).
     * This is a 'suspend' function because the repository calls are.
     *
     * @param name The notebook title from the 'EditText'.
     * @param description The notebook description from the 'EditText'.
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun saveNotebook(name: String, description: String): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val now = System.currentTimeMillis()

            // --- This is the key "Create vs. Update" logic ---
            //
            // 'currentNotebook?.copy(...)'
            // If 'currentNotebook' is NOT null (Edit Mode),
            // create a *copy* of it, but with the new name,
            // description, and 'updatedAt' timestamp.
            //
            // '?: Notebook(...)'
            // If 'currentNotebook' IS null (Create Mode),
            // create a brand new 'Notebook' object.
            val notebook = currentNotebook?.copy(
                name = name,
                description = description,
                updatedAt = now
            ) ?: Notebook(
                // Note: 'id', 'createdAt' are set by the *repository*
                // for new notebooks, so we just provide the essentials.
                name = name,
                description = description
            )

            val isNewNotebook = currentNotebook == null

            if (isNewNotebook) {
                // --- Create Path ---
                notebookRepository.insertNotebook(notebook)
                // Emit the 'Saved' state with a "created" message
                _uiState.value = NotebookEditorUiState.Saved("🎉 Hurray! Notebook created successfully")
            } else {
                // --- Update Path ---
                notebookRepository.updateNotebook(notebook)
                // Emit the 'Saved' state with an "updated" message
                _uiState.value = NotebookEditorUiState.Saved("✨ Perfect! Notebook updated successfully")
            }

            true // Return 'true' for success
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to save notebook")
            false // Return 'false' for failure
        }
    }

    /**
     * Deletes the current notebook from the repository.
     *
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun deleteNotebook(): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val notebookToDelete = currentNotebook

            if (notebookToDelete != null) {
                // --- Delete Path ---
                // Only attempt to delete if we are in "Edit Mode"
                // and have a 'currentNotebook' to delete.
                notebookRepository.deleteNotebook(notebookToDelete)

                // Emit the 'Deleted' state.
                _uiState.value = NotebookEditorUiState.Deleted("🗑️ Notebook deleted successfully")
                true // Return 'true' for success
            } else {
                // --- No-Op Path ---
                // We were in "Create Mode" (no notebook to delete).
                // This is technically a "success" (nothing failed).
                true
            }
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = NotebookEditorUiState.Error(e.message ?: "Failed to delete notebook")
            false
        }
    }
}