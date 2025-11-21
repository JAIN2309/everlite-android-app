package com.example.everlite.data.firebase

import com.example.everlite.data.TaskRepository
import com.example.everlite.data.model.Task
import android.util.Log
import com.example.everlite.BuildConfig
import com.example.everlite.data.model.TaskStatus // <-- Correctly imported for status logic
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
 * A Firebase-backed implementation of the [TaskRepository].
 *
 * This class is the single source of truth for all "Task" data. It
 * handles all CRUD (Create, Read, Update, Delete) operations with Firebase
 * for the 'tasks' path.
 */
// '@Singleton' tells Hilt to create only ONE instance of this repository
// for the entire app. This ensures all parts of the app share the same data source.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will automatically provide the 'firebaseManager' and 'emailNotifier'.
class FirebaseTaskRepository @Inject constructor(
    private val firebaseManager: FirebaseManager, // Our configured Firebase instance
    private val emailNotifier: EmailNotifier   // Our custom email service
) : TaskRepository { // Implements the 'TaskRepository' interface

    // A private, "read-only" (val) instance of the Firebase Auth service.
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * A private helper function to get the correct Firebase Database path.
     * This ensures all data is saved under the *currently logged-in user*.
     *
     * Path: /users/{USER_ID}/tasks
     */
    private fun userTasksRef() =
        // Get the database from our injected FirebaseManager
        firebaseManager.database
            // Start at the 'users' root
            .getReference("users")
            // Get the specific node for the current user's ID
            .child(FirebaseAuth.getInstance().currentUser?.uid ?: error("User not signed in"))
            // Get the 'tasks' node under that user
            .child("tasks")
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
                    Log.w("FirebaseTaskRepo", "Failed to enable keepSynced", e)
                }
            }

    // An 'init' block runs once when the class is first created.
    init {
        // You could add one-time setup logic here if needed.
    }

    /**
     * Gets a real-time list of all tasks for the current user.
     *
     * This uses a [callbackFlow], which is the modern, coroutine-safe
     * way to wrap a "listener" (like Firebase's 'addValueEventListener')
     * into a Kotlin [Flow].
     */
    override fun getAllTasks(): Flow<List<Task>> = callbackFlow {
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

                // 'snapshot.children' is the list of all items under '/tasks'
                val tasks = snapshot.children
                    .mapNotNull {
                        // '.mapNotNull' attempts to parse each item,
                        // and automatically filters out any 'null' results.
                        try {
                            // '.getValue(Task::class.java)' is the magic
                            // that auto-parses the JSON into our 'Task' data class.
                            it.getValue(Task::class.java)
                        } catch (e: Exception) {
                            // If a task is malformed, log the error but don't crash.
                            Log.w("FirebaseTaskRepo", "Failed to parse task: ${it.key}", e)
                            null // This item will be filtered out
                        }
                    }
                    // --- Sorting Logic ---
                    // 'compareBy' sorts by one criteria, then 'thenByDescending'
                    // sorts by a second criteria within that first group.
                    .sortedWith(
                        // 1. Group by: Is the task COMPLETED? (false comes before true, so
                        //    'Not Started' & 'In Progress' tasks are grouped together at the top)
                        compareBy<Task> { it.status == TaskStatus.COMPLETED.value }
                            // 2. Then Sort: Within each group, sort by the most recent time.
                            .thenByDescending {
                                maxOf(it.updatedAt, it.createdAt)
                            }
                    )

                // Log how long it took to load (helpful for debugging performance)
                val loadTime = System.currentTimeMillis() - startTime
                if (BuildConfig.DEBUG) {
                    Log.d("FirebaseTaskRepo", "Loaded ${tasks.size} tasks in ${loadTime}ms")
                }

                // 'trySend' is the 'callbackFlow' way of emitting the new list
                // to any ViewModels that are 'collecting' this Flow.
                trySend(tasks).isSuccess
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle errors
                if (error.code == DatabaseError.PERMISSION_DENIED && FirebaseAuth.getInstance().currentUser == null) {
                    // This is a normal event: the user signed out.
                    Log.d("FirebaseTaskRepo", "Listener cancelled due to sign-out; closing")
                    close()
                } else {
                    // An actual error occurred.
                    Log.e("FirebaseTaskRepo", "Firebase listener cancelled", error.toException())
                    close(error.toException())
                }
            }
        }

        // 1. Get the reference to the user's tasks
        val ref = userTasksRef()
        // 2. Attach the listener to start receiving updates.
        ref.addValueEventListener(listener)

        // This is the *most important* part of 'callbackFlow'.
        // This block is executed when the Flow is 'closed' (e.g., ViewModel is cleared).
        // It's our chance to clean up and prevent memory leaks.
        awaitClose {
            Log.d("FirebaseTaskRepo", "Closing Tasks listener")
            // 3. Remove the listener from Firebase to stop updates.
            ref.removeEventListener(listener)
        }
    }

    /**
     * Gets a *single* task by its ID.
     * This is a 'suspend' function, meaning it will 'await' the result
     * from Firebase without blocking the main thread.
     */
    override suspend fun getTaskById(id: Long): Task? {
        return try {
            // '.get()' performs a one-time fetch from Firebase.
            // '.await()' pauses the function until the data is returned.
            val snapshot = userTasksRef().child(id.toString()).get().await()
            snapshot.getValue(Task::class.java)
        } catch (e: Exception) {
            null // Return null if not found or error
        }
    }

    /**
     * Performs a *client-side* search of all tasks.
     * It fetches the entire list and then filters it in the app.
     */
    override suspend fun searchTasks(query: String): List<Task> {
        val snapshot = userTasksRef().get().await()
        return snapshot.children.mapNotNull { it.getValue(Task::class.java) }
            .filter { task ->
                // A simple 'contains' search on title and description
                task.title.contains(query, ignoreCase = true) ||
                        task.description.contains(query, ignoreCase = true)
            }
    }

    /**
     * Inserts a new task into the database.
     * Uses 'System.currentTimeMillis()' as a simple, unique ID.
     */
    override suspend fun insertTask(task: Task): Long {
        // Create a copy of the task with a new ID and timestamps.
        val newTask = task.copy(
            id = System.currentTimeMillis(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        // Set the value in Firebase, using the ID as the key.
        // '.await()' ensures this function doesn't return until
        // the data is successfully saved on the server.
        userTasksRef().child(newTask.id.toString()).setValue(newTask).await()

        // --- Send Email Notification ---
        // The 'status' field is now used, and 'done' is removed.
        val details = "Title: ${newTask.title}\nDescription: ${newTask.description}\nStatus: ${newTask.status}\nDeadline: ${newTask.deadline}\nCreated: ${newTask.createdAt}\nUpdated: ${newTask.updatedAt}"
        // 'try/catch' so if email fails, the app doesn't crash.
        try { emailNotifier.notifyCreate("Task", details) } catch (_: Exception) {}

        return newTask.id // Return the new ID
    }

    /**
     * Updates an existing task in the database.
     */
    override suspend fun updateTask(task: Task) {
        // Create a copy with the 'updatedAt' timestamp modified.
        val updatedTask = task.copy(updatedAt = System.currentTimeMillis())
        val ref = userTasksRef().child(updatedTask.id.toString())

        // Get the old version first (for the email notification)
        val old = try { ref.get().await().getValue(Task::class.java) } catch (_: Exception) { null }

        // Save the updated task
        ref.setValue(updatedTask).await()

        // --- Send Email Notification ---
        // The 'status' field is now used, and 'done' is removed.
        val oldDetails = old?.let { "Title: ${it.title}\nDescription: ${it.description}\nStatus: ${it.status}\nDeadline: ${it.deadline}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "(none)"
        val newDetails = "Title: ${updatedTask.title}\nDescription: ${updatedTask.description}\nStatus: ${updatedTask.status}\nDeadline: ${updatedTask.deadline}\nCreated: ${updatedTask.createdAt}\nUpdated: ${updatedTask.updatedAt}"
        try { emailNotifier.notifyUpdate("Task", oldDetails, newDetails) } catch (_: Exception) {}
    }

    /**
     * Deletes a task from the database.
     */
    override suspend fun deleteTask(task: Task) {
        val ref = userTasksRef().child(task.id.toString())

        // Get the existing data for the email notification
        val existing = try { ref.get().await().getValue(Task::class.java) } catch (_: Exception) { null }

        // Remove the value from Firebase.
        ref.removeValue().await()

        // --- Send Email Notification ---
        // The 'status' field is now used, and 'done' is removed.
        val details = existing?.let { "Title: ${it.title}\nDescription: ${it.description}\nStatus: ${it.status}\nDeadline: ${it.deadline}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "id=${task.id}"
        try { emailNotifier.notifyDelete("Task", details) } catch (_: Exception) {}
    }

    /**
     * Deletes ALL tasks for the current user.
     * A very destructive operation!
     */
    override suspend fun deleteAllTasks() {
        // Call 'removeValue()' on the *parent* 'tasks' node.
        userTasksRef().removeValue().await()
        try { emailNotifier.notifyDelete("Task", "All tasks deleted") } catch (_: Exception) {}
    }
}