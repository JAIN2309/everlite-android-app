package com.example.everlite.data.firebase

import com.example.everlite.data.NotebookRepository
import com.example.everlite.data.model.Notebook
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
 * A Firebase-backed implementation of the [NotebookRepository].
 *
 * This class is the single source of truth for all "Notebook" data. It
 * handles fetching from, saving to, and deleting from Firebase Realtime Database.
 */
// '@Singleton' tells Hilt to create only ONE instance of this repository
// for the entire app. This is vital for managing data consistency.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will automatically provide the 'firebaseManager' and 'emailNotifier'.
class FirebaseNotebookRepository @Inject constructor(
    private val firebaseManager: FirebaseManager, // Our configured Firebase instance
    private val emailNotifier: EmailNotifier   // Our custom email service
) : NotebookRepository { // Implements the 'NotebookRepository' interface

    // A private, "read-only" (val) instance of the Firebase Auth service.
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * A private helper function to get the correct Firebase Database path.
     * This ensures all data is saved under the *currently logged-in user*.
     *
     * Path: /users/{USER_ID}/notebooks
     */
    private fun userNotebooksRef() =
        // Get the database from our injected FirebaseManager
        firebaseManager.database
            // Start at the 'users' root
            .getReference("users")
            // Get the specific node for the current user's ID
            .child(FirebaseAuth.getInstance().currentUser?.uid ?: error("User not signed in"))
            // Get the 'notebooks' node under that user
            .child("notebooks")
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
                    Log.w("FirebaseNotebookRepo", "Failed to enable keepSynced", e)
                }
            }

    // An 'init' block runs once when the class is first created.
    init {
        // You could add one-time setup logic here if needed.
    }

    /**
     * Gets a real-time list of all notebooks for the current user.
     *
     * This uses a [callbackFlow], which is the modern, coroutine-safe
     * way to wrap a "listener" (like Firebase's 'addValueEventListener')
     * into a Kotlin [Flow].
     */
    override fun getAllNotebooks(): Flow<List<Notebook>> = callbackFlow {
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

                // 'snapshot.children' is the list of all items under '/notebooks'
                val notebooks = snapshot.children
                    .mapNotNull {
                        // '.mapNotNull' attempts to parse each item,
                        // and automatically filters out any 'null' results.
                        try {
                            // '.getValue(Notebook::class.java)' is the magic
                            // that auto-parses the JSON into our 'Notebook' data class.
                            it.getValue(Notebook::class.java)
                        } catch (e: Exception) {
                            // If a notebook is malformed or changes structure,
                            // we log the error but don't crash the app.
                            Log.w("FirebaseNotebookRepo", "Failed to parse notebook: ${it.key}", e)
                            null // This item will be filtered out
                        }
                    }
                    // Sort the list, with the most recently updated/created at the top.
                    .sortedByDescending {
                        maxOf(it.updatedAt, it.createdAt)
                    }

                // Log how long it took to load (helpful for debugging performance)
                val loadTime = System.currentTimeMillis() - startTime
                if (BuildConfig.DEBUG) {
                    Log.d("FirebaseNotebookRepo", "Loaded ${notebooks.size} notebooks in ${loadTime}ms")
                }

                // 'trySend' is the 'callbackFlow' way of emitting the new list
                // to any ViewModels that are 'collecting' this Flow.
                trySend(notebooks).isSuccess
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle errors
                if (error.code == DatabaseError.PERMISSION_DENIED && FirebaseAuth.getInstance().currentUser == null) {
                    // This is a normal event: the user signed out.
                    Log.d("FirebaseNotebookRepo", "Listener cancelled due to sign-out; closing")
                    close()
                } else {
                    // An actual error occurred.
                    Log.e("FirebaseNotebookRepo", "Firebase listener cancelled", error.toException())
                    close(error.toException())
                }
            }
        }

        // 1. Get the reference to the user's notebooks
        val ref = userNotebooksRef()
        // 2. Attach the listener to start receiving updates.
        ref.addValueEventListener(listener)

        // This is the *most important* part of 'callbackFlow'.
        // This block is executed when the Flow is 'closed' (e.g., ViewModel is cleared).
        // It's our chance to clean up and prevent memory leaks.
        awaitClose {
            Log.d("FirebaseNotebookRepo", "Closing Notebooks listener")
            // 3. Remove the listener from Firebase to stop updates.
            ref.removeEventListener(listener)
        }
    }

    /**
     * Gets a *single* notebook by its ID.
     * This is a 'suspend' function, meaning it will 'await' the result
     * from Firebase without blocking the main thread.
     */
    override suspend fun getNotebookById(id: Long): Notebook? {
        return try {
            // '.get()' performs a one-time fetch from Firebase.
            // '.await()' pauses the function until the data is returned.
            val snapshot = userNotebooksRef().child(id.toString()).get().await()
            snapshot.getValue(Notebook::class.java)
        } catch (e: Exception) {
            null // Return null if not found or error
        }
    }

    /**
     * Performs a *client-side* search of all notebooks.
     * It fetches the entire list and then filters it in the app.
     * (Note: For very large datasets, you would use a Firebase Query instead).
     */
    override suspend fun searchNotebooks(query: String): List<Notebook> {
        val snapshot = userNotebooksRef().get().await()
        return snapshot.children.mapNotNull { it.getValue(Notebook::class.java) }
            .filter { notebook ->
                // A simple 'contains' search on name and description
                notebook.name.contains(query, ignoreCase = true) ||
                        notebook.description.contains(query, ignoreCase = true)
            }
    }

    /**
     * Inserts a new notebook into the database.
     * Uses 'System.currentTimeMillis()' as a simple, unique ID.
     */
    override suspend fun insertNotebook(notebook: Notebook): Long {
        // Create a copy of the notebook with a new ID and timestamps.
        val newNotebook = notebook.copy(
            id = System.currentTimeMillis(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        // Set the value in Firebase, using the ID as the key.
        // '.await()' ensures this function doesn't return until
        // the data is successfully saved on the server.
        userNotebooksRef().child(newNotebook.id.toString()).setValue(newNotebook).await()

        // --- Send Email Notification ---
        val details = "Name: ${newNotebook.name}\nDescription: ${newNotebook.description}\nColor: ${newNotebook.color}\nNoteCount: ${newNotebook.noteCount}\nCreated: ${newNotebook.createdAt}\nUpdated: ${newNotebook.updatedAt}"
        // 'try/catch' so if email fails, the app doesn't crash.
        try { emailNotifier.notifyCreate("Notebook", details) } catch (_: Exception) {}

        return newNotebook.id // Return the new ID
    }

    /**
     * Updates an existing notebook in the database.
     */
    override suspend fun updateNotebook(notebook: Notebook) {
        // Create a copy with the 'updatedAt' timestamp modified.
        val updatedNotebook = notebook.copy(updatedAt = System.currentTimeMillis())
        val ref = userNotebooksRef().child(updatedNotebook.id.toString())

        // Get the old version first (for the email notification)
        val old = try { ref.get().await().getValue(Notebook::class.java) } catch (_: Exception) { null }

        // Save the updated notebook
        ref.setValue(updatedNotebook).await()

        // --- Send Email Notification ---
        val oldDetails = old?.let { "Name: ${it.name}\nDescription: ${it.description}\nColor: ${it.color}\nNoteCount: ${it.noteCount}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "(none)"
        val newDetails = "Name: ${updatedNotebook.name}\nDescription: ${updatedNotebook.description}\nColor: ${updatedNotebook.color}\nNoteCount: ${updatedNotebook.noteCount}\nCreated: ${updatedNotebook.createdAt}\nUpdated: ${updatedNotebook.updatedAt}"
        try { emailNotifier.notifyUpdate("Notebook", oldDetails, newDetails) } catch (_: Exception) {}
    }

    /**
     * Deletes a notebook from the database.
     */
    override suspend fun deleteNotebook(notebook: Notebook) {
        val ref = userNotebooksRef().child(notebook.id.toString())

        // Get the existing data for the email notification
        val existing = try { ref.get().await().getValue(Notebook::class.java) } catch (_: Exception) { null }

        // Remove the value from Firebase.
        ref.removeValue().await()

        // --- Send Email Notification ---
        val details = existing?.let { "Name: ${it.name}\nDescription: ${it.description}\nColor: ${it.color}\nNoteCount: ${it.noteCount}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "id=${notebook.id}"
        try { emailNotifier.notifyDelete("Notebook", details) } catch (_: Exception) {}
    }

    /**
     * Deletes ALL notebooks for the current user.
     * A very destructive operation!
     */
    override suspend fun deleteAllNotebooks() {
        // Call 'removeValue()' on the *parent* 'notebooks' node.
        userNotebooksRef().removeValue().await()
        try { emailNotifier.notifyDelete("Notebook", "All notebooks deleted") } catch (_: Exception) {}
    }
}