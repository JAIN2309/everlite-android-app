package com.example.everlite.ui.organizations

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.databinding.FragmentOrganizationEditorBinding
import com.example.everlite.utils.TimeUtils
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class OrganizationEditorFragment : Fragment() {

    private var _binding: FragmentOrganizationEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: OrganizationEditorViewModel by viewModels()
    private var organizationId: Long = 0L
    private val ORG_TYPE_PRIVATE = "private"
    private val ORG_TYPE_PUBLIC = "public"

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentOrganizationEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()

        binding.fabSave.setOnClickListener { saveOrganization() }

        organizationId = arguments?.getLong("organizationId") ?: 0L
        if (organizationId > 0) {
            viewModel.loadOrganization(organizationId)
        } else {
            viewModel.createNewOrganization()
        }

        observeUiState()
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            if (isOrganizationModified()) showUnsavedChangesDialog() else findNavController().navigateUp()
        }

        binding.toolbar.inflateMenu(R.menu.menu_organization_editor)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                // ✅ Handle PDF Download
                R.id.action_download_pdf -> {
                    val name = binding.etName.text.toString()
                    val desc = binding.etDescription.text.toString()
                    // Parse member count safely
                    val memberCount = binding.etMemberCount.text.toString().toIntOrNull() ?: 0
                    // Determine Type
                    val type = if (binding.rgOrganizationType.checkedRadioButtonId == R.id.rbPrivate) ORG_TYPE_PRIVATE else ORG_TYPE_PUBLIC

                    viewModel.downloadOrganizationAsPdf(name, desc, memberCount, type)
                    true
                }
                R.id.action_delete -> { showDeleteConfirmation(); true }
                R.id.action_share -> { shareOrganization(); true }
                else -> false
            }
        }
    }

    private fun saveOrganization() {
        // ... (Your existing save logic)
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()
        val memberCount = binding.etMemberCount.text?.toString()?.trim()?.toIntOrNull() ?: 0
        val organizationType = if (binding.rgOrganizationType.checkedRadioButtonId == R.id.rbPrivate) ORG_TYPE_PRIVATE else ORG_TYPE_PUBLIC

        if (name.isEmpty()) {
            binding.etName.error = getString(R.string.title_required)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveOrganization(name, description, memberCount, organizationType)
        }
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                when (state) {
                    is OrganizationEditorUiState.Loaded -> {
                        if (binding.etName.text?.toString() != state.name) binding.etName.setText(state.name)
                        if (binding.etDescription.text?.toString() != state.description) binding.etDescription.setText(state.description)

                        val memberCountText = if (state.memberCount > 0) state.memberCount.toString() else ""
                        if (binding.etMemberCount.text?.toString() != memberCountText) binding.etMemberCount.setText(memberCountText)

                        if (state.organizationType == ORG_TYPE_PRIVATE) binding.rgOrganizationType.check(R.id.rbPrivate)
                        else binding.rgOrganizationType.check(R.id.rbPublic)

                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewOrganization
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewOrganization

                        // Ensure download button is visible
                        binding.toolbar.menu.findItem(R.id.action_download_pdf)?.isVisible = true

                        binding.toolbar.title = if (state.isNewOrganization) getString(R.string.add_organization) else getString(R.string.edit_organization)

                        if (!state.isNewOrganization) {
                            binding.tvTimestamp.text = "Created ${TimeUtils.formatSmartTime(state.createdAt ?: System.currentTimeMillis())}"
                            binding.tvTimestamp.visibility = View.VISIBLE
                        } else {
                            binding.tvTimestamp.visibility = View.GONE
                        }
                        organizationId = state.id
                    }
                    is OrganizationEditorUiState.Saved -> {
                        showSnackbar(state.message, R.color.success)
                        binding.root.postDelayed({ findNavController().navigateUp() }, 1500)
                    }
                    is OrganizationEditorUiState.Deleted -> {
                        showSnackbar(state.message, R.color.success)
                        binding.root.postDelayed({ findNavController().navigateUp() }, 1500)
                    }
                    is OrganizationEditorUiState.Error -> {
                        showSnackbar(state.message, R.color.error)
                    }
                    // ✅ Handle PDF Success
                    is OrganizationEditorUiState.PdfExported -> {
                        showSnackbar(state.message, R.color.success)
                    }
                    else -> {}
                }
            }
        }
    }

    private fun showSnackbar(message: String, colorRes: Int) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), colorRes))
        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
        snackbar.show()
    }

    // ... (shareOrganization, isOrganizationModified, showUnsavedChangesDialog, showDeleteConfirmation remain same) ...

    private fun shareOrganization() {
        val name = binding.etName.text.toString()
        val desc = binding.etDescription.text.toString()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Organization: $name\n$desc")
        }
        startActivity(Intent.createChooser(intent, getString(R.string.share)))
    }

    private fun isOrganizationModified(): Boolean {
        return binding.etName.text?.isNotBlank() == true || binding.etDescription.text?.isNotBlank() == true
    }

    private fun showUnsavedChangesDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Unsaved Changes")
            .setMessage("Save changes?")
            .setPositiveButton("Save") { _, _ -> saveOrganization() }
            .setNegativeButton("Discard") { _, _ -> findNavController().navigateUp() }
            .setNeutralButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirmation() {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Organization?")
            .setPositiveButton("Delete") { _, _ -> viewLifecycleOwner.lifecycleScope.launch { viewModel.deleteOrganization() } }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}