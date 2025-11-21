package com.example.everlite.ui.notebooks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.databinding.FragmentNotebookEditorBinding
import com.example.everlite.utils.TimeUtils
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@AndroidEntryPoint
class NotebookEditorFragment : Fragment() {

    private var _binding: FragmentNotebookEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NotebookEditorViewModel by viewModels()
    private var notebookId: Long = 0L

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotebookEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupToolbar()
        setupClickListeners()
        observeUi()

        notebookId = arguments?.getLong("notebookId") ?: 0L
        if (notebookId > 0) {
            viewModel.loadNotebook(notebookId)
        } else {
            viewModel.createNewNotebook()
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            if (isNotebookModified()) showUnsavedChangesDialog() else findNavController().navigateUp()
        }

        binding.toolbar.inflateMenu(R.menu.menu_notebook_editor)
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                // ✅ Handle Download
                R.id.action_download_pdf -> {
                    val name = binding.etName.text.toString()
                    val desc = binding.etDescription.text.toString()
                    viewModel.downloadNotebookAsPdf(name, desc)
                    true
                }
                R.id.action_delete -> { showDeleteConfirmation(); true }
                R.id.action_share -> { shareNotebook(); true }
                else -> false
            }
        }
    }

    private fun setupClickListeners() {
        binding.fabSaveNotebook.setOnClickListener { saveNotebook() }
    }

    private fun isNotebookModified(): Boolean {
        return binding.etName.text?.isNotBlank() == true || binding.etDescription.text?.isNotBlank() == true
    }

    private fun saveNotebook() {
        val name = binding.etName.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        if (name.isEmpty()) {
            binding.etName.error = getString(R.string.title_required)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveNotebook(name, description)
        }
    }

    private fun observeUi() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                when (state) {
                    is NotebookEditorUiState.Loaded -> {
                        if (binding.etName.text.toString() != state.name) binding.etName.setText(state.name)
                        if (binding.etDescription.text.toString() != state.description) binding.etDescription.setText(state.description)

                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewNotebook
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewNotebook

                        // Ensure download is visible
                        binding.toolbar.menu.findItem(R.id.action_download_pdf)?.isVisible = true

                        binding.toolbar.title = if (state.isNewNotebook) getString(R.string.add_notebook) else getString(R.string.edit_notebook)

                        if (!state.isNewNotebook) {
                            val timeText = "Created ${TimeUtils.formatSmartTime(state.createdAt ?: System.currentTimeMillis())}"
                            binding.tvTimestamp.text = timeText
                            binding.tvTimestamp.visibility = View.VISIBLE
                        } else {
                            binding.tvTimestamp.visibility = View.GONE
                        }
                        notebookId = state.id
                    }
                    is NotebookEditorUiState.Saved -> {
                        showSnackbar(state.message, R.color.success)
                        binding.root.postDelayed({ findNavController().navigateUp() }, 1500)
                    }
                    is NotebookEditorUiState.Deleted -> {
                        showSnackbar(state.message, R.color.success)
                        binding.root.postDelayed({ findNavController().navigateUp() }, 1500)
                    }
                    is NotebookEditorUiState.Error -> {
                        showSnackbar(state.message, R.color.error)
                    }
                    // ✅ Handle Success
                    is NotebookEditorUiState.PdfExported -> {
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

    // ... (showUnsavedChangesDialog, showDeleteConfirmation, shareNotebook remain same) ...
    private fun showUnsavedChangesDialog() {
        AlertDialog.Builder(requireContext())
            .setTitle("Unsaved Changes")
            .setMessage("Save changes?")
            .setPositiveButton("Save") { _, _ -> saveNotebook() }
            .setNegativeButton("Discard") { _, _ -> findNavController().navigateUp() }
            .setNeutralButton("Cancel", null)
            .show()
    }

    private fun showDeleteConfirmation() {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Notebook?")
            .setMessage("This cannot be undone.")
            .setPositiveButton("Delete") { _, _ -> viewLifecycleOwner.lifecycleScope.launch { viewModel.deleteNotebook() } }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun shareNotebook() {
        val name = binding.etName.text.toString()
        val desc = binding.etDescription.text.toString()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Notebook: $name\n$desc")
        }
        startActivity(Intent.createChooser(intent, "Share"))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}