package com.example.everlite.ui.tasks

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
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
import androidx.core.os.bundleOf
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.everlite.R
import com.example.everlite.data.model.Task
import com.example.everlite.databinding.FragmentTasksBinding
import com.example.everlite.ui.adapters.TaskAdapter
import com.example.everlite.ui.base.BaseSearchFragment
import com.github.mikephil.charting.animation.Easing
import com.github.mikephil.charting.components.Legend
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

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
            onDownloadPdf = { task -> viewModel.downloadTaskPdf(task) }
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
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->

                    state.error?.let { error ->
                        showError(error)
                        viewModel.clearError()
                    }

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

                    // Advanced View UI
                    binding.layoutAdvancedView.visibility = if (state.isAdvancedViewVisible) View.VISIBLE else View.GONE
                    binding.btnToggleAdvancedView.text = if (state.isAdvancedViewVisible) "Close Stats" else "View Stats"

                    if (state.isAdvancedViewVisible) {
                        binding.tvTotalTasks.text = "${state.totalTaskCount}"
                        binding.tvNotStartedTasks.text = "${state.notStartedCount}"
                        binding.tvInProgressTasks.text = "${state.inProgressCount}"
                        binding.tvCompletedTasks.text = "${state.completedCount}"

                        setupPieChart(state)
                    }
                }
            }
        }
    }

    /**
     * 📊 OPTIMIZED PIE CHART
     * - Values moved OUTSIDE the chart (cleaner, no overlap).
     * - Thicker donut ring for better shape.
     * - Responsive padding.
     */
    private fun setupPieChart(state: TasksUiState) {
        if (binding.pieChart.visibility == View.GONE) return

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

        val dataSet = PieDataSet(entries, "")
        dataSet.colors = colors
        dataSet.sliceSpace = 3f
        dataSet.selectionShift = 5f

        // ✅ MOVE VALUES OUTSIDE to prevent "awkward" look
        dataSet.yValuePosition = PieDataSet.ValuePosition.OUTSIDE_SLICE
        dataSet.valueLinePart1OffsetPercentage = 80f
        dataSet.valueLinePart1Length = 0.3f
        dataSet.valueLinePart2Length = 0.4f
        dataSet.valueLineColor = Color.GRAY // Line color

        // Text Styling (Darker because it's on white background now)
        dataSet.valueTextSize = 12f
        dataSet.valueTextColor = ContextCompat.getColor(requireContext(), R.color.text_primary) // Use text_primary
        dataSet.valueTypeface = Typeface.DEFAULT_BOLD

        val data = PieData(dataSet)
        data.setValueFormatter(object : ValueFormatter() {
            override fun getFormattedValue(value: Float): String {
                // Only show if value > 0 to keep it clean
                return if (value > 0) "${value.toInt()}%" else ""
            }
        })

        binding.pieChart.apply {
            this.data = data

            // ✅ Responsive Padding
            // Adds padding around the chart so "Outside Values" don't get cut off on small screens
            setExtraOffsets(25f, 0f, 25f, 0f)

            // Donut Style
            isDrawHoleEnabled = true
            setHoleColor(Color.TRANSPARENT)
            setTransparentCircleColor(Color.WHITE)
            setTransparentCircleAlpha(110)

            // Thicker Ring (Smaller hole)
            holeRadius = 45f
            transparentCircleRadius = 50f


            // Cleanup
            setUsePercentValues(true)
            setDrawEntryLabels(false)
            description.isEnabled = false
            isRotationEnabled = true
            isHighlightPerTapEnabled = true

            // Legend
            legend.isEnabled = true
            legend.isWordWrapEnabled = true // Wrap text if screen is narrow
            legend.verticalAlignment = Legend.LegendVerticalAlignment.BOTTOM
            legend.horizontalAlignment = Legend.LegendHorizontalAlignment.CENTER
            legend.orientation = Legend.LegendOrientation.HORIZONTAL
            legend.setDrawInside(false)
            legend.form = Legend.LegendForm.CIRCLE
            legend.textSize = 11f
            legend.textColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)
            legend.xEntrySpace = 10f
            legend.yOffset = 5f

            animateY(1000, Easing.EaseInOutQuad)
            invalidate()
        }
    }

    override fun performSearch(query: String): List<Task> {
        viewModel.searchTasks(query)
        return viewModel.uiState.value.filteredTasks
    }

    override fun getTotalItemCount() = viewModel.uiState.value.tasks.size
    override fun getItemName() = if (searchResultsCount == 1) "task" else "tasks"
    override fun onRestoreOriginalState() { viewModel.searchTasks("") }

    private fun showError(message: String) {
        val snackbar = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG)
        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.error))
        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
        snackbar.show()
    }

    private fun shareTask(task: Task) {
        val title = task.title.ifBlank { "Untitled Task" }
        val description = task.description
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