package com.example.everlite.ui.notes

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog // For building confirmation dialogs
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.lifecycleScope // For launching coroutines
import androidx.navigation.fragment.findNavController // For navigation
import androidx.recyclerview.widget.GridLayoutManager // For showing items in a grid
import androidx.core.os.bundleOf // A KTX helper for creating 'Bundle' objects
import com.example.everlite.R
import com.example.everlite.data.model.Note
import com.example.everlite.databinding.FragmentNotesBinding // This fragment's specific ViewBinding
import com.example.everlite.ui.adapters.NoteAdapter
import com.example.everlite.ui.base.BaseSearchFragment // <-- This fragment's "template"
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest // A flow collector
import kotlinx.coroutines.launch

/**
 * [NotesFragment]
 *
 * This Fragment displays a list of all the user's [Note] items.
 *
 * It is a "concrete implementation" of the [BaseSearchFragment].
 * This means 'BaseSearchFragment' provides the search bar and keyboard logic,
 * and this fragment "plugs in" the specific content (the notes list)
 * and the ViewModel (NotesViewModel).
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use 'by viewModels()'.
@AndroidEntryPoint
// 1. We declare that we are extending 'BaseSearchFragment'.
// 2. We provide the "generic types" it needs:
//    T = Note (This is the *data* we are searching)
//    VB = FragmentNotesBinding (This is the *layout* for our content)
class NotesFragment : BaseSearchFragment<Note, FragmentNotesBinding>() {

    // --- Properties ---

    // 'lateinit' means "I promise to initialize this before I use it."
    // We initialize it in 'setupRecyclerView()'.
    private lateinit var adapter: NoteAdapter

    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: NotesViewModel by viewModels()

    // --- 1. "Contract" for BaseSearchFragment: Inflate the Content ---
    /**
     * This is the *first* "contract" method we must implement for [BaseSearchFragment].
     * It tells the base class *which* ViewBinding to inflate for the
     * "content" area (the part below the search bar).
     */
    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentNotesBinding {
        // We return this fragment's specific binding.
        return FragmentNotesBinding.inflate(inflater, container, false)
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners, observe data,
     * and load initial content.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // 'super.onViewCreated' is CRITICAL. It calls the 'onViewCreated'
        // of 'BaseSearchFragment', which is what sets up the search
        // bar listeners and the advanced keyboard scrolling.
        super.onViewCreated(view, savedInstanceState)

        // Now, we run *this* fragment's specific setup.
        setupRecyclerView() // Set up our adapter and list
        setupObservers()    // Start listening to the ViewModel
    }

    /**
     * This is the *heart* of the fragment's UI logic.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     *
     * This block will re-run *every time* the 'uiState' changes.
     */
    private fun setupObservers() {
        // 'viewLifecycleOwner.lifecycleScope' is the *safe* scope to use
        // in Fragments. It's automatically cancelled in 'onDestroyView'.
        viewLifecycleOwner.lifecycleScope.launch {
            // We 'collect' the flow (not 'collectLatest') to ensure that
            // no UI state emissions are ever missed.
            viewModel.uiState.collect { state ->
                // Logcat message for debugging state changes
                Log.d("NotesFragment", "UI state updated: ${state.filteredNotes.size} notes, loading=${state.isLoading}")

                // --- A. Handle Loading ---
                // Show/hide the progress bar based on the state.
                binding.progressBar.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                // --- B. Handle Errors ---
                // The 'state.error' is a "single-event" value.
                // 'let' runs this block *only if* 'state.error' is not null.
                state.error?.let { error ->
                    Log.e("NotesFragment", "Error: $error")
                    showError(error) // Show the error toast
                    viewModel.clearError() // Tell the ViewModel the error has been "handled"
                }

                // --- C. Update the List ---
                // 'submitList' is the 'ListAdapter's main function.
                // It takes the new list, runs the 'DiffUtil' in the
                // background, and animates the changes.
                adapter.submitList(state.filteredNotes)

                // --- D. Update the Search Text ---
                // We update the 'searchResultsCount' (a property in the base class)
                searchResultsCount = state.filteredNotes.size
                // We call 'updateSearchResults()' (a function in the base class)
                // to tell it to refresh its "Showing X of Y" text.
                updateSearchResults()

                Log.d("NotesFragment", "Submitted ${state.filteredNotes.size} notes to adapter")
            }
        }
    }

    // --- 2. "Contract" for BaseSearchFragment: Set up the RecyclerView ---
    /**
     * This is the *second* "contract" method. The base class calls this
     * inside its 'onViewCreated()' to tell us, "Okay, now set up your list."
     */
    protected override fun setupRecyclerView() {
        // 1. Initialize our adapter and define all its click callbacks (lambdas)
        adapter = NoteAdapter(
            // --- Lambda for Click ---
            // This is the code that will run when a note is clicked.
            onNoteClick = { note ->
                // 'bundleOf' is a KTX helper to easily create a 'Bundle'
                val args = bundleOf("noteId" to note.id)
                // Navigate to the editor, passing the note's ID
                findNavController().navigate(R.id.action_notes_to_noteEditor, args)
            },
            // --- Lambda for Long Click ---
            onNoteLongClick = { note, _ ->
                // On long click, we show the delete confirmation.
                showDeleteConfirmation(note)
            },
            // --- Lambda for Edit Click (from 3-dot menu) ---
            onNoteEdit = { note ->
                val args = bundleOf("noteId" to note.id)
                findNavController().navigate(R.id.action_notes_to_noteEditor, args)
            },
            // --- Lambda for Share Click ---
            onNoteShare = { note ->
                shareNote(note) // Call our private helper function
            },
            // --- Lambda for Delete Click ---
            onNoteDelete = { note ->
                showDeleteConfirmation(note) // Call our private helper function
            }
        )

        // 2. Configure the RecyclerView
        binding.rvNotes.apply {
            // A 'GridLayoutManager' with 1 column is just a vertical list.
            // You could change '1' to '2' here for an instant grid view!
            layoutManager = GridLayoutManager(requireContext(), 1)
            // 'this.adapter' refers to the 'rvNotes.adapter'
            // 'this@NotesFragment.adapter' refers to the 'adapter' property of the Fragment
            this.adapter = this@NotesFragment.adapter
        }
    }

    // --- UI Helper Functions ---

    /**
     * A private helper to show an error 'Toast' (a small pop-up).
     */
    private fun showError(message: String) {
        // You can use a Snackbar or Toast
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    /**
     * A private helper to build and launch the Android "Share" sheet.
     */
    private fun shareNote(note: Note) {
        val title = note.title.ifBlank { getString(R.string.untitled) }
        val content = note.content
        val appName = getString(R.string.app_name)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Note Title: ").append(title).append('\n')
        if (content.isNotBlank()) {
            sb.append("Note Content: ").append(content).append('\n')
        }
        sb.append('\n').append("Sent from ").append(appName)

        // 2. Create the 'ACTION_SEND' Intent
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        // 3. Start the Chooser
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_note)))
    }

    /**
     * A private helper to show a confirmation dialog before deleting.
     */
    private fun showDeleteConfirmation(note: Note) {
        val noteTitle = note.title.ifBlank { "Untitled Note" }
        // Use 'AlertDialog.Builder' to create a standard pop-up dialog
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🗑️ Delete Note")
            .setMessage("Are you sure you want to delete \"$noteTitle\"?")
            // "Delete" button
            .setPositiveButton("Delete") { _, _ ->
                // On click, launch a coroutine to call the ViewModel's
                // 'suspend' delete function.
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteNote(note)
                }
            }
            // "Cancel" button (does nothing)
            .setNegativeButton("Cancel", null)
            .show()
    }

    // --- 3. "Contract" for BaseSearchFragment: Search Logic ---
    /**
     * This is the *third* "contract" method. The base class calls this
     * when the user types in the search bar.
     */
    protected override fun performSearch(query: String): List<Note> {
        // We *delegate* the search logic to our ViewModel.
        viewModel.searchNotes(query)
        // We return the *current* filtered list from the ViewModel's state.
        // This is used by the base class to update 'searchResultsCount'.
        return viewModel.uiState.value.filteredNotes
    }

    // --- 4. "Contract" for BaseSearchFragment: Get Total Count ---
    /**
     * This is the *fourth* "contract" method. The base class calls this
     * to update the "Showing X of Y" text.
     * @return The *total* number of notes, unfiltered.
     */
    protected override fun getTotalItemCount(): Int {
        return viewModel.uiState.value.notes.size
    }

    // --- 5. "Contract" for BaseSearchFragment: Get Item Name ---
    /**
     * This is the *fifth* "contract" method. The base class calls this
     * to get the "pretty name" of the items for the search text
     * (e.g., "1 note" vs. "2 notes").
     */
    protected override fun getItemName(): String {
        return if (searchResultsCount == 1) "note" else "notes"
    }

    // --- 6. "Contract" for BaseSearchFragment: Restore Original State ---
    /**
     * This is the *sixth* "contract" method. The base class calls this
     * when the user clears the search bar.
     */
    override fun onRestoreOriginalState() {
        // We tell our ViewModel to clear its search query,
        // which will cause the 'uiState' to emit the full list.
        viewModel.searchNotes("")
    }

    /**
     * Overriding 'onResume'.
     */
    override fun onResume() {
        super.onResume()
        // We don't need to do anything here (like 'viewModel.loadNotes()')
        // because our 'setupObservers' 'Flow' is collected using
        // 'viewLifecycleOwner.lifecycleScope' and will automatically resume
        // and provide the latest data. This is a key benefit of using Flows.
    }
}