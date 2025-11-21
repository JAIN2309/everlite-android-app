package com.example.everlite.ui.notes

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.*
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.example.everlite.R
import com.example.everlite.databinding.FragmentNoteEditorBinding
import com.example.everlite.utils.TimeUtils
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class NoteEditorFragment : Fragment() {

    private var _binding: FragmentNoteEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NoteEditorViewModel by viewModels()
    private val args: NoteEditorFragmentArgs by navArgs()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNoteEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar()
        setupClickListeners()
        observeUi()

        // Load note if editing
        if (args.noteId > 0) {
            viewModel.loadNote(args.noteId)
        } else {
            viewModel.createNewNote()
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            if (isNoteModified()) {
                showUnsavedChangesDialog()
            } else {
                findNavController().navigateUp()
            }
        }

        binding.toolbar.inflateMenu(R.menu.menu_note_editor)
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                // ✅ PDF DOWNLOAD LOGIC INTEGRATED HERE
                R.id.action_download_pdf -> {
                    val title = binding.etTitle.text.toString()
                    val content = binding.etContent.text.toString()

                    if (content.isBlank()) {
                        Snackbar.make(binding.root, "Cannot export empty note", Snackbar.LENGTH_SHORT).show()
                    } else {
                        // Call the reusable function in ViewModel
                        viewModel.downloadNoteAsPdf(title, content)
                    }
                    true
                }

                R.id.action_delete -> {
                    showDeleteConfirmation()
                    true
                }

                R.id.action_share -> {
                    shareNote()
                    true
                }

                else -> false
            }
        }
    }

    private fun setupClickListeners() {
        binding.fabSave.setOnClickListener {
            saveNote()
        }
    }

    private fun isNoteModified(): Boolean {
        return binding.etTitle.text?.isNotBlank() == true ||
                binding.etContent.text?.isNotBlank() == true
    }

    private fun saveNote() {
        val title = binding.etTitle.text.toString().trim()
        val content = binding.etContent.text.toString().trim()

        if (title.isEmpty()) {
            binding.etTitle.error = getString(R.string.title_required)
            return
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveNote(title, content)
        }
    }

    private fun showUnsavedChangesDialog() {
        val noteTitle = binding.etTitle.text?.toString()?.trim()?.ifEmpty { "Untitled Note" }
            ?: "Untitled Note"

        AlertDialog.Builder(requireContext())
            .setTitle("💾 Save \"$noteTitle\"?")
            .setMessage("You have unsaved changes in this note.\n\nWhat would you like to do?")
            .setPositiveButton("💾 Save & Exit") { _, _ ->
                saveNote()
            }
            .setNegativeButton("🗑️ Discard") { _, _ ->
                findNavController().navigateUp()
            }
            .setNeutralButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    private fun shareNote() {
        val title =
            binding.etTitle.text?.toString()?.ifBlank { getString(R.string.untitled) } ?: getString(
                R.string.untitled
            )
        val content = binding.etContent.text?.toString().orEmpty()
        val appName = getString(R.string.app_name)

        val sb = StringBuilder()
            .append("Note Title: ").append(title).append('\n')
        if (content.isNotBlank()) {
            sb.append("Note Content: ").append(content).append('\n')
        }
        sb.append('\n').append("Sent from ").append(appName)

        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_note)))
    }

    private fun showDeleteConfirmation() {
        val noteTitle =
            binding.etTitle.text?.toString()?.trim()?.ifEmpty { getString(R.string.untitled) }
                ?: getString(R.string.untitled)

        AlertDialog.Builder(requireContext())
            .setTitle("Delete \"$noteTitle\"")
            .setMessage("Are you sure you want to delete this note?\n\nThis action cannot be undone.")
            .setPositiveButton("Yes, Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteNote()
                }
            }
            .setNegativeButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show()
    }

    private fun observeUi() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                when (state) {
                    is NoteEditorUiState.Loading -> {
                        binding.progressBar.isVisible = true
                    }

                    is NoteEditorUiState.Loaded -> {
                        binding.progressBar.isVisible = false
                        binding.toolbar.title =
                            if (state.isNewNote) getString(R.string.add_note) else getString(R.string.edit_note)
                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible =
                            !state.isNewNote
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible =
                            !state.isNewNote

                        // Ensure download button is visible
                        binding.toolbar.menu.findItem(R.id.action_download_pdf)?.isVisible = true

                        if (binding.etTitle.text?.toString() != state.title)
                            binding.etTitle.setText(state.title)

                        if (binding.etContent.text?.toString() != state.content)
                            binding.etContent.setText(state.content)

                        // Show timestamp for existing notes
                        if (!state.isNewNote) {
                            val timeText = if (state.updatedAt != null && state.createdAt != null) {
                                if (state.updatedAt > state.createdAt) {
                                    "Updated ${TimeUtils.formatSmartTime(state.updatedAt)}"
                                } else {
                                    "Created ${TimeUtils.formatSmartTime(state.createdAt)}"
                                }
                            } else {
                                "Created ${TimeUtils.formatSmartTime(System.currentTimeMillis())}"
                            }
                            binding.tvTimestamp.text = timeText
                            binding.tvTimestamp.visibility = View.VISIBLE
                        } else {
                            binding.tvTimestamp.visibility = View.GONE
                        }
                    }

                    is NoteEditorUiState.Saved -> {
                        binding.progressBar.isVisible = false
                        val snackbar =
                            Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(
                            ContextCompat.getColor(requireContext(), R.color.success)
                        )
                        snackbar.setTextColor(
                            ContextCompat.getColor(requireContext(), android.R.color.white)
                        )
                        snackbar.show()
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    is NoteEditorUiState.Deleted -> {
                        binding.progressBar.isVisible = false
                        val snackbar =
                            Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(
                            ContextCompat.getColor(requireContext(), R.color.success)
                        )
                        snackbar.setTextColor(
                            ContextCompat.getColor(requireContext(), android.R.color.white)
                        )
                        snackbar.show()
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    is NoteEditorUiState.Error -> {
                        binding.progressBar.isVisible = false
                        val snackbar =
                            Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG)
                        snackbar.setBackgroundTint(
                            ContextCompat.getColor(requireContext(), R.color.error)
                        )
                        snackbar.setTextColor(
                            ContextCompat.getColor(requireContext(), android.R.color.white)
                        )
                        snackbar.show()
                    }

                    // ✅ Handle PDF Export Success
                    is NoteEditorUiState.PdfExported -> {
                        binding.progressBar.isVisible = false
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG)
                        // Use teal or success color for visual feedback
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                    }
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}