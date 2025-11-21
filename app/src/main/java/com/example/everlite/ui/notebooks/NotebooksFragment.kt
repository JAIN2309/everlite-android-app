package com.example.everlite.ui.notebooks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.GridLayoutManager // For showing items in a grid
import com.example.everlite.R
import com.example.everlite.data.model.Notebook
import com.example.everlite.databinding.FragmentNotebooksBinding // This fragment's specific ViewBinding
import com.example.everlite.ui.adapters.NotebookAdapter
import com.example.everlite.ui.base.BaseSearchFragment // <-- This fragment's "template"
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.lifecycleScope // For launching coroutines
import androidx.navigation.fragment.findNavController // For navigation
import kotlinx.coroutines.flow.collectLatest // A flow collector that only gets the latest value
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint

/**
 * [NotebooksFragment]
 *
 * This Fragment displays a grid of all the user's [Notebook] items.
 *
 * It is a "concrete implementation" of the [BaseSearchFragment].
 * This means 'BaseSearchFragment' provides the search bar and keyboard logic,
 * and this fragment "plugs in" the specific content (the notebook grid)
 * and the ViewModel (NotebooksViewModel).
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use 'by viewModels()'.
@AndroidEntryPoint
// 1. We declare that we are extending 'BaseSearchFragment'.
// 2. We provide the "generic types" it needs:
//    T = Notebook (This is the *data* we are searching)
//    VB = FragmentNotebooksBinding (This is the *layout* for our content)
class NotebooksFragment : BaseSearchFragment<Notebook, FragmentNotebooksBinding>() {

    // --- Properties ---

    // 'lateinit' means "I promise to initialize this before I use it."
    // We initialize it in 'setupRecyclerView()'.
    private lateinit var adapter: NotebookAdapter

    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: NotebooksViewModel by viewModels()

    // --- 1. "Contract" for BaseSearchFragment: Inflate the Content ---
    /**
     * This is the *first* "contract" method we must implement for [BaseSearchFragment].
     * It tells the base class *which* ViewBinding to inflate for the
     * "content" area (the part below the search bar).
     */
    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentNotebooksBinding {
        // We return this fragment's specific binding.
        return FragmentNotebooksBinding.inflate(inflater, container, false)
    }

    // --- 2. "Contract" for BaseSearchFragment: Set up the RecyclerView ---
    /**
     * This is the *second* "contract" method. The base class calls this
     * inside 'onViewCreated()' to tell us, "Okay, now set up your list."
     */
    override fun setupRecyclerView() {
        // 1. Initialize our adapter
        adapter = NotebookAdapter(
            // --- Lambda for Click ---
            // This is the code that will run when a notebook is clicked.
            onNotebookClick = { nb ->
                // Create a "bundle" of arguments to pass to the next screen
                val args = android.os.Bundle().apply { putLong("notebookId", nb.id) }
                // Navigate to the editor, passing the notebook's ID
                findNavController().navigate(R.id.notebookEditorFragment, args)
            },
            // --- Lambda for Edit Click ---
            onNotebookEdit = { nb ->
                val args = android.os.Bundle().apply { putLong("notebookId", nb.id) }
                findNavController().navigate(R.id.notebookEditorFragment, args)
            },
            // --- Lambda for Share Click ---
            onNotebookShare = { nb ->
                shareNotebook(nb) // Call our private helper function
            },
            // --- Lambda for Delete Click ---
            onNotebookDelete = { nb ->
                showDeleteConfirmation(nb) // Call our private helper function
            }
        )

        // 2. Set the Layout Manager
        // We use a 'GridLayoutManager' to show 2 columns.
        val layoutManager = GridLayoutManager(context, 2)
        binding.rvNotebooks.layoutManager = layoutManager

        // 3. Set the Adapter
        binding.rvNotebooks.adapter = adapter

        // 4. Start listening for data
        observeNotebooks()
    }

    // --- 3. "Contract" for BaseSearchFragment: Search Logic ---
    /**
     * This is the *third* "contract" method. The base class calls this
     * when the user types in the search bar.
     * @param query The text the user typed.
     * @return The filtered list (which the base class doesn't use,
     * but our ViewModel state will update).
     */
    override fun performSearch(query: String): List<Notebook> {
        // We *delegate* the search logic to our ViewModel.
        viewModel.searchNotebooks(query)
        // We return the *current* filtered list from the ViewModel's state.
        return viewModel.uiState.value.filteredNotebooks
    }

    // --- 4. "Contract" for BaseSearchFragment: Get Total Count ---
    /**
     * This is the *fourth* "contract" method. The base class calls this
     * to update the "Showing X of Y" text.
     * @return The *total* number of notebooks, unfiltered.
     */
    override fun getTotalItemCount(): Int {
        // We get the count from our ViewModel's state.
        return viewModel.uiState.value.notebooks.size
    }

    // --- 5. "Contract" for BaseSearchFragment: Restore Original State ---
    /**
     * This is the *fifth* "contract" method. The base class calls this
     * when the user clears the search bar.
     */
    override fun onRestoreOriginalState() {
        // We tell our ViewModel to clear its search query,
        // which will cause the 'uiState' to emit the full list.
        viewModel.searchNotebooks("")
    }

    // --- 6. "Contract" for BaseSearchFragment: Get Item Name ---
    /**
     * This is the *sixth* "contract" method. The base class calls this
     * to get the "pretty name" of the items for the search text
     * (e.g., "1 notebook" vs. "2 notebooks").
     */
    override fun getItemName(): String {
        return if (searchResultsCount == 1) "notebook" else "notebooks"
    }

    // --- Main UI Observer ---

    /**
     * This is the *heart* of the fragment's UI logic.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     *
     * This block will re-run *every time* the 'uiState' changes.
     */
    private fun observeNotebooks() {
        // 'viewLifecycleOwner.lifecycleScope' is the *safe* scope to use
        // in Fragments. It's automatically cancelled in 'onDestroyView'.
        viewLifecycleOwner.lifecycleScope.launch {
            // 'collectLatest' ensures we only process the *newest* state
            // if states are emitted very quickly.
            viewModel.uiState.collectLatest { state ->
                // --- A. Handle Loading (if we had one) ---
                // (Our layout doesn't have a progress bar, so this is commented out)
                // binding.progressBar.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                // --- B. Handle Errors ---
                // The 'state.error' is a "single-event" value.
                // 'let' runs this block *only if* 'state.error' is not null.
                state.error?.let { error ->
                    showError(error) // Show the error toast
                    viewModel.clearError() // Tell the ViewModel the error has been "handled"
                }

                // --- C. Update the List ---
                // 'submitList' is the 'ListAdapter's main function.
                // It takes the new list, runs the 'DiffUtil' in the
                // background, and animates the changes.
                adapter.submitList(state.filteredNotebooks)

                // --- D. Update the Search Text ---
                // We update the 'searchResultsCount' (a property in the base class)
                searchResultsCount = state.filteredNotebooks.size
                // We call 'updateSearchResults()' (a function in the base class)
                // to tell it to refresh its "Showing X of Y" text.
                updateSearchResults()
            }
        }
    }

    // --- UI Helper Functions ---

    /**
     * A private helper to show an error 'Toast' (a small pop-up).
     */
    private fun showError(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    /**
     * A private helper to build and launch the Android "Share" sheet.
     */
    private fun shareNotebook(notebook: Notebook) {
        val title = notebook.name.ifBlank { "Untitled Notebook" }
        val description = notebook.description
        val appName = getString(R.string.app_name)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Notebook: ").append(title).append('\n')
        if (description.isNotBlank()) {
            sb.append("Description: ").append(description).append('\n')
        }
        sb.append("Notes: ").append(notebook.noteCount).append('\n')
        sb.append('\n').append("Sent from ").append(appName)

        // 2. Create the 'ACTION_SEND' Intent
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        // 3. Start the Chooser
        startActivity(Intent.createChooser(shareIntent, "Share Notebook"))
    }

    /**
     * A private helper to show a confirmation dialog before deleting.
     */
    private fun showDeleteConfirmation(notebook: Notebook) {
        val notebookTitle = notebook.name.ifBlank { "Untitled Notebook" }
        // Use 'AlertDialog.Builder' to create a standard pop-up dialog
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🗑️ Delete Notebook")
            .setMessage("Are you sure you want to delete \"$notebookTitle\"?")
            // "Delete" button
            .setPositiveButton("Delete") { _, _ ->
                // On click, launch a coroutine to call the ViewModel's
                // 'suspend' delete function.
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteNotebook(notebook)
                }
            }
            // "Cancel" button (does nothing)
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Overriding 'onResume'.
     */
    override fun onResume() {
        super.onResume()
        // We don't need to do anything here because our 'observeNotebooks'
        // 'Flow' is lifecycle-aware and will automatically resume
        // and provide the latest data.
    }
}