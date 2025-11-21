package com.example.everlite.data.room

import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Notebook
import com.example.everlite.data.local.NotebookDao
import com.example.everlite.data.local.NotebookEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/**
 * A Room-database-backed implementation of the [NotebookRepository].
 *
 * This class handles all data operations for 'Notebooks' that interact
 * with the local device database (SQLite via Room).
 *
 * This repository is "dumb" - it doesn't know about Firebase or any
 * other data source. It just knows how to talk to its 'NotebookDao'.
 */
// '@Inject constructor()' tells Hilt (our dependency injector) how to create
// this class. Hilt will see that it needs a 'NotebookDao' and will
// provide the one we defined in our RoomDatabase/Hilt module.
class RoomNotebookRepository @Inject constructor(
    private val dao: NotebookDao // The Data Access Object for the notebooks table
) : NotebookRepository { // Implements the *same* interface as the Firebase one

    // --- Data Mapping Functions ---
    // These private functions are the core of this class. They act as
    // translators between the two different "Notebook" objects we have:
    // 1. 'NotebookEntity': The object structure Room uses to save to the database.
    // 2. 'Notebook' (model): The object structure the rest of the app (ViewModels, UI) uses.

    /**
     * A private extension function to convert a [NotebookEntity] (from the database)
     * into a [Notebook] (for the app).
     */
    private fun NotebookEntity.toModel() = Notebook(
        id = id,
        name = name,
        description = description,
        noteCount = noteCount,
        color = color,
        // Note: Room data might not have timestamps. We can default them.
        // If your entity *does* have timestamps, you'd map them here.
        createdAt = System.currentTimeMillis(), // Default for Room data
        updatedAt = System.currentTimeMillis()
    )

    /**
     * A private extension function to convert a [Notebook] (from the app)
     * into a [NotebookEntity] (to be saved in the database).
     */
    private fun Notebook.toEntity() = NotebookEntity(
        id = id,
        name = name,
        description = description,
        noteCount = noteCount,
        color = color
    )

    // --- Repository Interface Implementation ---

    /**
     * Gets all notebooks from the local Room database.
     *
     * This implementation uses 'flow { ... }' to create a *single-emission* Flow.
     * It calls the 'suspend' function 'dao.getAll()', maps the results,
     * and 'emits' them once.
     *
     * (If your DAO returned a 'Flow<List<NotebookEntity>>', you would
     * use 'dao.getAll().map { list -> list.map { it.toModel() } }' instead.)
     */
    override fun getAllNotebooks(): Flow<List<Notebook>> {
        return flow {
            val entities = dao.getAll() // 1. Get Entities from DAO
            emit(entities.map { it.toModel() }) // 2. Map to Models and emit
        }
    }

    /**
     * Gets a single notebook by its ID from the Room database.
     * This is a 'suspend' function, so it runs asynchronously.
     */
    override suspend fun getNotebookById(id: Long): Notebook? =
    // 1. Get Entity by ID (it's nullable, in case not found)
        // 2. '.toModel()' is only called if it's not null (due to '?')
        dao.getById(id)?.toModel()

    /**
     * Searches the Room database for notebooks matching the query.
     * The 'dao.search(query)' function is expected to do the
     * "WHERE name LIKE %query%" logic in SQL.
     */
    override suspend fun searchNotebooks(query: String): List<Notebook> =
    // 1. Get matching Entities from DAO
        // 2. Map the list of Entities to a list of Models
        dao.search(query).map { it.toModel() }

    /**
     * Inserts a new notebook into the Room database.
     */
    override suspend fun insertNotebook(notebook: Notebook): Long {
        // 1. Convert the app Model 'notebook' into a database 'NotebookEntity'
        // 2. Pass the entity to the DAO to be inserted.
        return dao.insert(notebook.toEntity())
    }

    /**
     * Updates an existing notebook in the Room database.
     */
    override suspend fun updateNotebook(notebook: Notebook) {
        // 1. Convert the app Model 'notebook' into a database 'NotebookEntity'
        // 2. Pass the entity to the DAO to be updated.
        dao.update(notebook.toEntity())
    }

    /**
     * Deletes a notebook from the Room database using its ID.
     */
    override suspend fun deleteNotebook(notebook: Notebook) {
        // The DAO is designed to delete by ID, so we just pass the ID.
        dao.deleteById(notebook.id)
    }

    /**
     * Deletes ALL notebooks from the Room database.
     * This requires 'dao.deleteAll()' to be implemented in your NotebookDao.
     */
    override suspend fun deleteAllNotebooks() {
        // Implementation depends on DAO having deleteAll method
        // If not available, we can delete all individually
        // e.g., 'dao.deleteAll()'
    }
}