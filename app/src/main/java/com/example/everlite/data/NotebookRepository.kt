package com.example.everlite.data

import com.example.everlite.data.model.Notebook
import kotlinx.coroutines.flow.Flow

/**
 * Defines a "contract" for a Notebook data source.
 *
 * This 'interface' is the core of the **Repository Pattern**. It lists
 * all the data operations that the app can perform related to 'Notebooks'
 * (e.g., get all, insert, delete).
 *
 * It does *not* know *how* these operations are done. The "how" is defined
 * in the classes that 'implement' this interface, such as:
 * - 'FirebaseNotebookRepository' (handles the "how" for Firebase)
 * - 'RoomNotebookRepository' (handles the "how" for the local database)
 *
 * The ViewModel will ask for a 'NotebookRepository', and Hilt will
 * provide one of these implementations.
 */
interface NotebookRepository {

    /**
     * Gets a real-time, observable list of all notebooks.
     *
     * This function returns a [Flow]. A 'Flow' is a modern Kotlin feature
     * that "emits" data over time. The UI can "collect" this Flow
     * and will automatically receive a new list of notebooks whenever
     * the underlying data (in Firebase or Room) changes.
     *
     * This is perfect for showing a live, up-to-date list.
     */
    fun getAllNotebooks(): Flow<List<Notebook>>

    /**
     * Gets a *single* notebook by its ID.
     *
     * This is a 'suspend' function (not a Flow) because it's a one-shot
     * operation. The UI calls it, it "suspends" (pauses) while fetching
     * the data, and then it returns the 'Notebook' (or 'null' if not found)
     * just one time.
     */
    suspend fun getNotebookById(id: Long): Notebook?

    /**
     * Performs a one-shot search for notebooks matching a query.
     * Like 'getNotebookById', this is a 'suspend' function
     * that returns a 'List' once.
     */
    suspend fun searchNotebooks(query: String): List<Notebook>

    /**
     * Inserts a new notebook into the data source.
     *
     * @param notebook The 'Notebook' object to be saved.
     * @return The unique ID (Long) of the newly created notebook.
     */
    suspend fun insertNotebook(notebook: Notebook): Long

    /**
     * Updates an existing notebook in the data source.
     *
     * @param notebook The 'Notebook' object with its updated information.
     */
    suspend fun updateNotebook(notebook: Notebook)

    /**
     * Deletes a specific notebook from the data source.
     *
     * @param notebook The 'Notebook' object to be deleted.
     */
    suspend fun deleteNotebook(notebook: Notebook)

    /**
     * Deletes ALL notebooks from the data source.
     * This is a destructive operation.
     */
    suspend fun deleteAllNotebooks()
}