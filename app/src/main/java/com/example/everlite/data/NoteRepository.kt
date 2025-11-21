package com.example.everlite.data

import com.example.everlite.data.model.Note
import kotlinx.coroutines.flow.Flow

/**
 * Defines a "contract" for a Note data source.
 *
 * This 'interface' is the core of the **Repository Pattern**. It lists
 * all the data operations that the app can perform related to 'Notes'
 * (e.g., get all, insert, delete).
 *
 * It does *not* know *how* these operations are done. The "how" is defined
 * in the classes that 'implement' this interface, such as:
 * - 'FirebaseNoteRepository' (handles the "how" for Firebase)
 * - 'RoomNoteRepository' (handles the "how" for the local database)
 *
 * The ViewModel will ask for a 'NoteRepository', and Hilt will
 * provide one of these implementations.
 */
interface NoteRepository {

    /**
     * Gets a real-time, observable list of all notes.
     *
     * This function returns a [Flow]. A 'Flow' is a modern Kotlin feature
     * that "emits" data over time. The UI can "collect" this Flow
     * and will automatically receive a new list of notes whenever
     * the underlying data (in Firebase or Room) changes.
     *
     * This is perfect for showing a live, up-to-date list.
     */
    fun getAllNotes(): Flow<List<Note>>

    /**
     * Gets a *single* note by its ID.
     *
     * This is a 'suspend' function (not a Flow) because it's a one-shot
     * operation. The UI calls it, it "suspends" (pauses) while fetching
     * the data, and then it returns the 'Note' (or 'null' if not found)
     * just one time.
     */
    suspend fun getNoteById(id: Long): Note?

    /**
     * Performs a one-shot search for notes matching a query.
     * Like 'getNoteById', this is a 'suspend' function
     * that returns a 'List' once.
     */
    suspend fun searchNotes(query: String): List<Note>

    /**
     * Inserts a new note into the data source.
     *
     * @param note The 'Note' object to be saved.
     * @return The unique ID (Long) of the newly created note.
     */
    suspend fun insertNote(note: Note): Long

    /**
     * Updates an existing note in the data source.
     *
     * @param note The 'Note' object with its updated information.
     */
    suspend fun updateNote(note: Note)

    /**
     * Deletes a specific note from the data source.
     *
     * @param note The 'Note' object to be deleted.
     */
    suspend fun deleteNote(note: Note)

    /**
     * Deletes ALL notes from the data source.
     * This is a destructive operation.
     */
    suspend fun deleteAllNotes()
}

// Comment: "InMemoryNoteRepository moved to separate file - this class is no longer used"
// This is a good architectural decision. The 'Firebase' and 'Room' repositories
// are more robust.

// Comment: "All repositories now use Firebase implementation as default"
// This is clear. Hilt will be configured to provide the Firebase
// implementation whenever a 'NoteRepository' is requested.