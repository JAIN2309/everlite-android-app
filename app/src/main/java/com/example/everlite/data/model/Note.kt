package com.example.everlite.data.model

import android.os.Parcelable
import com.google.firebase.database.IgnoreExtraProperties
import com.google.firebase.database.PropertyName
import kotlinx.parcelize.Parcelize

/**
 * Defines the data structure for a single 'Note'.
 *
 * This is a 'data class', a special type of class in Kotlin that is
 * optimized for holding data. It automatically generates useful functions
 * like 'equals()', 'hashCode()', and 'toString()'.
 */

// '@Parcelize' is an Android-specific annotation. It automatically
// generates all the code needed to make this object 'Parcelable'.
// Being Parcelable allows us to pass this 'Note' object between
// Activities and Fragments (e.g., from the 'NoteListFragment' to the 'NoteEditorFragment').
@Parcelize
// '@IgnoreExtraProperties' is a Firebase annotation. It tells Firebase
// that if there are extra fields in the database (e.g., a 'color' field
// we add later) that don't exist in this class, it should *not* crash the
// app. It will just ignore them. This makes your database schema flexible.
@IgnoreExtraProperties
data class Note(

    // '@get:PropertyName("id")' & '@set:PropertyName("id")' are Firebase annotations.
    // They explicitly map this Kotlin property 'id' to the JSON key 'id' in the
    // Firebase database. This is good practice for clarity and to prevent issues
    // if you use ProGuard (minification), which can rename your properties.
    @get:PropertyName("id") @set:PropertyName("id")
    var id: Long = System.currentTimeMillis(),

    @get:PropertyName("title") @set:PropertyName("title")
    var title: String = "",

    @get:PropertyName("content") @set:PropertyName("content")
    var content: String = "",

    @get:PropertyName("createdAt") @set:PropertyName("createdAt")
    var createdAt: Long = System.currentTimeMillis(),

    @get:PropertyName("updatedAt") @set:PropertyName("updatedAt")
    var updatedAt: Long = System.currentTimeMillis(),

    // This is the 'foreign key' that links this Note to a 'Notebook'.
    // It is 'nullable' (Long?), meaning a Note doesn't *have* to be
    // in a notebook (it can be 'null').
    @get:PropertyName("notebookId") @set:PropertyName("notebookId")
    var notebookId: Long? = null

// The class inherits from 'Parcelable', enabling it to be passed in Bundles.
) : Parcelable {

    // A default, no-argument constructor.
    // **THIS IS ABSOLUTELY REQUIRED FOR FIREBASE.**
    // When Firebase retrieves data, it first creates an empty 'Note' object
    // using this constructor, and then it populates the fields ('id', 'title', etc.).
    // Without this, your app will crash when reading data.
    constructor() : this(0, "", "", 0L, 0L, null)

    /**
     * A helper function to convert the 'Note' object into a 'Map'.
     *
     * This is very useful for Firebase's 'updateChildren()' operation,
     * which allows you to update specific fields without overwriting
     * the entire object.
     *
     * Example:
     * 'database.child("notes").child(note.id).updateChildren(note.toMap())'
     */
    fun toMap(): Map<String, Any?> {
        return mapOf(
            "id" to id,
            "title" to title,
            "content" to content,
            "createdAt" to createdAt,
            "updatedAt" to updatedAt,
            "notebookId" to notebookId
        )
    }
}