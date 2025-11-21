package com.example.everlite.data

import com.example.everlite.data.model.Task
import kotlinx.coroutines.flow.Flow

/**
 * Defines a "contract" for a Task data source.
 *
 * This 'interface' is the core of the **Repository Pattern**. It lists
 * all the data operations that the app can perform related to 'Tasks'
 * (e.g., get all, insert, delete).
 *
 * It does *not* know *how* these operations are done. The "how" is defined
 * in the classes that 'implement' this interface, such as:
 * - 'FirebaseTaskRepository' (handles the "how" for Firebase)
 * - 'RoomTaskRepository' (handles the "how" for the local database)
 *
 * The ViewModel will ask for a 'TaskRepository', and Hilt will
 * provide one of these implementations.
 */
interface TaskRepository {

    /**
     * Gets a real-time, observable list of all tasks.
     *
     * This function returns a [Flow]. A 'Flow' is a modern Kotlin feature
     * that "emits" data over time. The UI can "collect" this Flow
     * and will automatically receive a new list of tasks whenever
     * the underlying data (in Firebase or Room) changes.
     *
     * This is perfect for showing a live, up-to-date list.
     */
    fun getAllTasks(): Flow<List<Task>>

    /**
     * Gets a *single* task by its ID.
     *
     * This is a 'suspend' function (not a Flow) because it's a one-shot
     * operation. The UI calls it, it "suspends" (pauses) while fetching
     * the data, and then it returns the 'Task' (or 'null' if not found)
     * just one time.
     */
    suspend fun getTaskById(id: Long): Task?

    /**
     * Performs a one-shot search for tasks matching a query.
     * Like 'getTaskById', this is a 'suspend' function
     * that returns a 'List' once.
     */
    suspend fun searchTasks(query: String): List<Task>

    /**
     * Inserts a new task into the data source.
     *
     * @param task The 'Task' object to be saved.
     * @return The unique ID (Long) of the newly created task.
     */
    suspend fun insertTask(task: Task): Long

    /**
     * Updates an existing task in the data source.
     *
     * @param task The 'Task' object with its updated information.
     */
    suspend fun updateTask(task: Task)

    /**
     * Deletes a specific task from the data source.
     *
     * @param task The 'Task' object to be deleted.
     */
    suspend fun deleteTask(task: Task)

    /**
     * Deletes ALL tasks from the data source.
     * This is a destructive operation.
     */
    suspend fun deleteAllTasks()
}