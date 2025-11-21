package com.example.everlite.data

import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

class InMemoryTaskRepository @Inject constructor(): TaskRepository {
    private val tasks = linkedMapOf<Long, Task>()
    private var nextId = 1L

    init {
        // Seed some tasks
        if (tasks.isEmpty()) {
            addInitial(1, "Wireframe the UI", "Design the main UI screens and navigation flow")
            addInitial(2, "Create navigation graph", "Set up the navigation component with all destinations", done = true)
            addInitial(3, "Implement adapters", "Create RecyclerView adapters for all list views")
        }
    }

    private fun addInitial(id: Long, title: String, description: String, done: Boolean = false) {
        val status = if (done) TaskStatus.COMPLETED.value else TaskStatus.NOT_STARTED.value

        // --- THIS IS THE FIX ---
        // Removed the 'done = done' parameter, as it no longer exists
        tasks[id] = Task(
            id = id,
            title = title,
            description = description,
            status = status
            // deadline = null, // You could add these other fields if you wanted
            // createdAt = System.currentTimeMillis(),
            // updatedAt = System.currentTimeMillis()
        )
        // --- END OF FIX ---

        if (id >= nextId) nextId = id + 1
    }

    override fun getAllTasks(): Flow<List<Task>> = flow {
        emit(tasks.values.toList())
    }

    override suspend fun getTaskById(id: Long): Task? = tasks[id]

    override suspend fun searchTasks(query: String): List<Task> =
        tasks.values.filter { it.matchesQuery(query) }

    override suspend fun insertTask(task: Task): Long {
        val newTask = task.copy(id = nextId++)
        tasks[newTask.id] = newTask
        return newTask.id
    }

    override suspend fun updateTask(task: Task) {
        tasks[task.id] = task
    }

    override suspend fun deleteTask(task: Task) {
        tasks.remove(task.id)
    }

    override suspend fun deleteAllTasks() {
        tasks.clear()
    }
}