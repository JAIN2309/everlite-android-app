package com.example.everlite.data.room

import com.example.everlite.data.NoteRepository
import com.example.everlite.data.local.NoteDao
import com.example.everlite.data.local.NoteEntity
import com.example.everlite.data.model.Note
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A Room-database-backed implementation of the [NoteRepository].
 *
 * This class handles all data operations for 'Notes' that interact
 * with the local device database (SQLite via Room). It's the "local"
 * counterpart to 'FirebaseNoteRepository'.
 */
// '@Singleton' tells Hilt to create only ONE instance of this repository
// for the entire app. This is vital for managing data consistency.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will see that it needs a 'NoteDao' and will
// provide the one we defined in our RoomDatabase/Hilt module.
class RoomNoteRepository @Inject constructor(
    private val dao: NoteDao // The Data Access Object for the notes table
) : NoteRepository { // Implements the 'NoteRepository' interface

    // --- Data Mapping Functions ---
    // These private functions are translators between the app's "Model"
    // (the 'Note' data class) and the database's "Entity"
    // (the 'NoteEntity' data class). This is a crucial pattern for
    // decoupling your database structure from your UI's data structure.

    /**
     * A private extension function to convert a [NoteEntity] (from the database)
     * into a [Note] (for the app).
     */
    private fun NoteEntity.toModel() = Note(
        id = id,
        title = title,
        content = content,
        createdAt = createdAt,
        updatedAt = updatedAt,
        // This repository implementation has a business rule:
        // "Room notes do not support notebook relationships."
        // This is where that rule is enforced.
        notebookId = null
    )

    /**
     * A private extension function to convert a [Note] (from the app)
     * into a [NoteEntity] (to be saved in the database).
     */
    private fun Note.toEntity() = NoteEntity(
        id = id,
        title = title,
        content = content,
        createdAt = createdAt,
        updatedAt = updatedAt,
        // The 'Note' model doesn't have 'isPinned' or 'color',
        // so we provide safe default values when creating the
        // database entity.
        isPinned = false, // Default value for Room compatibility
        color = null // Default value for Room compatibility
    )

    // --- Repository Interface Implementation ---

    /**
     * Gets a *real-time, observable* list of all notes.
     *
     * This is the ideal way to use Room.
     * 1. 'dao.observeAll()' returns a 'Flow<List<NoteEntity>>'. This Flow
     * will automatically emit a new list whenever the 'note_table' changes.
     * 2. 'map { ... }' is a Flow operator. It intercepts the list of 'NoteEntity'
     * and transforms it into a 'List<Note>' (our app model).
     *
     * The ViewModel can 'collect' this Flow and get effortless, automatic
     * UI updates.
     */
    override fun getAllNotes(): Flow<List<Note>> =
        dao.observeAll().map { list -> list.map { it.toModel() } }

    /**
     * Gets a single note by its ID from the Room database.
     * This is a 'suspend' function for a one-shot operation.
     */
    override suspend fun getNoteById(id: Long): Note? =
        dao.getById(id)?.toModel() // 1. Get Entity, 2. Convert to Model (if not null)

    /**
     * Searches the Room database for notes matching the query.
     */
    override suspend fun searchNotes(query: String): List<Note> =
    // This repository adds the '%' SQL wildcards. This is good design,
        // as the ViewModel doesn't need to know SQL.
        dao.search("%$query%").map { it.toModel() }

    /**
     * Inserts a new note into the Room database.
     * This logic is robust: it sets the timestamps itself.
     */
    override suspend fun insertNote(note: Note): Long {
        val now = System.currentTimeMillis()
        // 1. Convert to an entity
        // 2. 'copy()' the entity to set the *repository's* timestamps,
        //    ensuring 'createdAt' and 'updatedAt' are correct.
        val entity = note.toEntity().copy(
            createdAt = now,
            updatedAt = now
        )
        // 3. Insert the new entity and return its generated ID.
        return dao.insert(entity)
    }

    /**
     * Updates an existing note in the Room database.
     *
     * This is a very safe and robust update pattern. Instead of
     * just overwriting the whole object, it fetches the existing
     * object and merges the changes.
     */
    override suspend fun updateNote(note: Note) {
        // 1. Get the *current* entity from the database.
        //    '?: return' means "if 'getById' is null, stop this function."
        val existing = dao.getById(note.id) ?: return

        // 2. Create an 'updated' entity by 'copy'-ing the 'existing' one.
        //    This preserves all the original fields (like 'createdAt', 'isPinned').
        //    We then *only* overwrite the fields that can change from the UI.
        val updated = existing.copy(
            title = note.title,
            content = note.content,
            updatedAt = System.currentTimeMillis() // Set a new 'updatedAt' timestamp
        )

        // 3. Save the fully merged, updated entity.
        dao.update(updated)
    }

    /**
     * Deletes a note from the Room database using its ID.
     */
    override suspend fun deleteNote(note: Note) {
        dao.deleteById(note.id)
    }

    /**
     * Deletes ALL notes from the Room database.
     * This requires 'dao.deleteAll()' to be implemented in your NoteDao.
     */
    override suspend fun deleteAllNotes() {
        dao.deleteAll()
    }
}