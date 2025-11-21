package com.example.everlite.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus
import com.example.everlite.data.TaskRepository
import com.example.everlite.utils.PdfManager // ✅ Import
import com.google.firebase.auth.FirebaseAuth // ✅ Import
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import com.example.everlite.R
import java.text.SimpleDateFormat
import java.util.*

@HiltViewModel
class TaskEditorViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val pdfManager: PdfManager, // ✅ Inject PdfManager
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<TaskEditorUiState>(TaskEditorUiState.Loading)
    val uiState: StateFlow<TaskEditorUiState> = _uiState.asStateFlow()

    private var currentTask: Task? = null

    // ... (loadTask, createNewTask, saveTask, deleteTask remain exactly the same) ...
    fun loadTask(taskId: Long) {
        viewModelScope.launch {
            _uiState.value = TaskEditorUiState.Loading
            try {
                val task = taskRepository.getTaskById(taskId)
                currentTask = task
                if (task != null) {
                    _uiState.value = TaskEditorUiState.Loaded(
                        id = task.id,
                        title = task.title,
                        description = task.description,
                        status = task.status,
                        deadline = task.deadline,
                        createdAt = task.createdAt,
                        updatedAt = task.updatedAt,
                        isNewTask = false
                    )
                } else {
                    _uiState.value = TaskEditorUiState.Error("Task not found")
                }
            } catch (e: Exception) {
                _uiState.value = TaskEditorUiState.Error(e.message ?: "Failed to load task")
            }
        }
    }

    fun createNewTask() {
        currentTask = null
        _uiState.value = TaskEditorUiState.Loaded(
            id = 0, title = "", description = "", status = TaskStatus.NOT_STARTED.value,
            deadline = null, createdAt = null, updatedAt = null, isNewTask = true
        )
    }

    suspend fun saveTask(title: String, description: String, status: String, deadline: Long?): Boolean {
        return try {
            val now = System.currentTimeMillis()
            val task = currentTask?.copy(
                title = title, description = description, status = status, deadline = deadline, updatedAt = now
            ) ?: Task(title = title, description = description, status = status, deadline = deadline)

            if (currentTask == null) taskRepository.insertTask(task) else taskRepository.updateTask(task)
            _uiState.value = TaskEditorUiState.Saved("Task saved successfully")
            true
        } catch (e: Exception) {
            _uiState.value = TaskEditorUiState.Error("Failed to save task")
            false
        }
    }

    suspend fun deleteTask(): Boolean {
        return try {
            currentTask?.let { taskRepository.deleteTask(it) }
            _uiState.value = TaskEditorUiState.Deleted("Task deleted")
            true
        } catch (e: Exception) {
            _uiState.value = TaskEditorUiState.Error("Failed to delete task")
            false
        }
    }

    /**
     * 📄 Download Task PDF
     */
    fun downloadTaskAsPdf(title: String, description: String, status: String, deadline: Long?) {
        viewModelScope.launch {
            try {
                // 1. Construct Filename
                val user = FirebaseAuth.getInstance().currentUser
                val safeUserName = (user?.displayName ?: "User").replace(" ", "_")
                val safeTitle = if (title.isBlank()) "Untitled_Task" else title.replace(" ", "_")
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${safeUserName}_${safeTitle}_${timestamp}.pdf"

                // 2. Format Content nicely
                val deadlineText = if (deadline != null) {
                    SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(deadline))
                } else "No Deadline"

                val statusText = TaskStatus.fromValue(status).displayName

                val pdfContent = """
                    Status: $statusText
                    Deadline: $deadlineText
                    
                    Description:
                    $description
                """.trimIndent()

                // 3. Generate
                val success = pdfManager.createAndSavePdf(fileName, title, pdfContent,"Tasks Report")

                // 4. Update UI
                if (success) {
                    _uiState.value = TaskEditorUiState.PdfExported("📄 Task saved to Downloads: $fileName")
                } else {
                    _uiState.value = TaskEditorUiState.Error("Failed to generate PDF")
                }
            } catch (e: Exception) {
                _uiState.value = TaskEditorUiState.Error("Export Error: ${e.message}")
            }
        }
    }
}

// ✅ Update UI State
sealed class TaskEditorUiState {
    object Loading : TaskEditorUiState()
    data class Loaded(
        val id: Long, val title: String, val description: String, val status: String?,
        val deadline: Long?, val createdAt: Long?, val updatedAt: Long?, val isNewTask: Boolean
    ) : TaskEditorUiState()
    data class Saved(val message: String) : TaskEditorUiState()
    data class Deleted(val message: String) : TaskEditorUiState()
    data class Error(val message: String) : TaskEditorUiState()

    // New State
    data class PdfExported(val message: String) : TaskEditorUiState()
}