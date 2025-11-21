package com.example.everlite.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NoteRepository
import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Note
import com.example.everlite.data.model.Notebook
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject
import android.content.Context

import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R

/**
 * [NoteEditorViewModel]
 *
 * The "brain" for the [NoteEditorFragment]. This class is responsible for:
 * 1. Loading/creating a 'Note'.
 * 2. Saving a 'Note' (insert or update).
 * 3. Deleting a 'Note'.
 * 4. **Crucially, it also loads all 'Notebooks' and updates their
 * 'noteCount' when a note is saved or deleted.** This is a key
 * piece of business logic (denormalization).
 *
 * It communicates with the Fragment (the "View") via [uiState].
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and that Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the repositories
// and the 'ApplicationContext'.
class NoteEditorViewModel @Inject constructor(
    private val noteRepository: NoteRepository, // Repository for all 'Note' operations
    private val notebookRepository: NotebookRepository, // Repository for 'Notebook' operations
    @ApplicationContext private val context: Context // Used for getting string resources (R.string...)
) : ViewModel() {

    // --- UI State Flows ---

    // '_uiState' is the *private*, *mutable* state for the *editor*
    // (Loading, Loaded, Saved, etc.).
    private val _uiState = MutableStateFlow<NoteEditorUiState>(NoteEditorUiState.Loading)

    // 'uiState' is the *public*, *read-only* state that the Fragment observes.
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    // '_notebooks' is a *second* state flow, used to hold the list of
    // available notebooks (e.g., for a dropdown spinner in the UI).
    private val _notebooks = MutableStateFlow<List<Notebook>>(emptyList())

    // 'notebooks' is the public, read-only version for the Fragment to observe.
    val notebooks: StateFlow<List<Notebook>> = _notebooks.asStateFlow()

    // --- Internal State ---

    // This holds the *original* note that was loaded.
    // We use this to know if we are in "Edit Mode" (not null) or
    // "Create Mode" (null), and to get the original 'id' for updating.
    private var currentNote: Note? = null

    /**
     * Loads an existing note from the repository.
     * This is called by the Fragment in "Edit Mode".
     */
    fun loadNote(noteId: Long) {
        // Launch a new coroutine in the 'viewModelScope'.
        // This scope is 'lifecycle-aware' and will be automatically
        // cancelled if the ViewModel is destroyed, preventing leaks.
        viewModelScope.launch {

            // 1. Emit the 'Loading' state to the UI (e.g., show a progress bar)
            _uiState.value = NoteEditorUiState.Loading

            // 2. Use a 'try/catch' block for safe error handling.
            try {
                // 'noteRepository.getNoteById(noteId)' is a 'suspend'
                // function. The coroutine will "pause" here until the
                // repository returns with the data (e.g., from Firebase).
                val note = noteRepository.getNoteById(noteId)

                // 3. Store the loaded note internally.
                currentNote = note

                // 4. Emit the 'Loaded' or 'Error' state based on the result.
                _uiState.value = if (note != null) {
                    // --- Success ---
                    // Emit the 'Loaded' state with the note's data.
                    NoteEditorUiState.Loaded(
                        id = note.id,
                        title = note.title,
                        content = note.content,
                        isNewNote = false, // It's not new, we just loaded it.
                        createdAt = note.createdAt,
                        updatedAt = note.updatedAt
                    )
                } else {
                    // --- Not Found ---
                    // Emit an 'Error' state if the ID was valid but no note was found.
                    NoteEditorUiState.Error("Note not found")
                }
            } catch (e: Exception) {
                // --- Failure ---
                // Emit an 'Error' state if the 'try' block crashed (e.g., no internet).
                _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to load note")
            }
        }
    }

    /**
     * Sets the UI state to "Create Mode".
     * This is called by the Fragment when 'noteId' is 0.
     */
    fun createNewNote() {
        // Set the internal state to 'null' to signify "new".
        currentNote = null

        // Emit a 'Loaded' state with empty data.
        _uiState.value = NoteEditorUiState.Loaded(
            id = 0, // ID is 0 because it doesn't exist yet
            title = "",
            content = "",
            isNewNote = true, // Set the "new" flag to true
            createdAt = null,
            updatedAt = null
        )
    }

    /**
     * Fetches the list of all notebooks (e.g., for a dropdown spinner).
     * The Fragment can call this in 'onViewCreated' to populate its list.
     */
    fun loadNotebooks() {
        viewModelScope.launch {
            try {
                // 'collect' the flow of notebooks. Every time the
                // notebook list changes, this will update '_notebooks.value'.
                notebookRepository.getAllNotebooks().collect { notebooks ->
                    _notebooks.value = notebooks
                }
            } catch (e: Exception) {
                // Handle error silently or log.
                // A failure to load notebooks shouldn't *crash* the note editor.
                Log.e("NoteEditorViewModel", "Failed to load notebooks list", e)
            }
        }
    }

    /**
     * Saves the note (either as a new one or an update).
     * This is the main business logic function.
     *
     * @param title The note title from the 'EditText'.
     * @param content The note content from the 'EditText'.
     * @param notebookId The 'id' of the notebook this note should be in (or null).
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun saveNote(title: String, content: String, notebookId: Long? = null): Boolean {
        return try {
            // 1. Set the UI to 'Loading' to show a spinner
            _uiState.value = NoteEditorUiState.Loading
            Log.d("NoteEditorViewModel", "Set UI state to Loading")

            // 2. Determine if we are creating or updating
            val now = System.currentTimeMillis()

            // 'currentNote?.copy(...)'
            // If 'currentNote' is NOT null (Edit Mode),
            // create a *copy* of it, but with the new data.
            //
            // '?: Note(...)'
            // If 'currentNote' IS null (Create Mode),
            // create a brand new 'Note' object.
            val note = currentNote?.copy(
                title = title,
                content = content,
                updatedAt = now,
                notebookId = notebookId
            ) ?: Note(
                // 'id', 'createdAt', 'updatedAt' will be set by the repository
                title = title,
                content = content,
                notebookId = notebookId
            )

            // 3. Cache the 'originalNotebookId' *before* saving.
            // This is crucial for the "move" logic.
            val originalNotebookId = currentNote?.notebookId
            val isNewNote = currentNote == null

            // 4. Perform the save operation (Create or Update)
            if (isNewNote) {
                // --- CREATE Path ---
                noteRepository.insertNote(note)

                // Update the notebook count (if a notebook was selected)
                notebookId?.let { updateNotebookCount(it, 1) } // +1

                // Emit the 'Saved' state
                _uiState.value = NoteEditorUiState.Saved(context.getString(R.string.note_created))
                Log.d("NoteEditorViewModel", "Set UI state to Saved (created)")
            } else {
                // --- UPDATE Path ---
                noteRepository.updateNote(note)

                // Check if the note was *moved* from one notebook to another.
                if (originalNotebookId != notebookId) {
                    // It moved. Decrement the old notebook...
                    originalNotebookId?.let { updateNotebookCount(it, -1) } // -1
                    // ...and increment the new one.
                    notebookId?.let { updateNotebookCount(it, 1) } // +1
                }

                // Emit the 'Saved' state
                _uiState.value = NoteEditorUiState.Saved(context.getString(R.string.note_updated))
                Log.d("NoteEditorViewModel", "Set UI state to Saved (updated)")
            }

            true // Return 'true' for success
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to save note")
            false // Return 'false' for failure
        }
    }

    /**
     * A private helper to manage the 'noteCount' denormalization on a 'Notebook'.
     * This function is 'suspend' and runs asynchronously.
     *
     * @param notebookId The ID of the notebook to update.
     * @param increment '+1' to add a note, '-1' to remove a note.
     */
    private suspend fun updateNotebookCount(notebookId: Long, increment: Int) {
        try {
            // --- THIS IS THE FIX ---
            // Use the 'suspend' function 'getNotebookById' for a direct, one-shot fetch.
            // The old 'getAllNotebooks().collect' was buggy and would hang.
            val notebook = notebookRepository.getNotebookById(notebookId)

            notebook?.let {
                // Create a new 'copy' of the notebook with the updated count.
                val updatedNotebook = it.copy(
                    // 'maxOf(0, ...)' is a safety check to ensure
                    // the count never goes below zero.
                    noteCount = maxOf(0, it.noteCount + increment),
                    updatedAt = System.currentTimeMillis()
                )
                // Save the updated notebook back to the repository.
                notebookRepository.updateNotebook(updatedNotebook)
            }
        } catch (e: Exception) {
            // We log this error but don't re-throw it.
            // Failing to update the *count* (a secondary effect)
            // should not fail the primary *note save* operation.
            Log.e("NoteEditorViewModel", "Failed to update notebook count", e)
        }
    }

    /**
     * Deletes the current note from the repository.
     *
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun deleteNote(): Boolean {
        return try {
            val noteToDelete = currentNote

            if (noteToDelete != null) {
                // --- Delete Path ---
                // Only attempt to delete if we are in "Edit Mode"

                // 1. First, decrement the notebook count (if it had a notebook).
                noteToDelete.notebookId?.let { updateNotebookCount(it, -1) } // -1

                // 2. Now, delete the note itself.
                noteRepository.deleteNote(noteToDelete)

                // 3. Emit the 'Deleted' state.
                _uiState.value = NoteEditorUiState.Deleted(context.getString(R.string.note_deleted))
                true // Return 'true' for success
            } else {
                // --- No-Op Path ---
                // We were in "Create Mode" (no note to delete).
                // This is technically a "success" (nothing failed).
                true
            }
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = NoteEditorUiState.Error(e.message ?: "Failed to delete note")
            false
        }
    }
}

/**
 * Defines all possible states for the [NoteEditorFragment] UI.
 *
 * (Placing this at the bottom of the file is a common Kotlin convention
 * when the class is only used by this ViewModel).
 */
sealed class NoteEditorUiState {
    /**
     * The "waiting" state. The UI should show a loading indicator.
     */
    object Loading : NoteEditorUiState()

    /**
     * The "main" state. Data is loaded and ready for the user to view/edit.
     */
    data class Loaded(
        val id: Long,
        val title: String,
        val content: String,
        val isNewNote: Boolean,
        val createdAt: Long? = null,
        val updatedAt: Long? = null
    ) : NoteEditorUiState()

    /**
     * A "transient" (temporary) state. Emitted *after* a successful save.
     */
    data class Saved(val message: String) : NoteEditorUiState()

    /**
     * A "transient" state. Emitted *after* a successful delete.
     */
    data class Deleted(val message: String) : NoteEditorUiState()

    /**
     * An "error" state. The UI should show this 'message' in a 'Snackbar' or dialog.
     */
    data class Error(val message: String) : NoteEditorUiState()
}