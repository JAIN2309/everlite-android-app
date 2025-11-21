package com.example.everlite.data.model

import com.google.firebase.database.IgnoreExtraProperties
import com.google.firebase.database.PropertyName

/**
 * An 'enum' (short for "enumeration") is a special class that represents
 * a fixed set of constants. This is *much* safer than using plain strings.
 *
 * Here, we define the only three valid states a Task can be in.
 *
 * @param value The raw string value we store in Firebase (e.g., "not_started").
 * @param displayName The "pretty" string we show to the user in the UI (e.g., "Not Started").
 */
enum class TaskStatus(val value: String, val displayName: String) {
    NOT_STARTED("not_started", "Not Started"),
    IN_PROGRESS("in_progress", "In Progress"),
    COMPLETED("completed", "Completed");

    /**
     * A 'companion object' is a block where we can put functions or properties
     * that are "static" (tied to the class itself, not an instance).
     */
    companion object {
        /**
         * A crucial, safe helper function.
         * This converts a raw 'String' (like the one we get from Firebase)
         * back into a safe 'TaskStatus' enum type.
         *
         * @param value The raw string (e.g., "in_progress").
         * @return The matching 'TaskStatus' (e.g., TaskStatus.IN_PROGRESS).
         * If no match is found, it safely defaults to 'NOT_STARTED'
         * instead of crashing the app.
         */
        fun fromValue(value: String): TaskStatus {
            // Find the enum entry whose 'value' property matches the
            // string we were given.
            // The '?: NOT_STARTED' is the "elvis operator," which provides
            // a default value if the 'find' returns null.
            return values().find { it.value == value } ?: NOT_STARTED
        }
    }
}

/**
 * Defines the data structure for a single 'Task'.
 *
 * This is a 'data class', a special type of class in Kotlin that is
 * optimized for holding data. It automatically generates useful functions
 * like 'equals()', 'hashCode()', and 'toString()'.
 */
// '@IgnoreExtraProperties' is a Firebase annotation. It tells Firebase
// that if there are extra fields in the database (e.g., a 'color' field
// we add later) that don't exist in this class, it should *not* crash the
// app. It will just ignore them. This makes your database schema flexible.
@IgnoreExtraProperties
data class Task(

    // '@get:PropertyName("id")' & '@set:PropertyName("id")' are Firebase annotations.
    // They explicitly map this Kotlin property 'id' to the JSON key 'id' in the
    // Firebase database. This is good practice for clarity and to prevent issues
    // if you use ProGuard (minification), which can rename your properties.
    @get:PropertyName("id") @set:PropertyName("id")
    var id: Long = 0,

    @get:PropertyName("title") @set:PropertyName("title")
    var title: String = "",

    @get:PropertyName("description") @set:PropertyName("description")
    var description: String = "",

    // 'done: Boolean' field is removed. This 'status' field is the
    // new "single source of truth" for the task's state.

    // We store the 'status' as its raw string 'value' (e.g., "not_started")
    // This is more robust than storing an Int (e.g., 0, 1, 2).
    @get:PropertyName("status") @set:PropertyName("status")
    var status: String = TaskStatus.NOT_STARTED.value,

    // This property is 'nullable' (Long?). This is a smart design for
    // Firebase. If the 'deadline' field is missing from the database,
    // the app will *not* crash; the value will just be 'null'.
    @get:PropertyName("deadline") @set:PropertyName("deadline")
    var deadline: Long? = null,

    @get:PropertyName("createdAt") @set:PropertyName("createdAt")
    var createdAt: Long = System.currentTimeMillis(),

    @get:PropertyName("updatedAt") @set:PropertyName("updatedAt")
    var updatedAt: Long = System.currentTimeMillis()
) {

    // A default, no-argument constructor.
    // **THIS IS ABSOLUTELY REQUIRED FOR FIREBASE.**
    // When Firebase retrieves data, it first creates an empty 'Task' object
    // using this constructor, and then it populates the fields ('id', 'title', etc.).
    // Without this, your app will crash when reading data.
    constructor() : this(0, "", "", TaskStatus.NOT_STARTED.value, null, System.currentTimeMillis(), System.currentTimeMillis())

    // Removed the backward-compatibility constructor that used 'done'

    /**
     * A helper function used by the repository's search feature.
     * This allows the search logic to be defined once, right on the model itself.
     *
     * @param query The user's search text.
     * @return 'true' if the query is found in the name or description,
     * 'false' otherwise.
     */
    fun matchesQuery(query: String): Boolean {
        // 'ignoreCase = true' is crucial for a user-friendly search.
        return title.contains(query, ignoreCase = true) ||
                description.contains(query, ignoreCase = true)
    }
}