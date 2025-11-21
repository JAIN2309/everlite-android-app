package com.example.everlite

import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope // For launching coroutines safely tied to the Activity's lifecycle
import com.example.everlite.data.NoteRepository
import com.example.everlite.data.model.Note
import com.example.everlite.databinding.ActivityAddNoteBinding // ViewBinding
import com.example.everlite.di.FirebaseRepository // Your custom Hilt Qualifier
import dagger.hilt.android.AndroidEntryPoint
import java.util.*
import javax.inject.Inject
import kotlinx.coroutines.launch

/**
 * [AddNoteActivity]
 *
 * This is an 'Activity' (not a Fragment) that serves as the
 * "Editor" screen for a single 'Note'.
 *
 * It's a self-contained screen that handles *both*:
 * 1. **Creating** a new note.
 * 2. **Editing** an existing note.
 *
 * It does *not* use a ViewModel; it manages its own state and
 * calls the 'NoteRepository' directly.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Activity.
@AndroidEntryPoint
class AddNoteActivity : AppCompatActivity() {

    // --- Properties ---

    // ViewBinding property for safely accessing UI elements.
    private lateinit var binding: ActivityAddNoteBinding

    // '@Inject' tells Hilt to provide an instance of 'NoteRepository'.
    // '@FirebaseRepository' is a "Qualifier" annotation (from your 'di' package)
    // that tells Hilt *which* implementation of 'NoteRepository' to inject
    // (e.g., 'FirebaseNoteRepository' instead of 'RoomNoteRepository').
    @Inject
    @FirebaseRepository
    lateinit var noteRepository: NoteRepository

    // This is the key "state" variable for this screen.
    // If 'currentNote' is 'null', we are in "Create Mode".
    // If 'currentNote' is *not* 'null', we are in "Edit Mode".
    private var currentNote: Note? = null

    /**
     * The entry point for the Activity. This is called when the screen is first created.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- ViewBinding Setup ---
        binding = ActivityAddNoteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // --- "Create" vs "Edit" Mode Logic ---
        // 1. We get the "NOTE_ID" that was passed in the 'Intent'.
        //    'getLongExtra("NOTE_ID", -1)' gets the ID, or -1 if it's missing.
        // 2. '.takeIf { it != -1L }' is a clever Kotlin function that:
        //    - If the ID is *not* -1, it returns the ID.
        //    - If the ID *is* -1, it returns 'null'.
        // This makes 'noteId' a 'Long?' that is perfectly set up for our logic.
        val noteId = intent.getLongExtra("NOTE_ID", -1).takeIf { it != -1L }

        // --- Toolbar Setup ---
        // Enable the "Up" (back) arrow in the action bar
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        // Set the title based on whether we are in "Edit" or "Create" mode.
        supportActionBar?.title = if (noteId != null) getString(R.string.edit_note) else getString(R.string.add_note)

        // --- Data Loading (for "Edit Mode") ---
        if (noteId != null) {
            // If we have a 'noteId', we must be in "Edit Mode".
            // We launch a coroutine to fetch the note's data from the repository.
            lifecycleScope.launch {
                // 'noteRepository.getNoteById(noteId)' is a 'suspend' function.
                // The coroutine "pauses" here until the data is returned.
                currentNote = noteRepository.getNoteById(noteId)

                // 'currentNote?.let { ... }' is a safe-call.
                // This block only runs if 'currentNote' is *not* null.
                currentNote?.let { note ->
                    // We found the note. Populate the UI with its data.
                    binding.etTitle.setText(note.title)
                    binding.etContent.setText(note.content)
                } ?: run {
                    // This 'run' block executes if 'currentNote' *is* null.
                    // This means the ID was invalid or the note was deleted.
                    // We show an error and close the screen.
                    Toast.makeText(this@AddNoteActivity, "Note not found", Toast.LENGTH_SHORT).show()
                    finish() // 'finish()' closes the Activity.
                }
            }
        }

        // --- Save Button Listener ---
        binding.btnSave.setOnClickListener {
            // 1. Get the current text from the UI.
            val title = binding.etTitle.text?.toString().orEmpty()
            val content = binding.etContent.text?.toString().orEmpty()

            // 2. --- Validation ---
            if (title.isBlank()) {
                // You could also use 'binding.etTitle.error = "..."'
                Toast.makeText(this, "Title cannot be empty", Toast.LENGTH_SHORT).show()
                return@setOnClickListener // Stop the save
            }

            // 3. --- Save Logic (in a Coroutine) ---
            // We 'launch' a coroutine because the repository
            // functions ('updateNote', 'insertNote') are 'suspend' functions.
            lifecycleScope.launch {
                try {
                    // This is the "Create vs. Update" logic!
                    if (currentNote != null) {
                        // --- UPDATE operation ---
                        // We are in "Edit Mode" (we loaded a note earlier).
                        // '.copy()' creates a new 'Note' object based on the
                        // old one, but with the updated values.
                        val updatedNote = currentNote!!.copy(
                            title = title,
                            content = content,
                            updatedAt = System.currentTimeMillis()
                        )
                        noteRepository.updateNote(updatedNote)
                        Toast.makeText(this@AddNoteActivity, "Note updated successfully", Toast.LENGTH_SHORT).show()
                    } else {
                        // --- CREATE operation ---
                        // 'currentNote' is 'null', so we are in "Create Mode".
                        // We create a brand new 'Note' object.
                        val newNote = Note(
                            title = title,
                            content = content,
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        noteRepository.insertNote(newNote)
                        Toast.makeText(this@AddNoteActivity, "Note saved: $title", Toast.LENGTH_SHORT).show()
                    }
                    // 4. Whether we Created or Updated, we are done.
                    // 'finish()' closes this screen and returns to the previous one.
                    finish()
                } catch (e: Exception) {
                    // --- Failure ---
                    // If the 'try' block fails (e.g., no internet),
                    // we catch it and show an error 'Toast'.
                    Toast.makeText(
                        this@AddNoteActivity,
                        "Error: ${e.message ?: "Failed to save note"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    /**
     * This function is called when the "Up" (back) arrow in the
     * 'supportActionBar' is pressed.
     */
    override fun onSupportNavigateUp(): Boolean {
        // 'onBackPressedDispatcher.onBackPressed()' is the modern, correct
        // way to trigger the back button behavior (which includes
        // handling the 'showUnsavedChangesDialog' logic from our Fragment,
        // if this were a Fragment). Here, it just simulates a back press.
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}