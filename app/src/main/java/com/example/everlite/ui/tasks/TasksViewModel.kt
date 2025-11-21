package com.example.everlite.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.TaskRepository
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus // <-- Correctly imported for status logic
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * [TasksUiState]
 *
 * This 'data class' represents *everything* the TasksFragment needs
 * to know to draw itself at any given moment. It is the "Single Source of Truth".
 *
 * @param tasks The *complete*, unfiltered list of all tasks.
 * @param filteredTasks The list that is *actually shown* to the user (which
 * might be the full list, or a filtered search result).
 * @param currentSearchQuery The text the user is currently searching for.
 * @param isLoading 'true' when we are doing the very first data load.
 * @param isRefreshing 'true' when we are refreshing data in the background.
 * @param error A 'String' holding an error message. The UI will "consume" this
 * (show a Toast/Snackbar) and then call 'clearError()'.
 * @param isAdvancedViewVisible 'true' if the user has tapped the "Advanced View" button.
 * @param totalTaskCount The count of *all* tasks.
 * @param notStartedCount The count of tasks with 'NOT_STARTED' status.
 * @param inProgressCount The count of tasks with 'IN_PROGRESS' status.
 * @param completedCount The count of tasks with 'COMPLETED' status.
 */
data class TasksUiState(
    val tasks: List<Task> = emptyList(),
    val filteredTasks: List<Task> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,

    // --- Add these new fields for the advanced view ---
    val isAdvancedViewVisible: Boolean = false,
    val totalTaskCount: Int = 0,
    val notStartedCount: Int = 0,
    val inProgressCount: Int = 0,
    val completedCount: Int = 0
)

/**
 * [TasksViewModel]
 *
 * The "brain" for the [TasksFragment]. This class is responsible for:
 * 1. *Fetching* all tasks from the 'taskRepository'.
 * 2. *Holding* the UI state (in 'uiState').
 * 3. *Handling* business logic (like searching, filtering, and calculating stats).
 * 4. *Exposing* functions for the UI to call (like 'deleteTask').
 *
 * It has no knowledge of the Fragment and just emits state.
 */
// '@HiltViewModel' tells Hilt that this is a ViewModel and Hilt
// should be responsible for creating it and providing its dependencies.
@HiltViewModel
// '@Inject constructor()' tells Hilt *how* to create this ViewModel.
// Hilt will automatically find and "inject" (provide) the 'TaskRepository'.
class TasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository
) : ViewModel() {

    // --- UI State Flow ---

    // '_uiState' is the *private*, *mutable* state.
    // Only the ViewModel can change this value.
    // It starts with a default, empty 'TasksUiState'.
    private val _uiState = MutableStateFlow(TasksUiState())

    // 'uiState' is the *public*, *read-only* 'StateFlow' version.
    // The Fragment 'collects' (observes) this flow to get all UI updates.
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    // --- Internal State ---

    // A private in-memory cache of the *full* list of tasks.
    // This is ESSENTIAL for fast client-side searching. When the user
    // types "A", we filter *this* list, not re-query the database.
    private var allTasks = emptyList<Task>()

    /**
     * This 'init' block runs *once* when the ViewModel is first created.
     * It's the perfect place to kick off the initial data load.
     */
    init {
        loadAllTasks()
    }

    /**
     * The main data loading function.
     * It launches a coroutine to listen to the repository's 'getAllTasks()' Flow.
     */
    private fun loadAllTasks() {
        // 'viewModelScope.launch' is the standard, lifecycle-safe way
        // to start a coroutine in a ViewModel. If the ViewModel is
        // destroyed, this coroutine is automatically cancelled.
        viewModelScope.launch {

            // 1. Tell the UI we are in the initial 'isLoading' state.
            _uiState.update { it.copy(isLoading = true) }

            // 2. Use a 'try/catch' to handle any exceptions from the data layer.
            try {
                // 3. 'getAllTasks()' returns a 'Flow'. We 'collect' it.
                // This 'collectLatest' block will re-run *every time* the
                // data changes in Firebase/Room. This gives us live, real-time updates.
                taskRepository.getAllTasks().collectLatest { tasks ->

                    // 4. Update our private in-memory cache.
                    allTasks = tasks

                    // 5. Get the 'isLoading' value from the *current* state.
                    // This is 'true' on the first run, 'false' on subsequent
                    // real-time updates.
                    val isFirstLoad = _uiState.value.isLoading

                    // 6. Call our private helper to calculate all
                    //    counts and emit the new state.
                    updateUiWithTasks(
                        tasks = tasks,
                        query = _uiState.value.currentSearchQuery,
                        isLoading = false,
                        isRefreshing = !isFirstLoad
                    )
                }
            } catch (e: Exception) {
                // --- Failure ---
                // If the 'try' block fails (e.g., no internet, permissions error),
                // we catch it and emit an 'Error' state.
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        isRefreshing = false,
                        error = e.message ?: "Failed to load tasks"
                    )
                }
            }
        }
    }

    /**
     * --- 3. New Helper Function ---
     * This private function calculates all counts and updates the UI state.
     * By centralizing this, we ensure our counts are always in sync
     * every time the data reloads.
     */
    private fun updateUiWithTasks(
        tasks: List<Task>,
        query: String,
        isLoading: Boolean,
        isRefreshing: Boolean
    ) {
        // 1. Filter tasks based on the current query
        val filteredTasks = filterTasks(tasks, query)

        // 2. 'update' is the thread-safe way to change the state.
        //    It creates a *new* state object based on the old one.
        _uiState.update { state ->
            state.copy(
                tasks = tasks, // The full list
                filteredTasks = filteredTasks, // The list to be shown
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                error = null, // Clear any previous errors

                // --- Calculate new count values ---
                // We calculate these from the *full* 'tasks' list,
                // not the 'filteredTasks' list.
                totalTaskCount = tasks.size,
                notStartedCount = tasks.count { it.status == TaskStatus.NOT_STARTED.value },
                inProgressCount = tasks.count { it.status == TaskStatus.IN_PROGRESS.value },
                completedCount = tasks.count { it.status == TaskStatus.COMPLETED.value }
            )
        }
    }

    /**
     * This is called by the [BaseSearchFragment] every time the user
     * types in the search bar.
     */
    fun searchTasks(query: String) {
        // This operation is *very fast*. It does not go to the database.
        // It just filters the 'allTasks' list that's already in memory.
        val filtered = filterTasks(allTasks, query)

        _uiState.update { state ->
            state.copy(
                // Update *only* the filtered list and the query.
                filteredTasks = filtered,
                currentSearchQuery = query
            )
        }
        // Note: The total counts (totalTaskCount, etc.) do *not* change,
        // because we are just filtering the view, not the data.
    }

    /**
     * A private helper function to perform the in-memory filtering.
     */
    private fun filterTasks(tasks: List<Task>, query: String): List<Task> {
        // If the query is blank, just return the full list.
        return if (query.isBlank()) {
            tasks
        } else {
            // Otherwise, filter the list.
            // We delegate the logic to the 'matchesQuery' helper
            // function on the 'Task' model itself. This is good, clean design.
            tasks.filter { it.matchesQuery(query) }
        }
    }

    /**
     * --- 4. New Function to toggle the advanced view ---
     * This is a simple UI event handler. It just flips the boolean
     * in the UI state. The Fragment will 'collect' this new state
     * and show/hide the view.
     */
    fun toggleAdvancedView() {
        _uiState.update { it.copy(isAdvancedViewVisible = !it.isAdvancedViewVisible) }
    }

    /**
     * --- 5. Replaces 'toggleTaskDone' ---
     * This is the "business logic" for the checkbox in the adapter.
     * It translates a simple "toggle" action into a specific
     * 'TaskStatus' change (e.g., COMPLETED -> NOT_STARTED).
     */
    suspend fun toggleTaskCompleted(task: Task) {
        // Determine what the *new* status should be.
        val newStatus = if (task.status == TaskStatus.COMPLETED.value) {
            TaskStatus.NOT_STARTED // If "Done", set to "Not Started"
        } else {
            TaskStatus.COMPLETED // If "Not Started" or "In Progress", set to "Done"
        }
        // Call our flexible helper function to do the update.
        updateTaskStatus(task, newStatus)
    }

    /**
     * --- 6. Add a flexible function to update status ---
     * This is a 'suspend' function, so the Fragment must call it
     * from a 'lifecycleScope.launch' block.
     *
     * @param task The task to update.
     * @param newStatus The *enum* value for the new status.
     */
    suspend fun updateTaskStatus(task: Task, newStatus: TaskStatus) {
        try {
            // Create a copy of the task with the new status (as a string)
            // and a new 'updatedAt' timestamp.
            val updatedTask = task.copy(
                status = newStatus.value,
                updatedAt = System.currentTimeMillis()
            )
            // Send this updated task to the repository to be saved.
            taskRepository.updateTask(updatedTask)
        } catch (e: Exception) {
            // If the update fails, update the UI state with an error...
            _uiState.update { state ->
                state.copy(error = e.message ?: "Failed to update task status")
            }
            // ...and "re-throw" the exception so the calling coroutine
            // (in the Fragment) knows that it failed.
            throw e
        }
    }

    /**
     * Exposes the 'insert' function from the repository to the UI.
     * @return The ID of the newly created task, or -1 on failure.
     */
    suspend fun addNewTask(task: Task): Long {
        return try {
            // Safety check: ensure the task has a default status.
            val taskToAdd = if (task.status.isBlank()) {
                task.copy(status = TaskStatus.NOT_STARTED.value)
            } else {
                task
            }
            taskRepository.insertTask(taskToAdd)
        } catch (e: Exception) {
            // If the insert fails, update the UI state with an error.
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to add task"
                )
            }
            -1 // Return -1 to signal failure
        }
    }

    /**
     * Exposes the 'update' function from the repository.
     */
    suspend fun updateTask(task: Task) {
        try {
            // --- 7. (Good Practice) Auto-update 'updatedAt' ---
            // We ensure 'updatedAt' is always set on an update.
            taskRepository.updateTask(task.copy(updatedAt = System.currentTimeMillis()))
        } catch (e: Exception) {
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to update task"
                )
            }
            throw e
        }
    }

    /**
     * Exposes the 'delete' function from the repository.
     */
    suspend fun deleteTask(task: Task) {
        try {
            taskRepository.deleteTask(task)
        } catch (e: Exception) {
            _uiState.update { state ->
                state.copy(
                    error = e.message ?: "Failed to delete task"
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