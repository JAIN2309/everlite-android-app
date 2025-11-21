package com.example.everlite.ui.notes

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.NoteRepository
import com.example.everlite.data.model.Note
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * [NotesViewModel]
 *
 * The "brain" for the [NotesFragment]. This class is responsible for:
 * 1. *Fetching* all notes from the 'noteRepository'.
 * 2. *Holding* the UI state (in 'uiState').
 * 3. *Handling* business logic (like searching/filtering).
 * 4. *Exposing* functions for the UI to call (like 'deleteNote').
 *
 * It has no knowledge of the Fragment and just emits state.
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the 'NoteRepository'.
class NotesViewModel @Inject constructor(
    private val noteRepository: NoteRepository
) : ViewModel() {

    // --- UI State Flow ---

    // '_uiState' is the *private*, *mutable* state.
    // Only the ViewModel can change this value.
    // It starts with a default, empty 'NotesUiState'.
    private val _uiState = MutableStateFlow(NotesUiState())

    // 'uiState' is the *public*, *read-only* 'StateFlow' version.
    // The Fragment 'collects' (observes) this flow to get all UI updates.
    // This is the "single source of truth" for the notes list UI.
    val uiState: StateFlow<NotesUiState> = _uiState.asStateFlow()

    // --- Internal State ---

    // A private in-memory cache of the *full* list of notes.
    // This is ESSENTIAL for fast client-side searching. When the user
    // types "A", we filter *this* list, not re-query the database.
    private var allNotes = emptyList<Note>()

    /**
     * This 'init' block runs *once* when the ViewModel is first created.
     * It's the perfect place to kick off the initial data load.
     */
    init {
        loadAllNotes()
    }

    /**
     * The main data loading function.
     * It launches a coroutine to listen to the repository's 'getAllNotes()' Flow.
     */
    private fun loadAllNotes() {
        // 'viewModelScope.launch' is the standard, lifecycle-safe way
        // to start a coroutine in a ViewModel. If the ViewModel is
        // destroyed, this coroutine is automatically cancelled.
        viewModelScope.launch {
            Log.d("NotesViewModel", "Starting to load notes")

            // 1. Tell the UI we are in the initial 'isLoading' state.
            _uiState.update { it.copy(isLoading = true) }

            // 2. Use a 'try/catch' to handle any exceptions from the data layer.
            try {
                // 3. 'getAllNotes()' returns a 'Flow'. We 'collect' it.
                // This 'collectLatest' block will re-run *every time* the
                // data changes in Firebase/Room. This gives us live, real-time updates.
                noteRepository.getAllNotes().collectLatest { notes ->
                    Log.d("NotesViewModel", "Received ${notes.size} notes from repository")

                    // 4. Update our private in-memory cache.
                    allNotes = notes

                    // 5. Get the 'isLoading' value from the *current* state.
                    // This is 'true' on the first run, 'false' on subsequent
                    // real-time updates.
                    val isFirstLoad = _uiState.value.isLoading

                    // 6. 'update' is the thread-safe way to change the state.
                    // It creates a *new* state object based on the old one.
                    _uiState.update { state ->
                        state.copy(
                            notes = notes, // Set the full list

                            // This is smart logic: If the user is *currently* searching
                            // while the data reloads, we must re-apply their search
                            // query to the new list.
                            filteredNotes = if (state.currentSearchQuery.isNotBlank()) {
                                filterNotes(notes, state.currentSearchQuery)
                            } else {
                                notes // Otherwise, just show the full new list
                            },

                            isLoading = false, // We are no longer loading
                            error = null, // Clear any previous errors

                            // 'isRefreshing' is 'true' *only* if this is a
                            // background reload (i.e., not the 'isFirstLoad').
                            isRefreshing = !isFirstLoad
                        )
                    }
                    Log.d("NotesViewModel", "Updated UI state with ${notes.size} notes")
                }
            } catch (e: Exception) {
                // --- Failure ---
                // If the 'try' block fails (e.g., no internet, permissions error),
                // we catch it and emit an 'Error' state.
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Failed to load notes"
                    )
                }
            }
        }
    }

    /**
     * This is called by the [BaseSearchFragment] every time the user
     * types in the search bar.
     */
    fun searchNotes(query: String) {
        // This operation is *very fast*. It does not go to the database.
        // It just filters the 'allNotes' list that's already in memory.
        _uiState.update { state ->
            state.copy(
                // Get the filtered results from our helper function
                filteredNotes = filterNotes(allNotes, query),
                // Store the 'query' in the state, so we can re-apply
                // it if the data reloads (see 'loadAllNotes')
                currentSearchQuery = query
            )
        }
    }

    /**
     * A private helper function to perform the in-memory filtering.
     */
    private fun filterNotes(notes: List<Note>, query: String): List<Note> {
        // If the query is blank, just return the full list.
        return if (query.isBlank()) {
            notes
        } else {
            // Otherwise, filter the list.
            val lowercaseQuery = query.lowercase()
            notes.filter { note ->
                // Check both the title and content for the query.
                note.title.lowercase().contains(lowercaseQuery) ||
                        note.content.lowercase().contains(lowercaseQuery)
            }
        }
    }

    /**
     * Exposes the 'insert' function from the repository to the UI.
     * This is a 'suspend' function, so the Fragment must call it
     * from a 'lifecycleScope.launch' block.
     * @return The ID of the newly created note, or -1 on failure.
     */
    suspend fun addNewNote(note: Note): Long {
        return try {
            noteRepository.insertNote(note)
        } catch (e: Exception) {
            // If the insert fails, update the UI state with an error.
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to add note"
                )
            }
            -1 // Return -1 to signal failure
        }
    }

    /**
     * Exposes the 'update' function from the repository.
     * This 'suspend' function re-throws the exception, which the
     * Fragment's 'try/catch' block will handle.
     */
    suspend fun updateNote(note: Note) {
        try {
            noteRepository.updateNote(note)
        } catch (e: Exception) {
            // If the update fails, update the UI state...
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to update note"
                )
            }
            // ...and "re-throw" the exception so the calling coroutine
            // (in the Fragment) knows that it failed.
            throw e
        }
    }

    /**
     * Exposes the 'delete' function from the repository.
     */
    suspend fun deleteNote(note: Note) {
        try {
            noteRepository.deleteNote(note)
        } catch (e: Exception) {
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to delete note"
                )
            }
            throw e
        }
    }

    /**
     * A helper function that allows the Fragment to "consume" an error.
     * The Fragment shows the error, then calls this to set 'error = null'.
     * This prevents the error from being shown again (e.g., on screen rotation).
     */
    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}

/**
 * [NotesUiState]
 *
 * This 'data class' represents *everything* the NotesFragment needs
 * to know to draw itself at any given moment. It is the "Single Source of Truth".
 * (This is placed at the bottom, which is a common Kotlin convention).
 *
 * @param notes The *complete*, unfiltered list of all notes.
 * @param filteredNotes The list that is *actually shown* to the user (which
 * might be the full list, or a filtered search result).
 * @param currentSearchQuery The text the user is currently searching for.
 * @param isLoading 'true' when we are doing the very first data load.
 * @param isRefreshing 'true' when we are refreshing data in the background.
 * @param error A 'String' holding an error message. The UI will "consume" this
 * (show a Toast/Snackbar) and then call 'clearError()'.
 */
data class NotesUiState(
    val notes: List<Note> = emptyList(),
    val filteredNotes: List<Note> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null
)