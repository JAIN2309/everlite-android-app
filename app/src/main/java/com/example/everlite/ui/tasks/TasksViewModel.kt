package com.example.everlite.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.everlite.data.TaskRepository
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus
import com.example.everlite.utils.PdfManager // ✅ Import
import com.google.firebase.auth.FirebaseAuth // ✅ Import
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

// ✅ Update UiState to include successMessage
data class TasksUiState(
    val tasks: List<Task> = emptyList(),
    val filteredTasks: List<Task> = emptyList(),
    val currentSearchQuery: String = "",
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val error: String? = null,
    val successMessage: String? = null, // New field for PDF success

    val isAdvancedViewVisible: Boolean = false,
    val totalTaskCount: Int = 0,
    val notStartedCount: Int = 0,
    val inProgressCount: Int = 0,
    val completedCount: Int = 0
)

@HiltViewModel
class TasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val pdfManager: PdfManager // ✅ Inject PdfManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(TasksUiState())
    val uiState: StateFlow<TasksUiState> = _uiState.asStateFlow()

    private var allTasks = emptyList<Task>()

    init {
        loadAllTasks()
    }

    // ... (Keep existing loadAllTasks, updateUiWithTasks, searchTasks, filterTasks, toggleAdvancedView, toggleTaskCompleted, updateTaskStatus) ...

    private fun loadAllTasks() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                taskRepository.getAllTasks().collectLatest { tasks ->
                    allTasks = tasks
                    val isFirstLoad = _uiState.value.isLoading
                    updateUiWithTasks(tasks, _uiState.value.currentSearchQuery, false, !isFirstLoad)
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isLoading = false, error = e.message) }
            }
        }
    }

    private fun updateUiWithTasks(tasks: List<Task>, query: String, isLoading: Boolean, isRefreshing: Boolean) {
        val filteredTasks = filterTasks(tasks, query)
        _uiState.update { state ->
            state.copy(
                tasks = tasks,
                filteredTasks = filteredTasks,
                isLoading = isLoading,
                isRefreshing = isRefreshing,
                error = null,
                totalTaskCount = tasks.size,
                notStartedCount = tasks.count { it.status == TaskStatus.NOT_STARTED.value },
                inProgressCount = tasks.count { it.status == TaskStatus.IN_PROGRESS.value },
                completedCount = tasks.count { it.status == TaskStatus.COMPLETED.value }
            )
        }
    }

    fun searchTasks(query: String) {
        val filtered = filterTasks(allTasks, query)
        _uiState.update { it.copy(filteredTasks = filtered, currentSearchQuery = query) }
    }

    private fun filterTasks(tasks: List<Task>, query: String): List<Task> {
        if (query.isBlank()) return tasks
        val lowercaseQuery = query.lowercase()
        return tasks.filter { it.matchesQuery(query) }
    }

    fun toggleAdvancedView() {
        _uiState.update { it.copy(isAdvancedViewVisible = !it.isAdvancedViewVisible) }
    }

    suspend fun toggleTaskCompleted(task: Task) {
        val newStatus = if (task.status == TaskStatus.COMPLETED.value) TaskStatus.NOT_STARTED else TaskStatus.COMPLETED
        updateTaskStatus(task, newStatus)
    }

    suspend fun updateTaskStatus(task: Task, newStatus: TaskStatus) {
        try {
            taskRepository.updateTask(task.copy(status = newStatus.value, updatedAt = System.currentTimeMillis()))
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.message) }
        }
    }

    suspend fun deleteTask(task: Task) {
        try {
            taskRepository.deleteTask(task)
        } catch (e: Exception) {
            _uiState.update { it.copy(error = e.message) }
        }
    }

    // ✅ NEW FUNCTION: Download PDF
    fun downloadTaskPdf(task: Task) {
        viewModelScope.launch {
            try {
                // 1. Filename Logic
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")
                val safeTitle = if (task.title.isBlank()) "Untitled_Task" else task.title.replace(" ", "_")
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                // 2. Format Content
                val statusText = TaskStatus.fromValue(task.status).displayName
                val deadlineText = if (task.deadline != null) {
                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(task.deadline!!))
                } else "No Deadline"

                val pdfContent = """
                    Status: $statusText
                    Deadline: $deadlineText
                    
                    Description:
                    ${task.description}
                """.trimIndent()

                // 3. Generate
                val success = pdfManager.createAndSavePdf(fileName, task.title, pdfContent,"Tasks Report")

                // 4. Update UI
                if (success) {
                    _uiState.update { it.copy(successMessage = "📄 PDF saved: $fileName") }
                } else {
                    _uiState.update { it.copy(error = "Failed to generate PDF") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Export Error: ${e.message}") }
            }
        }
    }

    fun clearSuccessMessage() {
        _uiState.update { it.copy(successMessage = null) }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }
}