package com.example.everlite.ui.organizations
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle // The modern, lifecycle-safe way to collect Flows
import androidx.media3.common.C
import androidx.navigation.fragment.findNavController // For navigation
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.everlite.R
import com.example.everlite.data.model.Organization
import com.example.everlite.databinding.FragmentOrganizationsBinding // This fragment's specific ViewBinding
import com.example.everlite.ui.adapters.OrganizationAdapter
import com.example.everlite.ui.base.BaseSearchFragment // <-- This fragment's "template"
import com.google.android.material.dialog.MaterialAlertDialogBuilder // Modern Material dialog
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

/**
 * [OrganizationsFragment]
 *
 * This Fragment displays a list of all the user's [Organization] items.
 *
 * It is a "concrete implementation" of the [BaseSearchFragment].
 * This means 'BaseSearchFragment' provides the search bar and keyboard logic,
 * and this fragment "plugs in" the specific content (the organizations list)
 * and the ViewModel (OrganizationsViewModel).
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use 'by viewModels()'.
@AndroidEntryPoint
// 1. We declare that we are extending 'BaseSearchFragment'.
// 2. We provide the "generic types" it needs:
//    T = Organization (This is the *data* we are searching)
//    VB = FragmentOrganizationsBinding (This is the *layout* for our content)
class OrganizationsFragment : BaseSearchFragment<Organization, FragmentOrganizationsBinding>() {

    // --- Properties ---

    // 'lateinit' means "I promise to initialize this before I use it."
    // We initialize it in 'setupRecyclerView()'.
    private lateinit var adapter: OrganizationAdapter

    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: OrganizationsViewModel by viewModels()

    // This property (allOrganizations) is not actively used in this class,
    // as the 'uiState' from the ViewModel is the single source of truth.
    private var allOrganizations = listOf<Organization>()

    // --- 1. "Contract" for BaseSearchFragment: Inflate the Content ---
    /**
     * This is the *first* "contract" method we must implement for [BaseSearchFragment].
     * It tells the base class *which* ViewBinding to inflate for the
     * "content" area (the part below the search bar).
     */
    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentOrganizationsBinding {
        // We return this fragment's specific binding.
        return FragmentOrganizationsBinding.inflate(inflater, container, false)
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners, observe data,
     * and load initial content.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        // 'super.onViewCreated' is CRITICAL. It calls the 'onViewCreated'
        // of 'BaseSearchFragment', which is what sets up the search
        // bar listeners ('setupSearch') and the advanced keyboard scrolling
        // ('enhanceScrolling'). It also calls 'setupRecyclerView()'.
        super.onViewCreated(view, savedInstanceState)

        // Now, we run *this* fragment's specific setup.
        setupFab() // Set up the Floating Action Button
        observeUiState() // Start listening to the ViewModel
    }

    /**
     * A private helper to set up the Floating Action Button.
     */
    private fun setupFab() {
        binding.fabAdd.setOnClickListener {
            // Navigate to the editor in "Create Mode"
            navigateToOrganizationEditor()
        }
    }

    // --- 2. "Contract" for BaseSearchFragment: Set up the RecyclerView ---
    /**
     * This is the *second* "contract" method. The base class calls this
     * inside its 'onViewCreated()' to tell us, "Okay, now set up your list."
     */
    override fun setupRecyclerView() {
        // 1. Initialize our adapter and define all its click callbacks (lambdas)
        adapter = OrganizationAdapter(
            // --- Lambda for Click ---
            onOrganizationClick = { organization ->
                navigateToOrganizationEditor(organization.id) // Go to "Edit Mode"
            },
            // --- Lambda for Long Click ---
            onOrganizationLongClick = { organization ->
                showDeleteConfirmation(organization) // Show delete dialog
            },
            // --- Lambda for Edit Click (from 3-dot menu) ---
            onOrganizationEdit = { organization ->
                navigateToOrganizationEditor(organization.id) // Go to "Edit Mode"
            },
            // --- Lambda for Share Click ---
            onOrganizationShare = { organization ->
                shareOrganization(organization) // Call our share helper
            },
            // --- Lambda for Delete Click ---
            onOrganizationDelete = { organization ->
                showDeleteConfirmation(organization) // Show delete dialog
            }
        )

        // 2. Configure the RecyclerView
        binding.rvOrganizations.layoutManager = LinearLayoutManager(requireContext()) // Standard vertical list
        binding.rvOrganizations.adapter = adapter
    }

    /**
     * This is the *heart* of the fragment's UI logic.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     */
    private fun observeUiState() {
        // 'viewLifecycleOwner.lifecycleScope.launch' is the standard
        // safe way to launch a coroutine in a Fragment.
        viewLifecycleOwner.lifecycleScope.launch {
            // 'repeatOnLifecycle(Lifecycle.State.STARTED)' is the *best practice*
            // for collecting Flows in the UI. It automatically starts
            // collecting when the Fragment is 'STARTED' (visible)
            // and *stops* when it's 'STOPPED' (backgrounded), saving resources
            // and preventing crashes.
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // 'collect' the flow. This block will re-run
                // every time the 'uiState' in the ViewModel changes.
                viewModel.uiState.collect { state ->
                    // --- A. Handle Loading (if we had one) ---
                    // binding.progressBar.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                    // --- B. Handle Errors ---
                    // 'state.error' is a "single-event" value.
                    // 'let' runs this block *only if* 'state.error' is not null.
                    state.error?.let { error ->
                        showError(error) // Show the error Snackbar
                        viewModel.clearError() // Tell the ViewModel the error has been "handled"
                    }

                    // --- C. Update the List ---
                    // 'submitList' is the 'ListAdapter's main function.
                    // It takes the new list, runs the 'DiffUtil' in the
                    // background, and animates the changes.
                    adapter.submitList(state.filteredOrganizations)

                    // --- D. Update the Search Text ---
                    // We update the 'searchResultsCount' (a property in the base class)
                    searchResultsCount = state.filteredOrganizations.size
                    // We call 'updateSearchResults()' (a function in the base class)
                    // to tell it to refresh its "Showing X of Y" text.
                    updateSearchResults()
                }
            }
        }
    }

    // --- 3. "Contract" for BaseSearchFragment: Search Logic ---
    /**
     * This is the *third* "contract" method. The base class calls this
     * when the user types in the search bar.
     */
    override fun performSearch(query: String): List<Organization> {
        // We *delegate* the search logic to our ViewModel.
        viewModel.searchOrganizations(query)
        // We return the *current* filtered list from the ViewModel's state.
        // This is used by the base class to update 'searchResultsCount'.
        return viewModel.uiState.value.filteredOrganizations
    }

    // --- 4. "Contract" for BaseSearchFragment: Get Total Count ---
    /**
     * This is the *fourth* "contract" method. The base class calls this
     * to update the "Showing X of Y" text.
     * @return The *total* number of organizations, unfiltered.
     */
    override fun getTotalItemCount(): Int {
        return viewModel.uiState.value.organizations.size
    }

    // --- 5. "Contract" for BaseSearchFragment: Restore Original State ---
    /**
     * This is the *fifth* "contract" method. The base class calls this
     * when the user clears the search bar.
     */
    override fun onRestoreOriginalState() {
        // We tell our ViewModel to clear its search query,
        // which will cause the 'uiState' to emit the full list.
        viewModel.searchOrganizations("")
    }

    // --- 6. "Contract" for BaseSearchFragment: Get Item Name ---
    /**
     * This is the *sixth* "contract" method. The base class calls this
     * to get the "pretty name" of the items for the search text
     * (e.g., "1 organization" vs. "2 organizations").
     */
    override fun getItemName(): String {
        return if (searchResultsCount == 1) "organization" else "organizations"
    }

    // --- UI Helper Functions ---

    /**
     * A private helper to navigate to the editor screen.
     * This uses the *type-safe* 'OrganizationsFragmentDirections' class
     * that is auto-generated by the Navigation Component.
     *
     * @param organizationId The ID of the org to edit.
     * If 0L (the default), the editor opens in "Create Mode".
     */
    private fun navigateToOrganizationEditor(organizationId: Long = 0L) {
        val action = OrganizationsFragmentDirections.actionOrganizationsToOrganizationEditor(organizationId)
        findNavController().navigate(action)
    }

    /**
     * A private helper to show a confirmation dialog before deleting.
     */
    private fun showDeleteConfirmation(organization: Organization) {
        // Use 'MaterialAlertDialogBuilder' for a modern Material 3 dialog
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("🗑️ Delete Organization")
            // Use a formatted string resource for better translation
            .setMessage(getString(R.string.are_you_sure_delete_organization, organization.name))
            .setNegativeButton(android.R.string.cancel, null) // "Cancel" button
            .setPositiveButton(R.string.delete) { _, _ -> // "Delete" button
                deleteOrganization(organization) // Call our delete helper
            }
            .show()
    }

    /**
     * A private helper to build and launch the Android "Share" sheet.
     */
    private fun shareOrganization(org: Organization) {
        val title = org.name.ifBlank { "Untitled Organization" }
        val appName = getString(R.string.app_name)
        // Safely get the member count, defaulting to 0
        val memberCount = org.memberCount ?: 0

        // Convert the 'organizationType' (e.g., "private") to a
        // user-friendly string (e.g., "Private")
        val privacyText = if (org.organizationType == "private") {
            getString(R.string.private_org)
        } else {
            getString(R.string.public_org)
        }

        // 'getQuantityString' is the correct way to handle plurals
        // (e.g., "1 member" vs. "5 members")
        val memberText = resources.getQuantityString(R.plurals.members_count, memberCount, memberCount)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Organization: ").append(title).append('\n')
        if (org.description.isNotBlank()) {
            sb.append("Description: ").append(org.description).append('\n')
        }
        sb.append(memberText).append(" • ").append(privacyText).append('\n')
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
     * A private helper to call the ViewModel's delete function.
     * This shows a 'Snackbar' on success or failure.
     */
    private fun deleteOrganization(organization: Organization) {
        // Launch a coroutine to call the 'suspend' function
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                // This 'try/catch' is for the *Fragment's* benefit,
                // in case the ViewModel's 'suspend' function
                // re-throws an exception.
                viewModel.deleteOrganization(organization)

                // Show a success message
                Snackbar.make(binding.root, "Organization deleted successfully", Snackbar.LENGTH_SHORT).show()
            } catch (e: Exception) {
                // Show a failure message
                Snackbar.make(binding.root, "Failed to delete organization", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * A simple helper to show an error message in a `Snackbar`.
     */
    private fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}