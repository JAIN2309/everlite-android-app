package com.example.everlite.data.room

import com.example.everlite.data.TaskRepository
import com.example.everlite.data.local.TaskDao
import com.example.everlite.data.local.TaskEntity
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus // <-- 1. Correctly imported for status logic
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * A Room-database-backed implementation of the [TaskRepository].
 *
 * This class handles all data operations for 'Tasks' that interact
 * with the local device database (SQLite via Room).
 *
 * Its most important job is to act as a "translator" between the
 * 'Task' data model (used by the UI/ViewModels) and the
 * 'TaskEntity' (used by the Room database).
 */
// '@Inject constructor()' tells Hilt (our dependency injector) how to create
// this class. Hilt will see that it needs a 'TaskDao' and will
// provide the one we defined in our RoomDatabase/Hilt module.
class RoomTaskRepository @Inject constructor(
    private val dao: TaskDao // The Data Access Object for the tasks table
) : TaskRepository { // Implements the *same* interface as the Firebase one

    // --- Data Mapping Functions ---
    // These private functions are the "translators" that make this
    // repository work. They allow the 'Task' model (used by the app)
    // to be different from the 'TaskEntity' (stored in the database).

    /**
     * A private extension function to convert a [TaskEntity] (from the database)
     * into a [Task] (for the app).
     */
    // --- 2. FIX toModel ---
    private fun TaskEntity.toModel() = Task(
        id = id,
        title = title,
        description = description,

        // --- This is a key translation ---
        // The database stores 'done' as a Boolean (true/false).
        // This logic translates that Boolean into the app's 'TaskStatus' string.
        status = if (done) TaskStatus.COMPLETED.value else TaskStatus.NOT_STARTED.value,

        // The app's 'Task' model has a nullable 'deadline', but the
        // 'TaskEntity' doesn't. We set it to 'null' to satisfy the model.
        deadline = null,

        // This is a default value.
        // If your TaskEntity *does* have createdAt/updatedAt fields,
        // you would map them here (e.g., 'createdAt = this.createdAt')
        createdAt = System.currentTimeMillis(),
        updatedAt = System.currentTimeMillis()
    )

    /**
     * A private extension function to convert a [Task] (from the app)
     * into a [TaskEntity] (to be saved in the database).
     */
    // --- 3. FIX toEntity ---
    private fun Task.toEntity() = TaskEntity(
        id = id,
        title = title,
        description = description,

        // --- This is the reverse translation ---
        // We convert the app's 'status' String (which could be "not_started",
        // "in_progress", or "completed") back into the database's
        // strict 'done' Boolean.
        done = (status == TaskStatus.COMPLETED.value)
    )

    // --- Repository Interface Implementation ---

    /**
     * Gets all tasks from the local Room database.
     *
     * This implementation uses 'flow { ... }' to create a *single-emission* Flow.
     * It calls the 'suspend' function 'dao.getAll()', maps the results,
     * and 'emits' them *once*.
     *
     * (Note: If your 'dao.getAll()' returned a 'Flow', you would use
     * '.map' instead of 'flow { ... }' to get real-time updates.)
     */
    override fun getAllTasks(): Flow<List<Task>> {
        return flow {
            val entities = dao.getAll() // 1. Get all entities (suspend call)
            emit(entities.map { it.toModel() }) // 2. Map to Models and emit the list
        }
    }

    /**
     * Gets a single task by its ID from the Room database.
     * This is a 'suspend' function for a one-shot (non-real-time) operation.
     */
    override suspend fun getTaskById(id: Long): Task? =
    // 1. Get the Entity from the DAO (it's nullable, in case not found)
        // 2. Use the safe-call '?' to only call '.toModel()' if it's not null.
        dao.getById(id)?.toModel()

    /**
     * Searches the Room database for tasks matching the query.
     */
    override suspend fun searchTasks(query: String): List<Task> =
    // 1. The DAO performs the SQL "LIKE" query.
        // 2. We map the resulting list of Entities to a list of Models.
        dao.search(query).map { it.toModel() }

    /**
     * Inserts a new task into the Room database.
     */
    override suspend fun insertTask(task: Task): Long {
        // 1. Convert the app 'Task' model into a 'TaskEntity'.
        // 2. Pass the entity to the DAO to be inserted.
        return dao.insert(task.toEntity())
    }

    /**
     * Updates an existing task in the Room database.
     */
    override suspend fun updateTask(task: Task) {
        // 1. Convert the app 'Task' model into a 'TaskEntity'.
        // 2. Pass the entity to the DAO to be updated.
        dao.update(task.toEntity())
    }

    /**
     * Deletes a task from the Room database using its ID.
     */
    override suspend fun deleteTask(task: Task) {
        // The DAO is designed to delete by ID, so we just pass the ID.
        dao.deleteById(task.id)
    }

    /**
     * Deletes ALL tasks from the Room database.
     * This requires 'dao.deleteAll()' to be implemented in your TaskDao.
     */
    override suspend fun deleteAllTasks() {
        // Implementation depends on DAO having deleteAll method
        // e.g., 'dao.deleteAll()'
    }
}