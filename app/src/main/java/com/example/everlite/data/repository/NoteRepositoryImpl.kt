package com.example.everlite.data.repository

import com.example.everlite.data.model.Note
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.ktx.getValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

class NoteRepositoryImpl @Inject constructor() {
    private val database = FirebaseDatabase.getInstance("https://everlite-4fab5-default-rtdb.asia-southeast1.firebasedatabase.app")
    private val notesRef = database.getReference("notes")

    fun getNotes(): Flow<List<Note>> = callbackFlow {
        val valueEventListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val notes = snapshot.children.mapNotNull { it.getValue(Note::class.java) }
                trySend(notes).isSuccess
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        notesRef.addValueEventListener(valueEventListener)

        awaitClose { notesRef.removeEventListener(valueEventListener) }
    }

    suspend fun addNote(note: Note) {
        notesRef.child(note.id.toString()).setValue(note)
    }

    suspend fun updateNote(note: Note) {
        notesRef.child(note.id.toString()).setValue(note)
    }

    suspend fun deleteNote(noteId: Long) {
        notesRef.child(noteId.toString()).removeValue()
    }
}
