package com.example.everlite.ui.organizations
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog // For building confirmation dialogs
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.databinding.FragmentOrganizationEditorBinding // ViewBinding
import com.example.everlite.utils.TimeUtils // Your custom time formatting utility
import com.google.android.material.snackbar.Snackbar // For showing success/error messages
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest

/**
 * [OrganizationEditorFragment]
 *
 * This Fragment is the screen for both **creating** a new organization and
 * **editing** an existing one. It acts as the "View" in an MVVM pattern.
 *
 * - It gets its 'organizationId' from navigation arguments.
 * - If 'organizationId' is 0, it's in "Create Mode".
 * - If 'organizationId' > 0, it's in "Edit Mode".
 * - It uses [OrganizationEditorViewModel] to handle all business logic (saving, loading, deleting).
 * - It observes [OrganizationEditorUiState] to update the UI.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use '@Inject' and 'by viewModels()'.
@AndroidEntryPoint
class OrganizationEditorFragment : Fragment() {

    // --- ViewBinding ---
    // This is the standard, memory-safe way to use ViewBinding in Fragments.
    private var _binding: FragmentOrganizationEditorBinding? = null
    // 'binding' is a non-null "getter" that we use everywhere else.
    private val binding get() = _binding!!

    // --- ViewModel ---
    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: OrganizationEditorViewModel by viewModels()

    // --- State ---
    // This variable will hold the ID of the organization we are editing.
    // It defaults to 0, which we treat as "Create Mode".
    private var organizationId: Long = 0L

    // Constants for organization type (good practice to avoid "magic strings")
    private val ORG_TYPE_PUBLIC = "public"
    private val ORG_TYPE_PRIVATE = "private"

    /**
     * Called to create the Fragment's view hierarchy.
     * This is where we "inflate" the XML layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOrganizationEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners, observe data,
     * and load initial content.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- Toolbar Setup ---
        // Set the click listener for the "up" (back) arrow
        binding.toolbar.setNavigationOnClickListener {
            if (isOrganizationModified()) {
                // If the user has typed text, show the "Unsaved Changes" dialog.
                showUnsavedChangesDialog()
            } else {
                // If no changes, just navigate back up the stack.
                findNavController().navigateUp()
            }
        }
        // Inflate the menu resource (e.g., 'Delete' and 'Share' icons)
        binding.toolbar.inflateMenu(R.menu.menu_organization_editor)
        // Set the listener for when a menu item (e.g., 'Delete') is clicked.
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_delete -> { showDeleteConfirmation(); true }
                R.id.action_share -> { shareOrganization(); true }
                else -> false // 'false' means we didn't handle the click
            }
        }

        // --- Data Loading ---
        // Get the 'organizationId' from the navigation arguments.
        organizationId = arguments?.getLong("organizationId") ?: 0L
        if (organizationId > 0) {
            // "Edit Mode": We have a real ID, so tell the ViewModel to load it.
            viewModel.loadOrganization(organizationId)
        } else {
            // "Create Mode": The ID is 0, so tell the ViewModel to set up a new, blank state.
            viewModel.createNewOrganization()
        }

        // --- Listeners & Observers ---
        binding.fabSave.setOnClickListener { saveOrganization() }
        observeUiState()
    }

    /**
     * Gathers data from *all* UI fields, validates it, and tells the ViewModel to save.
     */
    private fun saveOrganization() {
        // 1. Get the text from the UI fields and 'trim()' whitespace.
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        // 2. Get the *new* field values.
        // 'toIntOrNull() ?: 0' is a safe way to parse an Int; if the text
        // is empty or invalid, it defaults to 0.
        val memberCount = binding.etMemberCount.text?.toString()?.trim()?.toIntOrNull() ?: 0
        // Check the 'RadioGroup' to see which 'RadioButton' is selected.
        val organizationType = if (binding.rgOrganizationType.checkedRadioButtonId == R.id.rbPrivate) {
            ORG_TYPE_PRIVATE
        } else {
            ORG_TYPE_PUBLIC
        }

        // 3. --- Validation ---
        // If the name is empty, show an error on the 'EditText' and stop.
        if (name.isEmpty()) {
            binding.etName.error = getString(R.string.title_required)
            return // 'return' stops the saveOrganization() function here.
        }

        // 4. --- Delegate to ViewModel ---
        // We launch a coroutine to call the ViewModel's 'suspend' save function.
        viewLifecycleOwner.lifecycleScope.launch {
            // We must pass all the fields to the ViewModel.
            viewModel.saveOrganization(name, description, memberCount, organizationType)
        }
    }

    /**
     * A robust "dirty check" to see if the user has unsaved changes.
     * It compares the *current* UI input to the *original* state
     * that was loaded into the ViewModel.
     */
    private fun isOrganizationModified(): Boolean {
        // Get the last 'Loaded' state from the ViewModel.
        val state = viewModel.uiState.value
        if (state !is OrganizationEditorUiState.Loaded) {
            // If the state isn't 'Loaded' (e.g., it's 'Loading' or 'Error'),
            // we fall back to a simple check: "is any text entered?"
            // This handles the "new organization" case.
            return binding.etName.text?.isNotBlank() == true ||
                    binding.etDescription.text?.isNotBlank() == true ||
                    binding.etMemberCount.text?.isNotBlank() == true
        }

        // --- "Edit Mode" Dirty Check ---
        // We are in the 'Loaded' state, so we can compare the
        // current UI text against the 'state' data we loaded from.

        // 1. Get the current UI values
        val currentMemberCount = binding.etMemberCount.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val currentOrgType = if (binding.rgOrganizationType.checkedRadioButtonId == R.id.rbPrivate) {
            ORG_TYPE_PRIVATE
        } else {
            ORG_TYPE_PUBLIC
        }

        // 2. Compare all fields. If *any* are different, the form is "dirty".
        return binding.etName.text?.toString() != state.name ||
                binding.etDescription.text?.toString() != state.description ||
                currentMemberCount != state.memberCount ||
                currentOrgType != state.organizationType
    }

    /**
     * Shows a standard 'AlertDialog' to ask the user what to do with unsaved changes.
     */
    private fun showUnsavedChangesDialog() {
        val orgName = binding.etName.text?.toString()?.trim()?.ifEmpty { "Untitled Organization" }
            ?: "Untitled Organization"

        AlertDialog.Builder(requireContext())
            .setTitle("💾 Save \"$orgName\"?")
            .setMessage("You have unsaved changes in this organization.\n\nWhat would you like to do?")
            .setPositiveButton("💾 Save & Exit") { _, _ ->
                saveOrganization() // This will save and navigate back via 'observeUiState'
            }
            .setNegativeButton("🗑️ Discard") { _, _ ->
                findNavController().navigateUp() // Just go back
            }
            .setNeutralButton("Cancel", null) // Do nothing
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    /**
     * Shows a standard 'AlertDialog' to confirm a destructive action (delete).
     */
    private fun showDeleteConfirmation() {
        val orgName = binding.etName.text?.toString()?.trim()?.ifEmpty { getString(R.string.untitled) }
            ?: getString(R.string.untitled)

        AlertDialog.Builder(requireContext())
            .setTitle("Delete \"$orgName\"")
            .setMessage("Are you sure you want to delete this organization?\n\nThis action cannot be undone.")
            .setPositiveButton("Yes, Delete") { _, _ ->
                // On click, launch a coroutine to call the ViewModel's
                // 'suspend' delete function.
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteOrganization()
                }
            }
            .setNegativeButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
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
    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 'collectLatest' is smart: if a new state comes in quickly,
            // it cancels the *previous* block and only runs for the *latest* state.
            viewModel.uiState.collectLatest { state ->
                // 'when' is Kotlin's powerful version of 'switch'
                when (state) {

                    // --- State 1: Loading ---
                    // The ViewModel is fetching data.
                    is OrganizationEditorUiState.Loading -> {
                        // (You would show a progress bar here)
                        // binding.progressBar.isVisible = true
                    }

                    // --- State 2: Loaded ---
                    // The main state. The ViewModel has data for us to display.
                    is OrganizationEditorUiState.Loaded -> {
                        // (You would hide a progress bar here)
                        // binding.progressBar.isVisible = false

                        // --- Toolbar setup ---
                        binding.toolbar.title = if (state.isNewOrganization)
                            getString(R.string.add_organization)
                        else
                            getString(R.string.edit_organization)
                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewOrganization
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewOrganization

                        // --- Update input fields ---

                        // ** Smart Text Setting **
                        // This 'if' check is critical. It prevents the
                        // 'setText' from running on every keystroke, which
                        // would reset the user's cursor to the beginning.
                        if (binding.etName.text?.toString() != state.name) binding.etName.setText(state.name)
                        if (binding.etDescription.text?.toString() != state.description) binding.etDescription.setText(state.description)

                        // ** Set new field values **
                        // We convert the 'memberCount' (Int) to a String.
                        // If the count is 0, we set an empty string ""
                        // so the 'EditText' shows a hint, not the number "0".
                        val memberCountText = if (state.memberCount > 0) state.memberCount.toString() else ""
                        if (binding.etMemberCount.text?.toString() != memberCountText) {
                            binding.etMemberCount.setText(memberCountText)
                        }

                        // Set the 'RadioGroup' based on the 'organizationType' string
                        if (state.organizationType == ORG_TYPE_PRIVATE) {
                            binding.rgOrganizationType.check(R.id.rbPrivate)
                        } else {
                            binding.rgOrganizationType.check(R.id.rbPublic)
                        }

                        // Store the ID (in case this is a new org)
                        organizationId = state.id

                        // --- Show Timestamp ---
                        if (!state.isNewOrganization) {
                            // Format a "smart" timestamp (e.g., "Updated 5 min ago")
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
                            // Hide timestamp for new organizations
                            binding.tvTimestamp.visibility = View.GONE
                        }
                    }

                    // --- State 3: Saved ---
                    // The ViewModel is telling us the save was successful.
                    is OrganizationEditorUiState.Saved -> {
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
                    is OrganizationEditorUiState.Deleted -> {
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
                    is OrganizationEditorUiState.Error -> {
                        // Show a red "error" snackbar
                        Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT).show()
                    }

                    // The 'else' case is needed when 'when' is an expression.
                    // Here, it's a statement, but 'else -> Unit' is good practice
                    // to explicitly handle any other states (like 'Loading'
                    // if we don't have a progress bar).
                    else -> Unit
                }
            }
        }
    }

    /**
     * Gathers the current organization data and opens the standard Android share sheet.
     */
    private fun shareOrganization() {
        // Get the current text from the UI
        val name = binding.etName.text?.toString()?.ifBlank { getString(R.string.untitled) } ?: getString(R.string.untitled)
        val description = binding.etDescription.text?.toString().orEmpty()

        // Get new field values for sharing
        val memberCount = binding.etMemberCount.text?.toString()?.trim()
        val orgType = if (binding.rgOrganizationType.checkedRadioButtonId == R.id.rbPublic) "Public" else "Private"

        val appName = getString(R.string.app_name)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Organization Name: ").append(name).append('\n')
        if (description.isNotBlank()) {
            sb.append("Organization Description: ").append(description).append('\n')
        }

        // Add new fields to the share text
        sb.append("Organization Type: ").append(orgType).append('\n')
        if (!memberCount.isNullOrBlank()) {
            sb.append("Member Count: ").append(memberCount).append('\n')
        }

        sb.append('\n').append("Sent from ").append(appName)

        // 2. Create the 'ACTION_SEND' Intent
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        // 3. Start the Chooser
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