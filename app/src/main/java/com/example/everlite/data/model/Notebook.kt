package com.example.everlite.data.model

import com.google.firebase.database.IgnoreExtraProperties
import com.google.firebase.database.PropertyName

/**
 * Defines the data structure for a single 'Notebook'.
 *
 * This is a 'data class', a special type of class in Kotlin that is
 * optimized for holding data. It automatically generates useful functions
 * like 'equals()', 'hashCode()', and 'toString()'.
 */
// '@IgnoreExtraProperties' is a Firebase annotation. It tells Firebase
// that if there are extra fields in the database (e.g., a 'coverImage' field
// we add later) that don't exist in this class, it should *not* crash the
// app. It will just ignore them. This makes your database schema flexible.
@IgnoreExtraProperties
data class Notebook(

    // '@get:PropertyName("id")' & '@set:PropertyName("id")' are Firebase annotations.
    // They explicitly map this Kotlin property 'id' to the JSON key 'id' in the
    // Firebase database. This is good practice for clarity and to prevent issues
    // if you use ProGuard (minification), which can rename your properties.
    @get:PropertyName("id") @set:PropertyName("id")
    var id: Long = 0,

    @get:PropertyName("name") @set:PropertyName("name")
    var name: String = "",

    @get:PropertyName("description") @set:PropertyName("description")
    var description: String = "",

    // This is a "denormalized" field. Instead of counting all notes
    // every time, we store the count here for fast read access.
    // This value would need to be updated (e.g., in a Firebase Function
    // or in the repository) whenever a note is added/deleted from this notebook.
    @get:PropertyName("noteCount") @set:PropertyName("noteCount")
    var noteCount: Int = 0,

    // Stores an Android Color Integer (e.g., 'Color.rgb(255, 0, 0)').
    // This allows the UI to show a different color for each notebook.
    @get:PropertyName("color") @set:PropertyName("color")
    var color: Int = 0,

    @get:PropertyName("createdAt") @set:PropertyName("createdAt")
    var createdAt: Long = System.currentTimeMillis(),

    @get:PropertyName("updatedAt") @set:PropertyName("updatedAt")
    var updatedAt: Long = System.currentTimeMillis()
) {

    // A default, no-argument constructor.
    // **THIS IS ABSOLUTELY REQUIRED FOR FIREBASE.**
    // When Firebase retrieves data, it first creates an empty 'Notebook' object
    // using this constructor, and then it populates the fields ('id', 'name', etc.).
    // Without this, your app will crash when reading data.
    constructor() : this(0, "", "", 0, 0, System.currentTimeMillis(), System.currentTimeMillis())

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
        return name.contains(query, ignoreCase = true) ||
                description.contains(query, ignoreCase = true)
    }
}