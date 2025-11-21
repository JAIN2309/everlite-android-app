package com.example.everlite.data.firebase

import com.google.firebase.database.FirebaseDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Manages the core Firebase Database connection for the entire application.
 *
 * This class is a central "provider" for the database. By using Hilt to
 * inject this class, we ensure that every part of our app (like repositories)
 * gets the *exact same* configured database instance.
 */
// '@Singleton' tells Hilt (our dependency injector) to create only ONE instance
// of this class for the entire application's lifecycle. This is crucial
// for a database manager to avoid multiple connections.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class. Since the
// constructor is empty, Hilt knows it can create it without any other dependencies.
class FirebaseManager @Inject constructor() {

    /**
     * Provides the single, configured instance of the Firebase Realtime Database.
     *
     * This uses 'by lazy { ... }', which is a powerful Kotlin feature.
     * It means the code inside the curly braces will NOT run when 'FirebaseManager'
     * is created. Instead, it will run *only the very first time* 'database' is
     * accessed (e.g., by a repository).
     *
     * This speeds up app startup by deferring this work until it's actually needed.
     */
    val database: FirebaseDatabase by lazy {

        // 1. Get the database instance
        // We provide a specific URL, which is the best practice for Realtime Database,
        // especially if you're not using the default 'us-central1' region.
        FirebaseDatabase.getInstance("https://everlite-4fab5-default-rtdb.asia-southeast1.firebasedatabase.app")

            // 2. Configure the instance
            // '.apply' is a Kotlin scope function that lets us run configuration
            // code on the object right after it's created.
            .apply {

                // --- THIS IS A CRITICAL FEATURE ---
                // 'setPersistenceEnabled(true)' tells Firebase to save a copy
                // of your data *on the device*.
                //
                // This gives your app OFFLINE capabilities.
                //
                // - If the user is offline, they can still see all the old data.
                // - Any changes they make (add, edit, delete) are saved locally.
                // - When the app comes back online, Firebase automatically
                //   syncs all those changes to the server.
                try {
                    setPersistenceEnabled(true)
                } catch (e: Exception) {
                    // This 'try/catch' is required because this setting can
                    // only be applied ONCE per app launch. If the app has
                    // already enabled it, calling it again throws an error.
                    // We catch it and safely ignore it.
                }
            }
    }
}