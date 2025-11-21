package com.example.everlite.ui.organizations

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.everlite.R
import com.example.everlite.data.model.Organization
import com.example.everlite.databinding.FragmentOrganizationsBinding
import com.example.everlite.ui.adapters.OrganizationAdapter
import com.example.everlite.ui.base.BaseSearchFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class OrganizationsFragment : BaseSearchFragment<Organization, FragmentOrganizationsBinding>() {

    private lateinit var adapter: OrganizationAdapter
    private val viewModel: OrganizationsViewModel by viewModels()

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentOrganizationsBinding {
        return FragmentOrganizationsBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupFab()
        observeUiState()
    }

    private fun setupFab() {
        binding.fabAdd.setOnClickListener { navigateToOrganizationEditor() }
    }

    override fun setupRecyclerView() {
        adapter = OrganizationAdapter(
            onOrganizationClick = { org -> navigateToOrganizationEditor(org.id) },
            onOrganizationLongClick = { org -> showDeleteConfirmation(org) },
            onOrganizationEdit = { org -> navigateToOrganizationEditor(org.id) },
            onOrganizationShare = { org -> shareOrganization(org) },
            onOrganizationDelete = { org -> showDeleteConfirmation(org) },

            // ✅ Wire up Download Callback
            onOrganizationDownloadPdf = { org ->
                viewModel.downloadOrganizationPdf(org)
            }
        )

        binding.rvOrganizations.layoutManager = LinearLayoutManager(requireContext())
        binding.rvOrganizations.adapter = adapter
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    state.error?.let { error ->
                        showError(error)
                        viewModel.clearError()
                    }

                    // ✅ Handle Success Message
                    state.successMessage?.let { msg ->
                        val snackbar = Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                        viewModel.clearSuccessMessage()
                    }

                    adapter.submitList(state.filteredOrganizations)
                    searchResultsCount = state.filteredOrganizations.size
                    updateSearchResults()
                }
            }
        }
    }

    // ... (Rest of the file remains unchanged) ...

    override fun performSearch(query: String): List<Organization> {
        viewModel.searchOrganizations(query)
        return viewModel.uiState.value.filteredOrganizations
    }

    override fun getTotalItemCount() = viewModel.uiState.value.organizations.size
    override fun getItemName() = if (searchResultsCount == 1) "organization" else "organizations"
    override fun onRestoreOriginalState() { viewModel.searchOrganizations("") }

    private fun navigateToOrganizationEditor(organizationId: Long = 0L) {
        val action = OrganizationsFragmentDirections.actionOrganizationsToOrganizationEditor(organizationId)
        findNavController().navigate(action)
    }

    private fun showDeleteConfirmation(organization: Organization) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete?")
            .setMessage(getString(R.string.are_you_sure_delete_organization, organization.name))
            .setPositiveButton(R.string.delete) { _, _ -> deleteOrganization(organization) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun shareOrganization(org: Organization) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Organization: ${org.name}")
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share)))
    }

    private fun deleteOrganization(organization: Organization) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.deleteOrganization(organization)
                Snackbar.make(binding.root, "Deleted", Snackbar.LENGTH_SHORT).show()
            } catch (e: Exception) {
                showError("Failed to delete")
            }
        }
    }

    private fun showError(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}