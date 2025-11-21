package com.example.everlite.data.firebase

import com.example.everlite.data.NoteRepository
import com.example.everlite.data.model.Note
import android.util.Log
import com.example.everlite.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.ktx.getValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton
import com.example.everlite.notify.EmailNotifier

/**
 * A Firebase-backed implementation of the [NoteRepository].
 *
 * This class is the single source of truth for all "Note" data. It
 * handles all CRUD (Create, Read, Update, Delete) operations with Firebase
 * for the 'notes' path.
 */
// '@Singleton' tells Hilt to create only ONE instance of this repository
// for the entire app. This ensures all parts of the app share the same data source.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will automatically provide the 'firebaseManager' and 'emailNotifier'.
class FirebaseNoteRepository @Inject constructor(
    private val firebaseManager: FirebaseManager, // Our configured Firebase instance
    private val emailNotifier: EmailNotifier   // Our custom email service
) : NoteRepository { // Implements the 'NoteRepository' interface

    // A private, "read-only" (val) instance of the Firebase Auth service.
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * A private helper function to get the correct Firebase Database path.
     * This ensures all data is saved under the *currently logged-in user*.
     *
     * Path: /users/{USER_ID}/notes
     */
    private fun userNotesRef() =
        // Get the database from our injected FirebaseManager
        firebaseManager.database
            // Start at the 'users' root
            .getReference("users")
            // Get the specific node for the current user's ID
            .child(FirebaseAuth.getInstance().currentUser?.uid ?: error("User not signed in"))
            // Get the 'notes' node under that user
            .child("notes")
            // '.also' is a Kotlin function to perform an extra action.
            // Here, we're enabling 'keepSynced'.
            .also { ref ->
                try {
                    // This tells Firebase to *always* keep this data
                    // synced, even in the background. Great for offline mode!
                    ref.keepSynced(true)
                } catch (e: Exception) {
                    // This can fail if offline persistence is not enabled,
                    // but we just log a warning and continue.
                    Log.w("FirebaseNoteRepo", "Failed to enable keepSynced", e)
                }
            }

    // An 'init' block runs once when the class is first created.
    init {
        // You could add one-time setup logic here if needed.
    }

    /**
     * Gets a real-time list of all notes for the current user.
     *
     * This uses a [callbackFlow], which is the modern, coroutine-safe
     * way to wrap a "listener" (like Firebase's 'addValueEventListener')
     * into a Kotlin [Flow].
     */
    override fun getAllNotes(): Flow<List<Note>> = callbackFlow {
        // Safety check: If no user is logged in, send an empty list and close the flow.
        val currentUser = FirebaseAuth.getInstance().currentUser
        if (currentUser == null) {
            trySend(emptyList()) // Send an empty list
            close() // Close the flow
            return@callbackFlow // Exit the function
        }

        // This is the Firebase listener. It will be triggered once immediately
        // and then *again* every time the data changes on the server.
        val listener = object : ValueEventListener {
            // This function is the heart of the real-time update.
            override fun onDataChange(snapshot: DataSnapshot) {
                val startTime = System.currentTimeMillis()

                // 'snapshot.children' is the list of all items under '/notes'
                val notes = snapshot.children
                    .mapNotNull {
                        // '.mapNotNull' attempts to parse each item,
                        // and automatically filters out any 'null' results.
                        try {
                            // '.getValue(Note::class.java)' is the magic
                            // that auto-parses the JSON into our 'Note' data class.
                            it.getValue(Note::class.java)
                        } catch (e: Exception) {
                            // If a note is malformed or changes structure,
                            // we log the error but don't crash the app.
                            Log.w("FirebaseNoteRepo", "Failed to parse note: ${it.key}", e)
                            null // This item will be filtered out
                        }
                    }
                    // Sort the list, with the most recently updated/created at the top.
                    .sortedByDescending {
                        maxOf(it.updatedAt, it.createdAt)
                    }

                // Log how long it took to load (helpful for debugging performance)
                val loadTime = System.currentTimeMillis() - startTime
                Log.d("FirebaseNoteRepo", "Loaded ${notes.size} notes in ${loadTime}ms")

                // 'trySend' is the 'callbackFlow' way of emitting the new list
                // to any ViewModels that are 'collecting' this Flow.
                val success = trySend(notes).isSuccess
                Log.d("FirebaseNoteRepo", "Emitted notes to flow: success=$success")
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle errors
                if (error.code == DatabaseError.PERMISSION_DENIED && FirebaseAuth.getInstance().currentUser == null) {
                    // This is a normal event: the user signed out.
                    Log.d("FirebaseNoteRepo", "Listener cancelled due to sign-out; closing")
                    close()
                } else {
                    // An actual error occurred.
                    Log.e("FirebaseNoteRepo", "Firebase listener cancelled", error.toException())
                    close(error.toException())
                }
            }
        }

        // 1. Get the reference to the user's notes
        Log.d("FirebaseNoteRepo", "Adding Firebase listener for notes")
        val ref = userNotesRef()
        // 2. Attach the listener to start receiving updates.
        ref.addValueEventListener(listener)

        // This is the *most important* part of 'callbackFlow'.
        // This block is executed when the Flow is 'closed' (e..g, ViewModel is cleared).
        // It's our chance to clean up and prevent memory leaks.
        awaitClose {
            Log.d("FirebaseNoteRepo", "Closing Notes listener")
            // 3. Remove the listener from Firebase to stop updates.
            ref.removeEventListener(listener)
        }
    }

    /**
     * Gets a *single* note by its ID.
     * This is a 'suspend' function, meaning it will 'await' the result
     * from Firebase without blocking the main thread.
     */
    override suspend fun getNoteById(id: Long): Note? {
        return try {
            // '.get()' performs a one-time fetch from Firebase.
            // '.await()' pauses the function until the data is returned.
            val snapshot = userNotesRef().child(id.toString()).get().await()
            snapshot.getValue(Note::class.java)
        } catch (e: Exception) {
            null // Return null if not found or error
        }
    }

    /**
     * Performs a *client-side* search of all notes.
     * It fetches the entire list and then filters it in the app.
     */
    override suspend fun searchNotes(query: String): List<Note> {
        val snapshot = userNotesRef().get().await()
        return snapshot.children.mapNotNull { it.getValue(Note::class.java) }
            .filter { note ->
                // A simple 'contains' search on title and content
                note.title.contains(query, ignoreCase = true) ||
                        note.content.contains(query, ignoreCase = true)
            }
    }

    /**
     * Inserts a new note into the database.
     * Uses 'System.currentTimeMillis()' as a simple, unique ID.
     */
    override suspend fun insertNote(note: Note): Long {
        // Create a copy of the note with a new ID.
        // We trust the timestamps ('createdAt', 'updatedAt') from the 'note' object.
        val newNote = note.copy(id = System.currentTimeMillis())

        // Set the value in Firebase, using the ID as the key.
        // '.await()' ensures this function doesn't return until
        // the data is successfully saved on the server.
        userNotesRef().child(newNote.id.toString()).setValue(newNote).await()

        // --- Send Email Notification ---
        val details = "Title: ${newNote.title}\nContent: ${newNote.content}\nNotebook: ${newNote.notebookId}\nCreated: ${newNote.createdAt}\nUpdated: ${newNote.updatedAt}"
        // 'try/catch' so if email fails, the app doesn't crash.
        try { emailNotifier.notifyCreate("Note", details) } catch (_: Exception) {}

        return newNote.id // Return the new ID
    }

    /**
     * Updates an existing note in the database.
     * The incoming 'note' object is assumed to have all the new data.
     */
    override suspend fun updateNote(note: Note) {
        val ref = userNotesRef().child(note.id.toString())

        // Get the old version first (for the email notification)
        val old = try { ref.get().await().getValue(Note::class.java) } catch (_: Exception) { null }

        // Save the updated note.
        // (Note: Your 'insert' sets a new ID, but 'update' re-uses the existing ID)
        ref.setValue(note).await()

        // --- Send Email Notification ---
        val oldDetails = old?.let { "Title: ${it.title}\nContent: ${it.content}\nNotebook: ${it.notebookId}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "(none)"
        val newDetails = "Title: ${note.title}\nContent: ${note.content}\nNotebook: ${note.notebookId}\nCreated: ${note.createdAt}\nUpdated: ${note.updatedAt}"
        try { emailNotifier.notifyUpdate("Note", oldDetails, newDetails) } catch (_: Exception) {}
    }

    /**
     * Deletes a note from the database.
     */
    override suspend fun deleteNote(note: Note) {
        val ref = userNotesRef().child(note.id.toString())

        // Get the existing data for the email notification
        val existing = try { ref.get().await().getValue(Note::class.java) } catch (_: Exception) { null }

        // Remove the value from Firebase.
        ref.removeValue().await()

        // --- Send Email Notification ---
        val details = existing?.let { "Title: ${it.title}\nContent: ${it.content}\nNotebook: ${it.notebookId}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "id=${note.id}"
        try { emailNotifier.notifyDelete("Note", details) } catch (_: Exception) {}
    }

    /**
     * Deletes ALL notes for the current user.
     * A very destructive operation!
     */
    override suspend fun deleteAllNotes() {
        // Call 'removeValue()' on the *parent* 'notes' node.
        userNotesRef().removeValue().await()
        try { emailNotifier.notifyDelete("Note", "All notes deleted") } catch (_: Exception) {}
    }
}