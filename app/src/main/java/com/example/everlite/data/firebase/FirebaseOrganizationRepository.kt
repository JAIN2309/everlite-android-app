package com.example.everlite.data.firebase

import com.example.everlite.data.OrganizationRepository
import com.example.everlite.data.model.Organization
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
 * A Firebase-backed implementation of the [OrganizationRepository].
 *
 * This class is the single source of truth for all "Organization" data. It
 * handles all CRUD (Create, Read, Update, Delete) operations with Firebase
 * for the 'organizations' path.
 */
// '@Singleton' tells Hilt to create only ONE instance of this repository
// for the entire app. This ensures all parts of the app share the same data source.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will automatically provide the 'firebaseManager' and 'emailNotifier'.
class FirebaseOrganizationRepository @Inject constructor(
    private val firebaseManager: FirebaseManager, // Our configured Firebase instance
    private val emailNotifier: EmailNotifier   // Our custom email service
) : OrganizationRepository { // Implements the 'OrganizationRepository' interface

    // A private, "read-only" (val) instance of the Firebase Auth service.
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    /**
     * A private helper function to get the correct Firebase Database path.
     * This ensures all data is saved under the *currently logged-in user*.
     *
     * Path: /users/{USER_ID}/organizations
     */
    private fun userOrganizationsRef() =
        // Get the database from our injected FirebaseManager
        firebaseManager.database
            // Start at the 'users' root
            .getReference("users")
            // Get the specific node for the current user's ID
            .child(FirebaseAuth.getInstance().currentUser?.uid ?: error("User not signed in"))
            // Get the 'organizations' node under that user
            .child("organizations")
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
                    Log.w("FirebaseOrgRepo", "Failed to enable keepSynced", e)
                }
            }

    // An 'init' block runs once when the class is first created.
    init {
        // You could add one-time setup logic here if needed.
    }

    /**
     * Gets a real-time list of all organizations for the current user.
     *
     * This uses a [callbackFlow], which is the modern, coroutine-safe
     * way to wrap a "listener" (like Firebase's 'addValueEventListener')
     * into a Kotlin [Flow].
     */
    override fun getAllOrganizations(): Flow<List<Organization>> = callbackFlow {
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

                // 'snapshot.children' is the list of all items under '/organizations'
                val organizations = snapshot.children
                    .mapNotNull {
                        // '.mapNotNull' attempts to parse each item,
                        // and automatically filters out any 'null' results.
                        try {
                            // '.getValue(Organization::class.java)' is the magic
                            // that auto-parses the JSON into our 'Organization' data class.
                            it.getValue(Organization::class.java)
                        } catch (e: Exception) {
                            // If an organization is malformed, log the error but don't crash.
                            Log.w("FirebaseOrgRepo", "Failed to parse organization: ${it.key}", e)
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
                    Log.d("FirebaseOrgRepo", "Loaded ${organizations.size} organizations in ${loadTime}ms")
                }

                // 'trySend' is the 'callbackFlow' way of emitting the new list
                // to any ViewModels that are 'collecting' this Flow.
                trySend(organizations).isSuccess
            }

            override fun onCancelled(error: DatabaseError) {
                // Handle errors
                if (error.code == DatabaseError.PERMISSION_DENIED && FirebaseAuth.getInstance().currentUser == null) {
                    // This is a normal event: the user signed out.
                    Log.d("FirebaseOrgRepo", "Listener cancelled due to sign-out; closing")
                    close()
                } else {
                    // An actual error occurred.
                    Log.e("FirebaseOrgRepo", "Firebase listener cancelled", error.toException())
                    close(error.toException())
                }
            }
        }

        // 1. Get the reference to the user's organizations
        val ref = userOrganizationsRef()
        // 2. Attach the listener to start receiving updates.
        ref.addValueEventListener(listener)

        // This is the *most important* part of 'callbackFlow'.
        // This block is executed when the Flow is 'closed' (e.g., ViewModel is cleared).
        // It's our chance to clean up and prevent memory leaks.
        awaitClose {
            Log.d("FirebaseOrgRepo", "Closing Organizations listener")
            // 3. Remove the listener from Firebase to stop updates.
            ref.removeEventListener(listener)
        }
    }

    /**
     * Gets a *single* organization by its ID.
     * This is a 'suspend' function, meaning it will 'await' the result
     * from Firebase without blocking the main thread.
     */
    override suspend fun getOrganizationById(id: Long): Organization? {
        return try {
            // '.get()' performs a one-time fetch from Firebase.
            // '.await()' pauses the function until the data is returned.
            val snapshot = userOrganizationsRef().child(id.toString()).get().await()
            snapshot.getValue(Organization::class.java)
        } catch (e: Exception) {
            null // Return null if not found or error
        }
    }

    /**
     * Performs a *client-side* search of all organizations.
     * It fetches the entire list and then filters it in the app.
     */
    override suspend fun searchOrganizations(query: String): List<Organization> {
        val snapshot = userOrganizationsRef().get().await()
        return snapshot.children.mapNotNull { it.getValue(Organization::class.java) }
            .filter { organization ->
                // A simple 'contains' search on name and description
                organization.name.contains(query, ignoreCase = true) ||
                        organization.description.contains(query, ignoreCase = true)
            }
    }

    /**
     * Inserts a new organization into the database.
     * Uses 'System.currentTimeMillis()' as a simple, unique ID.
     */
    override suspend fun insertOrganization(organization: Organization): Long {
        // Create a copy of the organization with a new ID and timestamps.
        val newOrganization = organization.copy(
            id = System.currentTimeMillis(),
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        // Set the value in Firebase, using the ID as the key.
        // '.await()' ensures this function doesn't return until
        // the data is successfully saved on the server.
        userOrganizationsRef().child(newOrganization.id.toString()).setValue(newOrganization).await()

        // --- Send Email Notification ---
        // Safely handle nullable fields (like memberCount) using the '?:' elvis operator.
        val details = "Name: ${newOrganization.name}\nDescription: ${newOrganization.description}\nMembers: ${newOrganization.memberCount ?: 0}\nType: ${newOrganization.organizationType ?: "public"}\nCreated: ${newOrganization.createdAt}\nUpdated: ${newOrganization.updatedAt}"
        // 'try/catch' so if email fails, the app doesn't crash.
        try { emailNotifier.notifyCreate("Organization", details) } catch (_: Exception) {}

        return newOrganization.id // Return the new ID
    }

    /**
     * Updates an existing organization in the database.
     */
    override suspend fun updateOrganization(organization: Organization) {
        // Create a copy with the 'updatedAt' timestamp modified.
        val updatedOrganization = organization.copy(updatedAt = System.currentTimeMillis())
        val ref = userOrganizationsRef().child(updatedOrganization.id.toString())

        // Get the old version first (for the email notification)
        val old = try { ref.get().await().getValue(Organization::class.java) } catch (_: Exception) { null }

        // Save the updated organization
        ref.setValue(updatedOrganization).await()

        // --- Send Email Notification ---
        // Safely handle nullable fields for both old and new details.
        val oldDetails = old?.let { "Name: ${it.name}\nDescription: ${it.description}\nMembers: ${it.memberCount ?: 0}\nType: ${it.organizationType ?: "public"}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "(none)"
        val newDetails = "Name: ${updatedOrganization.name}\nDescription: ${updatedOrganization.description}\nMembers: ${updatedOrganization.memberCount ?: 0}\nType: ${updatedOrganization.organizationType ?: "public"}\nCreated: ${updatedOrganization.createdAt}\nUpdated: ${updatedOrganization.updatedAt}"
        try { emailNotifier.notifyUpdate("Organization", oldDetails, newDetails) } catch (_: Exception) {}
    }

    /**
     * Deletes an organization from the database.
     */
    override suspend fun deleteOrganization(organization: Organization) {
        val ref = userOrganizationsRef().child(organization.id.toString())

        // Get the existing data for the email notification
        val existing = try { ref.get().await().getValue(Organization::class.java) } catch (_: Exception) { null }

        // Remove the value from Firebase.
        ref.removeValue().await()

        // --- Send Email Notification ---
        // Safely handle nullable fields for the email details.
        val details = existing?.let { "Name: ${it.name}\nDescription: ${it.description}\nMembers: ${it.memberCount ?: 0}\nType: ${it.organizationType ?: "public"}\nCreated: ${it.createdAt}\nUpdated: ${it.updatedAt}" } ?: "id=${organization.id}"
        try { emailNotifier.notifyDelete("Organization", details) } catch (_: Exception) {}
    }

    /**
     * Deletes ALL organizations for the current user.
     * A very destructive operation!
     */
    override suspend fun deleteAllOrganizations() {
        // Call 'removeValue()' on the *parent* 'organizations' node.
        userOrganizationsRef().removeValue().await()
        try { emailNotifier.notifyDelete("Organization", "All organizations deleted") } catch (_: Exception) {}
    }
}