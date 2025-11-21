package com.example.everlite.ui.tasks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.everlite.data.model.Task
import com.example.everlite.databinding.FragmentTasksBinding
import com.example.everlite.ui.adapters.TaskAdapter
import com.example.everlite.ui.base.BaseSearchFragment
import dagger.hilt.android.AndroidEntryPoint
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import androidx.navigation.fragment.findNavController
import androidx.core.os.bundleOf
import com.example.everlite.R
import com.google.android.material.snackbar.Snackbar // ✅ Import
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter

@AndroidEntryPoint
class TasksFragment : BaseSearchFragment<Task, FragmentTasksBinding>() {
    private lateinit var adapter: TaskAdapter
    private val viewModel: TasksViewModel by viewModels()

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentTasksBinding {
        return FragmentTasksBinding.inflate(inflater, container, false)
    }

    override fun setupRecyclerView() {
        adapter = TaskAdapter(
            onToggle = { taskId, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val task = viewModel.uiState.value.tasks.find { it.id == taskId }
                    task?.let { viewModel.toggleTaskCompleted(it) }
                }
            },
            onOpen = { task ->
                val args = bundleOf("taskId" to task.id)
                findNavController().navigate(R.id.taskEditorFragment, args)
            },
            onEdit = { task ->
                val args = bundleOf("taskId" to task.id)
                findNavController().navigate(R.id.taskEditorFragment, args)
            },
            onShare = { task -> shareTask(task) },
            onDelete = { task -> showDeleteConfirmation(task) },

            // ✅ PDF Download Handler
            onDownloadPdf = { task ->
                viewModel.downloadTaskPdf(task)
            }
        )

        binding.rvTasks.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTasks.adapter = adapter

        binding.btnToggleAdvancedView.setOnClickListener {
            viewModel.toggleAdvancedView()
        }

        observeTasks()
    }

    private fun observeTasks() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.uiState.collectLatest { state ->
                // Error handling
                state.error?.let { error ->
                    showError(error)
                    viewModel.clearError()
                }

                // ✅ Success Message Handling
                state.successMessage?.let { msg ->
                    val snackbar = Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG)
                    snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                    snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                    snackbar.show()
                    viewModel.clearSuccessMessage()
                }

                adapter.submitList(state.filteredTasks)
                searchResultsCount = state.filteredTasks.size
                updateSearchResults()

                // Advanced View Update
                binding.layoutAdvancedView.visibility = if (state.isAdvancedViewVisible) View.VISIBLE else View.GONE
                binding.btnToggleAdvancedView.text = if (state.isAdvancedViewVisible) "Close Advanced View" else "Advanced View"

                binding.tvTotalTasks.text = "${state.totalTaskCount}"
                binding.tvNotStartedTasks.text = "${state.notStartedCount}"
                binding.tvInProgressTasks.text = "${state.inProgressCount}"
                binding.tvCompletedTasks.text = "${state.completedCount}"

                if (state.isAdvancedViewVisible) {
                    setupPieChart(state)
                }
            }
        }
    }

    // ... (Rest of the file: performSearch, getTotalItemCount, setupPieChart, shareTask, etc.) ...
    // (These remain unchanged from your existing code)

    override fun performSearch(query: String): List<Task> {
        viewModel.searchTasks(query)
        return viewModel.uiState.value.filteredTasks
    }

    override fun getTotalItemCount() = viewModel.uiState.value.tasks.size
    override fun getItemName() = if (searchResultsCount == 1) "task" else "tasks"
    override fun onRestoreOriginalState() { viewModel.searchTasks("") }

    private fun setupPieChart(state: TasksUiState) {
        val entries = mutableListOf<PieEntry>()
        val colors = mutableListOf<Int>()

        if (state.notStartedCount > 0) {
            entries.add(PieEntry(state.notStartedCount.toFloat(), "Not Started"))
            colors.add(ContextCompat.getColor(requireContext(), R.color.status_not_started))
        }
        if (state.inProgressCount > 0) {
            entries.add(PieEntry(state.inProgressCount.toFloat(), "In Progress"))
            colors.add(ContextCompat.getColor(requireContext(), R.color.status_in_progress))
        }
        if (state.completedCount > 0) {
            entries.add(PieEntry(state.completedCount.toFloat(), "Completed"))
            colors.add(ContextCompat.getColor(requireContext(), R.color.status_completed))
        }

        if (entries.isEmpty()) {
            binding.pieChart.visibility = View.GONE
            return
        }
        binding.pieChart.visibility = View.VISIBLE

        val dataSet = PieDataSet(entries, "Task Status")
        dataSet.colors = colors
        dataSet.valueTextSize = 12f
        val data = PieData(dataSet)
        data.setValueFormatter(PercentFormatter(binding.pieChart))
        data.setValueTextSize(12f)

        binding.pieChart.apply {
            this.data = data
            setUsePercentValues(true)
            description.isEnabled = false
            legend.isEnabled = false
            isDrawHoleEnabled = false
            setEntryLabelColor(android.graphics.Color.BLACK)
            animateY(1000)
            invalidate()
        }
    }

    private fun showError(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    private fun shareTask(task: Task) {
        val title = task.title.ifBlank { "Untitled Task" }
        val description = task.description
        val appName = getString(R.string.app_name)
        val sb = StringBuilder().append("Task: ").append(title).append('\n').append(description)
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        startActivity(Intent.createChooser(shareIntent, "Share Task"))
    }

    private fun showDeleteConfirmation(task: Task) {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Delete Task")
            .setMessage("Delete '${task.title}'?")
            .setPositiveButton("Delete") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch { viewModel.deleteTask(task) }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
}