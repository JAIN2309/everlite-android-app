package com.example.everlite.ui.notes

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat // ✅ Import ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.GridLayoutManager
import com.example.everlite.R
import com.example.everlite.data.model.Note
import com.example.everlite.databinding.FragmentNotesBinding
import com.example.everlite.ui.adapters.NoteAdapter
import com.example.everlite.ui.base.BaseSearchFragment
import com.google.android.material.snackbar.Snackbar // ✅ Import Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class NotesFragment : BaseSearchFragment<Note, FragmentNotesBinding>() {

    private lateinit var adapter: NoteAdapter
    private val viewModel: NotesViewModel by viewModels()

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentNotesBinding {
        return FragmentNotesBinding.inflate(inflater, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupRecyclerView()
        setupObservers()
    }

    private fun setupObservers() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                Log.d("NotesFragment", "UI state updated: ${state.filteredNotes.size} notes")

                binding.progressBar.visibility = if (state.isLoading) View.VISIBLE else View.GONE

                state.error?.let { error ->
                    showError(error)
                    viewModel.clearError()
                }

                // ✅ Handle Success Message (e.g., PDF Saved)
                state.successMessage?.let { msg ->
                    val snackbar = Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG)
                    snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                    snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                    snackbar.show()
                    viewModel.clearSuccessMessage()
                }

                adapter.submitList(state.filteredNotes)
                searchResultsCount = state.filteredNotes.size
                updateSearchResults()
            }
        }
    }

    override fun setupRecyclerView() {
        adapter = NoteAdapter(
            onNoteClick = { note ->
                val args = bundleOf("noteId" to note.id)
                findNavController().navigate(R.id.action_notes_to_noteEditor, args)
            },
            onNoteLongClick = { note, _ ->
                showDeleteConfirmation(note)
            },
            onNoteEdit = { note ->
                val args = bundleOf("noteId" to note.id)
                findNavController().navigate(R.id.action_notes_to_noteEditor, args)
            },
            onNoteShare = { note ->
                shareNote(note)
            },
            onNoteDelete = { note ->
                showDeleteConfirmation(note)
            },
            // ✅ Wire up the Download Callback to the ViewModel
            onNoteDownloadPdf = { note ->
                viewModel.downloadNotePdf(note)
            }
        )

        binding.rvNotes.apply {
            layoutManager = GridLayoutManager(requireContext(), 1)
            this.adapter = this@NotesFragment.adapter
        }
    }

    // ... (Rest of your existing helper functions: showError, shareNote, showDeleteConfirmation) ...

    private fun showError(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun shareNote(note: Note) {
        val title = note.title.ifBlank { getString(R.string.untitled) }
        val content = note.content
        val appName = getString(R.string.app_name)
        val sb = StringBuilder()
            .append("Note Title: ").append(title).append('\n')
        if (content.isNotBlank()) sb.append("Note Content: ").append(content).append('\n')
        sb.append('\n').append("Sent from ").append(appName)
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_note)))
    }

    private fun showDeleteConfirmation(note: Note) {
        val noteTitle = note.title.ifBlank { "Untitled Note" }
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🗑️ Delete Note")
            .setMessage("Are you sure you want to delete \"$noteTitle\"?")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteNote(note)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun performSearch(query: String): List<Note> {
        viewModel.searchNotes(query)
        return viewModel.uiState.value.filteredNotes
    }

    override fun getTotalItemCount(): Int {
        return viewModel.uiState.value.notes.size
    }

    override fun getItemName(): String {
        return if (searchResultsCount == 1) "note" else "notes"
    }

    override fun onRestoreOriginalState() {
        viewModel.searchNotes("")
    }
}