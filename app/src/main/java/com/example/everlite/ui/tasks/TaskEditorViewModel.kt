package com.example.everlite.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus
import com.example.everlite.data.TaskRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R

/**
 * Defines all possible states for the [TaskEditorFragment] UI.
 *
 * Using a 'sealed class' is a best practice for state management in MVVM.
 * It makes the state *explicit* and *type-safe*. The 'when' block
 * in the Fragment can be forced by the compiler to handle *every single one*
 * of these states, preventing bugs where a state (like 'Loading') is not handled.
 */
sealed class TaskEditorUiState {

    /**
     * The "waiting" state. The UI should show a loading indicator.
     * We use 'data object' for states that don't hold any data.
     */
    data object Loading : TaskEditorUiState()

    /**
     * The "main" state. Data is loaded and ready for the user to view/edit.
     * This 'data class' holds all the data the UI needs to display.
     */
    data class Loaded(
        val id: Long,
        val title: String,
        val description: String,
        val status: String?, // The raw string value (e.g., "not_started")
        val deadline: Long?, // Nullable timestamp
        val createdAt: Long?,
        val updatedAt: Long?,
        val isNewTask: Boolean // Flag to tell the UI if this is "Create" or "Edit" mode
    ) : TaskEditorUiState()

    /**
     * A "transient" (temporary) state. Emitted *after* a successful save.
     * The UI should react to this by showing a 'Snackbar' and navigating back.
     */
    data class Saved(val message: String) : TaskEditorUiState()

    /**
     * A "transient" state. Emitted *after* a successful delete.
     * The UI should react by showing a 'Snackbar' and navigating back.
     */
    data class Deleted(val message: String) : TaskEditorUiState()

    /**
     * An "error" state. The UI should show this 'message' in a 'Snackbar' or dialog.
     */
    data class Error(val message: String) : TaskEditorUiState()
}

/**
 * The [ViewModel] for the [TaskEditorFragment].
 *
 * This class holds and manages all the "business logic" and "state"
 * for the editor screen. It is responsible for:
 * 1. Loading the task to be edited.
 * 2. Setting up the state for a new task.
 * 3. Saving changes (either updating or inserting).
 * 4. Deleting the task.
 *
 * It communicates with the Fragment (the "View") via [uiState].
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and that Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the 'TaskRepository'
// and the 'ApplicationContext'.
class TaskEditorViewModel @Inject constructor(
    private val taskRepository: TaskRepository, // The data layer (Firebase, Room, etc.)
    @ApplicationContext private val context: Context // Used for getting string resources
) : ViewModel() {

    // --- UI State Flow ---

    // '_uiState' is the *private*, *mutable* state.
    // Only the ViewModel can change this value.
    // It starts in the 'Loading' state by default.
    private val _uiState = MutableStateFlow<TaskEditorUiState>(TaskEditorUiState.Loading)

    // 'uiState' is the *public*, *read-only* state (it's a 'StateFlow', not 'Mutable').
    // The Fragment 'collects' (observes) this flow to get UI updates.
    // This is the "single source of truth" for the editor's UI.
    val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

    // --- Internal State ---

    // This holds the *original* task that was loaded.
    // We use this to know if we are in "Edit Mode" (not null) or
    // "Create Mode" (null), and to get the original 'id' for updating.
    private var currentTask: Task? = null

    /**
     * Loads an existing task from the repository.
     * This is called by the Fragment in "Edit Mode".
     */
    fun loadTask(taskId: Long) {
        // Launch a new coroutine in the 'viewModelScope'.
        // This scope is 'lifecycle-aware' and will be automatically
        // cancelled if the ViewModel is destroyed, preventing leaks.
        viewModelScope.launch {

            // 1. Emit the 'Loading' state to the UI (e.g., show a progress bar)
            _uiState.value = TaskEditorUiState.Loading

            // 2. Use a 'try/catch' block for safe error handling.
            try {
                // 'taskRepository.getTaskById(taskId)' is a 'suspend'
                // function. The coroutine will "pause" here until the
                // repository returns with the data (e.g., from Firebase).
                val task = taskRepository.getTaskById(taskId)

                // 3. Store the loaded task internally.
                currentTask = task

                // 4. Emit the 'Loaded' or 'Error' state based on the result.
                if (task != null) {
                    // --- Success ---
                    // Emit the 'Loaded' state with the task's data.
                    _uiState.value = TaskEditorUiState.Loaded(
                        id = task.id,
                        title = task.title,
                        description = task.description,
                        status = task.status,
                        deadline = task.deadline,
                        createdAt = task.createdAt,
                        updatedAt = task.updatedAt,
                        isNewTask = false // It's not new, we just loaded it.
                    )
                } else {
                    // --- Not Found ---
                    // Emit an 'Error' state if the ID was valid but no task was found.
                    _uiState.value = TaskEditorUiState.Error("Task not found")
                }
            } catch (e: Exception) {
                // --- Failure ---
                // Emit an 'Error' state if the 'try' block crashed (e.g., no internet).
                _uiState.value = TaskEditorUiState.Error(e.message ?: "Failed to load task")
            }
        }
    }

    /**
     * Sets the UI state to "Create Mode".
     * This is called by the Fragment when 'taskId' is 0.
     */
    fun createNewTask() {
        // Set the internal state to 'null' to signify "new".
        currentTask = null

        // Emit a 'Loaded' state with all the default/empty values.
        _uiState.value = TaskEditorUiState.Loaded(
            id = 0, // ID is 0 because it doesn't exist yet
            title = "",
            description = "",
            status = TaskStatus.NOT_STARTED.value, // Default to "Not Started"
            deadline = null,
            createdAt = null,
            updatedAt = null,
            isNewTask = true // Set the "new" flag to true
        )
    }

    /**
     * Saves the task (either as a new one or an update).
     * This is a 'suspend' function because the repository calls are.
     *
     * @param title The task title from the 'EditText'.
     * @param description The task description from the 'EditText'.
     * @param status The raw string value of the selected status (e.g., "in_progress").
     * @param deadline The selected deadline timestamp, or 'null'.
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun saveTask(title: String, description: String, status: String = TaskStatus.NOT_STARTED.value, deadline: Long? = null): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val now = System.currentTimeMillis()

            // --- This is the key "Create vs. Update" logic ---
            //
            // 'currentTask?.copy(...)'
            // If 'currentTask' is NOT null (Edit Mode),
            // create a *copy* of it, but with the new values.
            //
            // '?: Task(...)'
            // If 'currentTask' IS null (Create Mode),
            // create a brand new 'Task' object.
            val task = currentTask?.copy(
                title = title,
                description = description,
                status = status,
                deadline = deadline,
                updatedAt = now
            ) ?: Task(
                // Note: 'id', 'createdAt' will be set by the *repository*
                // on insert, so we just provide the essentials.
                title = title,
                description = description,
                status = status,
                deadline = deadline
            )

            val isNewTask = currentTask == null

            if (isNewTask) {
                // --- Create Path ---
                taskRepository.insertTask(task)
                // Emit the 'Saved' state with a "created" message
                _uiState.value = TaskEditorUiState.Saved("🎉 Hurray! Task created successfully")
            } else {
                // --- Update Path ---
                taskRepository.updateTask(task)
                // Emit the 'Saved' state with an "updated" message
                _uiState.value = TaskEditorUiState.Saved("✨ Perfect! Task updated successfully")
            }

            true // Return 'true' for success
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = TaskEditorUiState.Error(e.message ?: "Failed to save task")
            false // Return 'false' for failure
        }
    }

    /**
     * Deletes the current task from the repository.
     *
     * @return 'true' on success, 'false' on failure.
     */
    suspend fun deleteTask(): Boolean {
        // Use 'try/catch' to handle any potential errors from the repository.
        return try {
            val taskToDelete = currentTask

            if (taskToDelete != null) {
                // --- Delete Path ---
                // Only attempt to delete if we are in "Edit Mode"
                // and have a 'currentTask' to delete.
                taskRepository.deleteTask(taskToDelete)

                // Emit the 'Deleted' state.
                _uiState.value = TaskEditorUiState.Deleted("🗑️ Task deleted successfully")
                true // Return 'true' for success
            } else {
                // --- No-Op Path ---
                // We were in "Create Mode" (no task to delete).
                // This is technically a "success" (nothing failed).
                true
            }
        } catch (e: Exception) {
            // --- Failure ---
            // Emit an 'Error' state and return 'false'.
            _uiState.value = TaskEditorUiState.Error(e.message ?: "Failed to delete task")
            false
        }
    }
}