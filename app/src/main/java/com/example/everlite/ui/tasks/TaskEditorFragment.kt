package com.example.everlite.ui.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.data.model.TaskStatus
import com.example.everlite.databinding.FragmentTaskEditorBinding
import com.example.everlite.utils.TimeUtils
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * [TaskEditorFragment]
 * Handles Creating, Editing, and **Downloading** Tasks.
 */
@AndroidEntryPoint
class TaskEditorFragment : Fragment() {

    private var _binding: FragmentTaskEditorBinding? = null
    private val binding get() = _binding!!

    private val viewModel: TaskEditorViewModel by viewModels()

    private var taskId: Long = 0L
    private var selectedStatus: TaskStatus = TaskStatus.NOT_STARTED
    private var selectedDeadline: Long? = null
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTaskEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupToolbar() // ✅ Updated to include Download handler
        setupClickListeners()
        setupStatusDropdown()
        setupDeadlinePicker()
        observeUi() // ✅ Updated to handle PDF Success state

        taskId = arguments?.getLong("taskId") ?: 0L
        if (taskId > 0) {
            viewModel.loadTask(taskId)
        } else {
            viewModel.createNewTask()
        }
    }

    private fun setupToolbar() {
        binding.toolbar.setNavigationOnClickListener {
            if (isTaskModified()) {
                showUnsavedChangesDialog()
            } else {
                findNavController().navigateUp()
            }
        }

        binding.toolbar.inflateMenu(R.menu.menu_task_editor)
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                // ✅ 1. Handle Download PDF Click
                R.id.action_download_pdf -> {
                    val title = binding.etTitle.text.toString()
                    val desc = binding.etDescription.text.toString()

                    if (title.isBlank()) {
                        binding.etTitle.error = getString(R.string.title_required)
                    } else {
                        // Call ViewModel to generate PDF
                        viewModel.downloadTaskAsPdf(title, desc, selectedStatus.value, selectedDeadline)
                    }
                    true
                }
                R.id.action_delete -> {
                    showDeleteConfirmation()
                    true
                }
                R.id.action_share -> {
                    shareTask()
                    true
                }
                else -> false
            }
        }
    }

    private fun setupClickListeners() {
        binding.fabSaveTask.setOnClickListener { saveTask() }
    }

    private fun saveTask() {
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        if (title.isEmpty()) {
            binding.etTitle.error = getString(R.string.title_required)
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveTask(title, description, selectedStatus.value, selectedDeadline)
        }
    }

    private fun isTaskModified(): Boolean {
        return binding.etTitle.text?.isNotBlank() == true ||
                binding.etDescription.text?.isNotBlank() == true
    }

    private fun showUnsavedChangesDialog() {
        val taskTitle = binding.etTitle.text?.toString()?.trim()?.ifEmpty { "Untitled Task" }
            ?: "Untitled Task"

        AlertDialog.Builder(requireContext())
            .setTitle("💾 Save \"$taskTitle\"?")
            .setMessage("You have unsaved changes in this task.\n\nWhat would you like to do?")
            .setPositiveButton("💾 Save & Exit") { _, _ ->
                saveTask()
            }
            .setNegativeButton("🗑️ Discard") { _, _ ->
                findNavController().navigateUp()
            }
            .setNeutralButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    private fun showDeleteConfirmation() {
        val taskTitle = binding.etTitle.text?.toString()?.trim()?.ifEmpty { getString(R.string.untitled) }
            ?: getString(R.string.untitled)

        AlertDialog.Builder(requireContext())
            .setTitle("Delete \"$taskTitle\"")
            .setMessage("Are you sure you want to delete this task?\n\nThis action cannot be undone.")
            .setPositiveButton("Yes, Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteTask()
                }
            }
            .setNegativeButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show()
    }

    private fun setupStatusDropdown() {
        val statusOptions = TaskStatus.values().map { it.displayName }
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, statusOptions)
        binding.actvStatus.setAdapter(adapter)

        binding.actvStatus.setOnItemClickListener { _, _, position, _ ->
            selectedStatus = TaskStatus.values()[position]
        }
    }

    private fun setupDeadlinePicker() {
        binding.etDeadline.setOnClickListener {
            showDateTimePicker()
        }

        binding.etDeadline.setOnLongClickListener {
            selectedDeadline = null
            binding.etDeadline.setText("")
            true
        }
    }

    private fun showDateTimePicker() {
        val calendar = Calendar.getInstance()
        selectedDeadline?.let { calendar.timeInMillis = it }

        DatePickerDialog(
            requireContext(),
            { _, year, month, dayOfMonth ->
                TimePickerDialog(
                    requireContext(),
                    { _, hourOfDay, minute ->
                        calendar.set(year, month, dayOfMonth, hourOfDay, minute)
                        selectedDeadline = calendar.timeInMillis
                        binding.etDeadline.setText(dateTimeFormat.format(Date(selectedDeadline!!)))
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false
                ).show()
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun observeUi() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                when (state) {
                    is TaskEditorUiState.Loading -> { /* Loading... */ }
                    is TaskEditorUiState.Loaded -> {
                        binding.toolbar.title = if (state.isNewTask) getString(R.string.add_task) else getString(R.string.edit_task)
                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewTask
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewTask

                        // Ensure download button is visible
                        binding.toolbar.menu.findItem(R.id.action_download_pdf)?.isVisible = true

                        if (binding.etTitle.text?.toString() != state.title) binding.etTitle.setText(state.title)
                        if (binding.etDescription.text?.toString() != state.description) binding.etDescription.setText(state.description)

                        selectedStatus = TaskStatus.fromValue(state.status ?: TaskStatus.NOT_STARTED.value)
                        binding.actvStatus.setText(selectedStatus.displayName, false)

                        selectedDeadline = state.deadline
                        if (selectedDeadline != null) {
                            binding.etDeadline.setText(dateTimeFormat.format(Date(selectedDeadline!!)))
                        }

                        if (!state.isNewTask) {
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

                        taskId = state.id
                    }
                    is TaskEditorUiState.Saved -> {
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }
                    is TaskEditorUiState.Deleted -> {
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }
                    is TaskEditorUiState.Error -> {
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.error))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                    }

                    // ✅ 2. Handle PDF Success State
                    is TaskEditorUiState.PdfExported -> {
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_LONG)
                        // Use Success Color (Teal/Green)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()
                    }
                }
            }
        }
    }

    private fun shareTask() {
        val title = binding.etTitle.text?.toString()?.ifBlank { getString(R.string.untitled) } ?: getString(R.string.untitled)
        val description = binding.etDescription.text?.toString().orEmpty()
        val appName = getString(R.string.app_name)

        val sb = StringBuilder()
            .append("Task Title: ").append(title).append('\n')
        if (description.isNotBlank()) {
            sb.append("Task Description: ").append(description).append('\n')
        }
        sb.append('\n').append("Sent from ").append(appName)

        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share)))
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}