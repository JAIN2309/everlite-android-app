package com.example.everlite.ui.notebooks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog // For building confirmation dialogs
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.lifecycleScope // For launching coroutines tied to the fragment's lifecycle
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.databinding.FragmentNotebookEditorBinding // ViewBinding
import com.example.everlite.utils.TimeUtils // Your custom time formatting utility
import com.google.android.material.snackbar.Snackbar // For showing success/error messages
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest // A flow collector that only gets the latest value
import kotlinx.coroutines.launch

/**
 * [NotebookEditorFragment]
 *
 * This Fragment is the screen for both **creating** a new notebook and
 * **editing** an existing one. It acts as the "View" in an MVVM pattern.
 *
 * - It gets its 'notebookId' from navigation arguments.
 * - If 'notebookId' is 0, it's in "Create Mode".
 * - If 'notebookId' > 0, it's in "Edit Mode".
 * - It uses [NotebookEditorViewModel] to handle all business logic (saving, loading, deleting).
 * - It observes [NotebookEditorUiState] to update the UI.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use '@Inject' and 'by viewModels()'.
@AndroidEntryPoint
class NotebookEditorFragment : Fragment() {

    // --- ViewBinding ---
    // This is the standard, memory-safe way to use ViewBinding in Fragments.
    // '_binding' is nullable and is cleared in 'onDestroyView'.
    private var _binding: FragmentNotebookEditorBinding? = null
    // 'binding' is a non-null "getter" that we use everywhere else.
    // The '!!' is safe because we only use it between 'onCreateView' and 'onDestroyView'.
    private val binding get() = _binding!!

    // --- ViewModel ---
    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: NotebookEditorViewModel by viewModels()

    // --- State ---
    // This variable will hold the ID of the notebook we are editing.
    // It defaults to 0, which we treat as "Create Mode".
    private var notebookId: Long = 0L

    /**
     * Called to create the Fragment's view hierarchy.
     * This is where we "inflate" the XML layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // 1. Inflate the layout using ViewBinding
        _binding = FragmentNotebookEditorBinding.inflate(inflater, container, false)
        // 2. Return the root view of the binding
        return binding.root
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners, observe data,
     * and load initial content.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // 1. Set up the Toolbar (back button, menu)
        setupToolbar()

        // 2. Set up other click listeners (like the FAB)
        setupClickListeners()

        // 3. Start observing the ViewModel's UI state
        observeUi()

        // 4. Load the data. This is the "entry point" logic.
        // Get the 'notebookId' from the navigation arguments.
        // The '?: 0L' is the "elvis operator" - it provides 0 as a default if the arg is missing.
        notebookId = arguments?.getLong("notebookId") ?: 0L

        if (notebookId > 0) {
            // "Edit Mode": We have a real ID, so tell the ViewModel to load it.
            viewModel.loadNotebook(notebookId)
        } else {
            // "Create Mode": The ID is 0, so tell the ViewModel to set up a new, blank state.
            viewModel.createNewNotebook()
        }
    }

    /**
     * Configures the Toolbar, its navigation (back) icon, and its menu.
     */
    private fun setupToolbar() {
        // Set the click listener for the "up" (back) arrow
        binding.toolbar.setNavigationOnClickListener {
            if (isNotebookModified()) {
                // If the user has typed text, show the "Unsaved Changes" dialog.
                showUnsavedChangesDialog()
            } else {
                // If no changes, just navigate back up the stack.
                findNavController().navigateUp()
            }
        }

        // Inflate the menu resource (e.g., 'Delete' and 'Share' icons)
        binding.toolbar.inflateMenu(R.menu.menu_notebook_editor)

        // Set the listener for when a menu item (e.g., 'Delete') is clicked.
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_delete -> {
                    showDeleteConfirmation() // Show a safety dialog
                    true // 'true' means we "consumed" the click
                }
                R.id.action_share -> {
                    shareNotebook() // Show the Android share sheet
                    true
                }
                else -> false // 'false' means we didn't handle the click
            }
        }
    }

    /**
     * Sets up click listeners for other views (e.g., FABs).
     */
    private fun setupClickListeners() {
        // Set the click listener for the "Save" Floating Action Button
        binding.fabSaveNotebook.setOnClickListener {
            saveNotebook()
        }
    }

    /**
     * A simple "dirty check" to see if the user has unsaved changes.
     * @return 'true' if the name or description fields are not blank.
     */
    private fun isNotebookModified(): Boolean {
        // A more advanced check would compare this to the *original* loaded data.
        // For this app, just checking if fields are non-blank is a good, simple solution.
        return binding.etName.text?.isNotBlank() == true ||
                binding.etDescription.text?.isNotBlank() == true
    }

    /**
     * Gathers data from the UI, validates it, and tells the ViewModel to save.
     */
    private fun saveNotebook() {
        // 1. Get the text from the UI fields and 'trim()' whitespace.
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        // 2. --- Validation ---
        // If the name is empty, show an error on the 'EditText' and stop.
        if (name.isEmpty()) {
            binding.etName.error = getString(R.string.title_required)
            return // 'return' stops the saveNotebook() function here.
        }

        // 3. --- Delegate to ViewModel ---
        // The Fragment doesn't know *how* to save. It just collects the
        // user's intent and tells the ViewModel to handle the business logic.
        // We launch a coroutine in the 'lifecycleScope' to call the 'suspend' function.
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveNotebook(name, description)
        }
    }

    /**
     * Shows a standard 'AlertDialog' to ask the user what to do with unsaved changes.
     */
    private fun showUnsavedChangesDialog() {
        val notebookName = binding.etName.text?.toString()?.trim()?.ifEmpty { "Untitled Notebook" }
            ?: "Untitled Notebook"

        AlertDialog.Builder(requireContext())
            .setTitle("💾 Save \"$notebookName\"?")
            .setMessage("You have unsaved changes in this notebook.\n\nWhat would you like to do?")
            // "Save & Exit": Saves the notebook, which (on success) will navigate back.
            .setPositiveButton("💾 Save & Exit") { _, _ ->
                saveNotebook()
            }
            // "Discard": Ignores changes and navigates back.
            .setNegativeButton("🗑️ Discard") { _, _ ->
                findNavController().navigateUp()
            }
            // "Cancel": Closes the dialog and does nothing.
            .setNeutralButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_info) // Standard Android icon
            .show()
    }

    /**
     * Shows a standard 'AlertDialog' to confirm a destructive action (delete).
     */
    private fun showDeleteConfirmation() {
        val notebookName = binding.etName.text?.toString()?.trim()?.ifEmpty { getString(R.string.untitled) }
            ?: getString(R.string.untitled)

        AlertDialog.Builder(requireContext())
            .setTitle("Delete \"$notebookName\"")
            .setMessage("Are you sure you want to delete this notebook?\n\nThis action cannot be undone.")
            // "Yes, Delete": Tells the ViewModel to delete the notebook.
            .setPositiveButton("Yes, Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteNotebook()
                }
            }
            // "Cancel": Closes the dialog and does nothing.
            .setNegativeButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_alert) // Standard Android icon
            .show()
    }

    /**
     * This is the *most important function* in the Fragment.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     *
     * The 'when (state)' block acts as a state machine, updating the
     * UI to match the current state.
     */
    private fun observeUi() {
        // We launch in 'lifecycleScope' so this coroutine is
        // automatically cancelled when the Fragment is destroyed.
        viewLifecycleOwner.lifecycleScope.launch {
            // 'collectLatest' is smart: if a new state comes in quickly,
            // it cancels the *previous* block and only runs for the *latest* state.
            viewModel.uiState.collectLatest { state ->
                // 'when' is Kotlin's powerful version of 'switch'
                when (state) {

                    // --- State 1: Loading ---
                    is NotebookEditorUiState.Loading -> {
                        // (You would show a progress bar here if needed)
                        // binding.progressBar.isVisible = true
                    }

                    // --- State 2: Loaded ---
                    // The main state. The ViewModel has loaded the data (or
                    // is presenting a new notebook) and is telling the UI to display it.
                    is NotebookEditorUiState.Loaded -> {
                        // (You would hide the progress bar here)
                        // binding.progressBar.isVisible = false

                        // --- Smart Text Setting ---
                        // We check 'if (binding.etName.text.toString() != state.name)'
                        // This is a CRITICAL optimization. If we just called
                        // 'etName.setText(state.name)' every time, it would
                        // reset the user's cursor to the beginning of the
                        // text on *every single keystroke*.
                        // This 'if' check prevents that.
                        if (binding.etName.text.toString() != state.name) {
                            binding.etName.setText(state.name)
                        }
                        if (binding.etDescription.text.toString() != state.description) {
                            binding.etDescription.setText(state.description)
                        }

                        // --- Update Toolbar ---
                        // 'Delete' and 'Share' are only visible in "Edit Mode"
                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewNotebook
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewNotebook
                        // Set the title ("Add Notebook" or "Edit Notebook")
                        binding.toolbar.title = if (state.isNewNotebook) getString(R.string.add_notebook)
                        else getString(R.string.edit_notebook)

                        // --- Show Timestamp ---
                        if (!state.isNewNotebook) {
                            // Format a "smart" timestamp
                            val timeText = if (state.updatedAt != null && state.createdAt != null) {
                                if (state.updatedAt > state.createdAt) {
                                    "Updated ${TimeUtils.formatSmartTime(state.updatedAt)}"
                                } else {
                                    "Created ${TimeUtils.formatSmartTime(state.createdAt)}"
                                }
                            } else {
                                // Fallback for any partial data
                                "Created ${TimeUtils.formatSmartTime(System.currentTimeMillis())}"
                            }
                            binding.tvTimestamp.text = timeText
                            binding.tvTimestamp.visibility = View.VISIBLE
                        } else {
                            // Hide timestamp for new notebooks
                            binding.tvTimestamp.visibility = View.GONE
                        }

                        // Update our local 'notebookId' in case this is
                        // a newly created notebook and the ViewModel
                        // is telling us its new ID.
                        notebookId = state.id
                    }

                    // --- State 3: Saved ---
                    // The ViewModel is telling us the save was successful.
                    is NotebookEditorUiState.Saved -> {
                        // Show a green "success" snackbar
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()

                        // Wait 1.5 seconds (so the user can *see* the snackbar)
                        // and *then* navigate back.
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    // --- State 4: Deleted ---
                    // The ViewModel is telling us the delete was successful.
                    is NotebookEditorUiState.Deleted -> {
                        // Show a green "success" snackbar
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()

                        // Wait 1.5 seconds and then navigate back.
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    // --- State 5: Error ---
                    // The ViewModel is telling us something went wrong.
                    is NotebookEditorUiState.Error -> {
                        // Show a red "error" snackbar
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.error))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                    }
                }
            }
        }
    }

    /**
     * Gathers the current notebook data and opens the standard Android share sheet.
     */
    private fun shareNotebook() {
        // Get the current text from the UI
        val name = binding.etName.text?.toString()?.ifBlank { getString(R.string.untitled) } ?: getString(R.string.untitled)
        val description = binding.etDescription.text?.toString().orEmpty()
        val appName = getString(R.string.app_name)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Notebook Name: ").append(name).append('\n')
        if (description.isNotBlank()) {
            sb.append("Notebook Description: ").append(description).append('\n')
        }
        sb.append('\n').append("Sent from ").append(appName)

        // 2. Create the 'ACTION_SEND' Intent
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        // 3. Start the Chooser
        // 'Intent.createChooser' shows the "Share with..." dialog
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share)))
    }

    /**
     * --- CRITICAL: Memory Leak Prevention ---
     *
     * Called when the Fragment's view is being destroyed.
     * We *must* set '_binding' to 'null' here. This breaks the
     * binding's reference to the (now destroyed) view, preventing
     * a memory leak.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}