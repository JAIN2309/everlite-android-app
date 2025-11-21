package com.example.everlite.ui.notebooks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.GridLayoutManager
import com.example.everlite.R
import com.example.everlite.data.model.Notebook
import com.example.everlite.databinding.FragmentNotebooksBinding
import com.example.everlite.ui.adapters.NotebookAdapter
import com.example.everlite.ui.base.BaseSearchFragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import dagger.hilt.android.AndroidEntryPoint
import com.google.android.material.snackbar.Snackbar

@AndroidEntryPoint
class NotebooksFragment : BaseSearchFragment<Notebook, FragmentNotebooksBinding>() {

    private lateinit var adapter: NotebookAdapter
    private val viewModel: NotebooksViewModel by viewModels()

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentNotebooksBinding {
        return FragmentNotebooksBinding.inflate(inflater, container, false)
    }

    override fun setupRecyclerView() {
        adapter = NotebookAdapter(
            onNotebookClick = { nb ->
                val args = android.os.Bundle().apply { putLong("notebookId", nb.id) }
                findNavController().navigate(R.id.notebookEditorFragment, args)
            },
            onNotebookEdit = { nb ->
                val args = android.os.Bundle().apply { putLong("notebookId", nb.id) }
                findNavController().navigate(R.id.notebookEditorFragment, args)
            },
            onNotebookShare = { nb -> shareNotebook(nb) },
            onNotebookDelete = { nb -> showDeleteConfirmation(nb) },

            // ✅ Connect Download Action
            onNotebookDownloadPdf = { nb ->
                viewModel.downloadNotebookPdf(nb)
            }
        )

        binding.rvNotebooks.layoutManager = GridLayoutManager(context, 2)
        binding.rvNotebooks.adapter = adapter
        observeNotebooks()
    }

    private fun observeNotebooks() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                state.error?.let { error ->
                    showError(error)
                    viewModel.clearError()
                }

                // ✅ Show Success Message
                state.successMessage?.let { msg ->
                    val snackbar = Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG)
                    snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                    snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                    snackbar.show()
                    viewModel.clearSuccessMessage()
                }

                adapter.submitList(state.filteredNotebooks)
                searchResultsCount = state.filteredNotebooks.size
                updateSearchResults()
            }
        }
    }

    // ... (Rest of the file: performSearch, getTotalItemCount, etc. remain same) ...

    override fun performSearch(query: String): List<Notebook> {
        viewModel.searchNotebooks(query)
        return viewModel.uiState.value.filteredNotebooks
    }

    override fun getTotalItemCount() = viewModel.uiState.value.notebooks.size
    override fun getItemName() = if (searchResultsCount == 1) "notebook" else "notebooks"
    override fun onRestoreOriginalState() { viewModel.searchNotebooks("") }

    private fun showError(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun shareNotebook(notebook: Notebook) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Notebook: ${notebook.name}")
        }
        startActivity(Intent.createChooser(intent, "Share"))
    }

    private fun showDeleteConfirmation(notebook: Notebook) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete?")
            .setPositiveButton("Delete") { _, _ -> viewLifecycleOwner.lifecycleScope.launch { viewModel.deleteNotebook(notebook) } }
            .setNegativeButton("Cancel", null)
            .show()
    }
}