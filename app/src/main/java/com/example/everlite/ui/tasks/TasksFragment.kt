package com.example.everlite.ui.tasks

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View // <-- MAKE SURE THIS IS IMPORTED
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.everlite.data.model.Task
import com.example.everlite.databinding.FragmentTasksBinding // This fragment's specific ViewBinding
import com.example.everlite.ui.adapters.TaskAdapter
import com.example.everlite.ui.base.BaseSearchFragment // <-- This fragment's "template"
import dagger.hilt.android.AndroidEntryPoint
import androidx.lifecycle.lifecycleScope // For launching coroutines
import kotlinx.coroutines.flow.collectLatest // A flow collector
import kotlinx.coroutines.launch
import androidx.navigation.fragment.findNavController // For navigation
import androidx.core.os.bundleOf // A KTX helper for creating 'Bundle' objects
import com.example.everlite.R

// --- MPAndroidChart Imports ---
// These are the classes needed to build the pie chart
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.PercentFormatter
import com.github.mikephil.charting.utils.ColorTemplate

/**
 * [TasksFragment]
 *
 * This Fragment displays a list of all the user's [Task] items.
 *
 * It is a "concrete implementation" of the [BaseSearchFragment].
 * This means 'BaseSearchFragment' provides the search bar and keyboard logic,
 * and this fragment "plugs in" the specific content (the tasks list)
 * and the ViewModel (TasksViewModel).
 *
 * It also includes the "Advanced View" logic with a Pie Chart.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use 'by viewModels()'.
@AndroidEntryPoint
// 1. We declare that we are extending 'BaseSearchFragment'.
// 2. We provide the "generic types" it needs:
//    T = Task (This is the *data* we are searching)
//    VB = FragmentTasksBinding (This is the *layout* for our content)
class TasksFragment : BaseSearchFragment<Task, FragmentTasksBinding>() {

    // --- Properties ---

    // 'lateinit' means "I promise to initialize this before I use it."
    // We initialize it in 'setupRecyclerView()'.
    private lateinit var adapter: TaskAdapter

    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: TasksViewModel by viewModels()

    // --- 1. "Contract" for BaseSearchFragment: Inflate the Content ---
    /**
     * This is the *first* "contract" method we must implement for [BaseSearchFragment].
     * It tells the base class *which* ViewBinding to inflate for the
     * "content" area (the part below the search bar).
     */
    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): FragmentTasksBinding {
        // We return this fragment's specific binding.
        return FragmentTasksBinding.inflate(inflater, container, false)
    }

    // --- 2. "Contract" for BaseSearchFragment: Set up the RecyclerView ---
    /**
     * This is the *second* "contract" method. The base class calls this
     * inside its 'onViewCreated()' to tell us, "Okay, now set up your list."
     */
    override fun setupRecyclerView() {
        // 1. Initialize our adapter and define all its click callbacks (lambdas)
        adapter = TaskAdapter(
            // --- Lambda for Toggle Click ---
            // This is the code that will run when a checkbox is clicked.
            onToggle = { taskId, checked ->
                viewLifecycleOwner.lifecycleScope.launch {
                    // Find the task by ID in the *full* list from the ViewModel
                    val task = viewModel.uiState.value.tasks.find { it.id == taskId }

                    // --- UPDATED ---
                    // Call the new ViewModel function that uses TaskStatus
                    task?.let { viewModel.toggleTaskCompleted(it) }
                }
            },
            // --- Lambda for Open/Edit Click ---
            onOpen = { task ->
                // 'bundleOf' is a KTX helper to easily create a 'Bundle'
                val args = bundleOf("taskId" to task.id)
                // Navigate to the editor, passing the task's ID
                findNavController().navigate(com.example.everlite.R.id.taskEditorFragment, args)
            },
            onEdit = { task ->
                val args = bundleOf("taskId" to task.id)
                findNavController().navigate(com.example.everlite.R.id.taskEditorFragment, args)
            },
            // --- Lambda for Share Click ---
            onShare = { task ->
                shareTask(task) // Call our private helper function
            },
            // --- Lambda for Delete Click ---
            onDelete = { task ->
                showDeleteConfirmation(task) // Call our private helper function
            }
        )
        // 2. Set the Layout Manager
        binding.rvTasks.layoutManager = LinearLayoutManager(requireContext()) // Standard vertical list
        // 3. Set the Adapter
        binding.rvTasks.adapter = adapter

        // --- 4. Set up the Advanced View Button ---
        // We find the button (from our *other* layout, 'fragment_tasks.xml')
        // and set its click listener.
        binding.btnToggleAdvancedView.setOnClickListener {
            // This just tells the ViewModel to flip the 'isAdvancedViewVisible' boolean.
            // The 'observeTasks' function will handle the rest.
            viewModel.toggleAdvancedView()
        }

        // 5. Start listening for data
        observeTasks()
    }

    // --- 3. "Contract" for BaseSearchFragment: Search Logic ---
    /**
     * This is the *third* "contract" method. The base class calls this
     * when the user types in the search bar.
     */
    override fun performSearch(query: String): List<Task> {
        // We *delegate* the search logic to our ViewModel.
        viewModel.searchTasks(query)
        // We return the *current* filtered list from the ViewModel's state.
        // This is used by the base class to update 'searchResultsCount'.
        return viewModel.uiState.value.filteredTasks
    }

    // --- 4. "Contract" for BaseSearchFragment: Get Total Count ---
    /**
     * This is the *fourth* "contract" method. The base class calls this
     * to update the "Showing X of Y" text.
     * @return The *total* number of tasks, unfiltered.
     */
    override fun getTotalItemCount(): Int {
        return viewModel.uiState.value.tasks.size
    }

    // --- 5. "Contract" for BaseSearchFragment: Restore Original State ---
    /**
     * This is the *fifth* "contract" method. The base class calls this
     * when the user clears the search bar.
     */
    override fun onRestoreOriginalState() {
        // We tell our ViewModel to clear its search query,
        // which will cause the 'uiState' to emit the full list.
        viewModel.searchTasks("")
    }

    // --- 6. "Contract" for BaseSearchFragment: Get Item Name ---
    /**
     * This is the *sixth* "contract" method. The base class calls this
     * to get the "pretty name" of the items for the search text
     * (e.g., "1 task" vs. "2 tasks").
     */
    override fun getItemName(): String {
        return if (searchResultsCount == 1) "task" else "tasks"
    }

    // --- Main UI Observer ---

    /**
     * This is the *heart* of the fragment's UI logic.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     *
     * This block will re-run *every time* the 'uiState' changes.
     */
    private fun observeTasks() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 'collectLatest' is smart: if a new state comes in (e.g., user types again),
            // it cancels the *previous* block and only runs for the *latest* state.
            viewModel.uiState.collectLatest { state ->
                // --- A. Handle Errors ---
                // 'let' runs this block *only if* 'state.error' is not null.
                state.error?.let { error ->
                    showError(error) // Show the error toast
                    viewModel.clearError() // Tell the ViewModel the error has been "handled"
                }

                // --- B. Update the List ---
                // 'submitList' is the 'ListAdapter's main function.
                // It takes the new list, runs the 'DiffUtil' in the
                // background, and animates the changes.
                adapter.submitList(state.filteredTasks)

                // --- C. Update the Search Text ---
                // We update the 'searchResultsCount' (a property in the base class)
                searchResultsCount = state.filteredTasks.size
                // We call 'updateSearchResults()' (a function in the base class)
                // to tell it to refresh its "Showing X of Y" text.
                updateSearchResults()

                // --- D. Update the Advanced View UI ---

                // 1. Toggle visibility of the advanced layout
                binding.layoutAdvancedView.visibility =
                    if (state.isAdvancedViewVisible) View.VISIBLE else View.GONE

                // 2. Update the "More/Less" button text
                binding.btnToggleAdvancedView.text =
                    if (state.isAdvancedViewVisible) "Close Advanced View" else "Advanced View"

                // 3. Update all the count text labels (from the "table" layout)
                binding.tvTotalTasks.text = "${state.totalTaskCount}"
                binding.tvNotStartedTasks.text = "${state.notStartedCount}"
                binding.tvInProgressTasks.text = "${state.inProgressCount}"
                binding.tvCompletedTasks.text = "${state.completedCount}"

                // 4. Update the Pie Chart
                // If the advanced view is visible, we must re-calculate and re-draw the pie chart.
                if (state.isAdvancedViewVisible) {
                    setupPieChart(state)
                }
            }
        }
    }

    // --- Advanced View Helper ---

    /**
     * A private helper function to build and configure the Pie Chart.
     * This is called every time the 'uiState' updates *and* the
     * advanced view is visible.
     */
    private fun setupPieChart(state: TasksUiState) {
        // 1. Build the data entries
        // We only add a 'PieEntry' if the count is greater than 0.
        val entries = mutableListOf<PieEntry>()
        // We also build a *matching* list of colors.
        val colors = mutableListOf<Int>()

        if (state.notStartedCount > 0) {
            entries.add(PieEntry(state.notStartedCount.toFloat(), "Not Started"))
            // Get the color from R.color.status_not_started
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

        // 2. Safety Check: If all counts are 0, hide the chart.
        if (entries.isEmpty()) {
            binding.pieChart.visibility = View.GONE
            return // Stop the function here
        }

        // 3. We have data, so make sure the chart is visible.
        binding.pieChart.visibility = View.VISIBLE

        // 4. Create the 'DataSet'
        // 'entries' is the data, "Task Status" is the label
        val dataSet = PieDataSet(entries, "Task Status")
        dataSet.colors = colors // Set our custom colors
        dataSet.valueTextSize = 12f // Text size of the numbers/percentages

        // 5. Create the final 'PieData' object
        val data = PieData(dataSet)
        // Use a formatter to show "25.0 %" instead of "25.0"
        data.setValueFormatter(PercentFormatter(binding.pieChart))
        data.setValueTextSize(12f)

        // 6. Apply all settings to the chart itself
        binding.pieChart.apply {
            this.data = data // Set the data
            setUsePercentValues(true) // Tell the formatter to calculate percentages
            description.isEnabled = false // Hide the "Description" label
            legend.isEnabled = false // Hide the color-key legend
            isDrawHoleEnabled = false // Make it a solid pie (not a donut)
            setEntryLabelColor(android.graphics.Color.BLACK) // "Not Started", etc.
            animateY(1000) // Add a 1-second "spin" animation
            invalidate() // Tell the chart to re-draw itself
        }
    }

    // --- UI Helper Functions ---

    /**
     * A private helper to show an error 'Toast' (a small pop-up).
     */
    private fun showError(message: String) {
        android.widget.Toast.makeText(requireContext(), message, android.widget.Toast.LENGTH_SHORT).show()
    }

    /**
     * A private helper to build and launch the Android "Share" sheet.
     */
    private fun shareTask(task: Task) {
        val title = task.title.ifBlank { "Untitled Task" }
        val description = task.description
        val appName = getString(com.example.everlite.R.string.app_name)

        // 1. Build the plain text string to share
        val sb = StringBuilder()
            .append("Task Title: ").append(title).append('\n')
        if (description.isNotBlank()) {
            sb.append("Task Description: ").append(description).append('\n')
        }
        sb.append('\n').append("Sent from ").append(appName)

        // 2. Create the 'ACTION_SEND' Intent
        val shareIntent = Intent().apply {
            action = Intent.ACTION_SEND
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, sb.toString())
        }
        // 3. Start the Chooser
        startActivity(Intent.createChooser(shareIntent, "Share Task"))
    }

    /**
     * A private helper to show a confirmation dialog before deleting.
     */
    private fun showDeleteConfirmation(task: Task) {
        val taskTitle = task.title.ifBlank { "Untitled Task" }
        // Use 'AlertDialog.Builder' to create a standard pop-up dialog
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("🗑️ Delete Task")
            .setMessage("Are you sure you want to delete \"$taskTitle\"?")
            // "Delete" button
            .setPositiveButton("Delete") { _, _ ->
                // On click, launch a coroutine to call the ViewModel's
                // 'suspend' delete function.
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteTask(task)
                }
            }
            // "Cancel" button (does nothing)
            .setNegativeButton("Cancel", null)
            .show()
    }

    /**
     * Overriding 'onResume'.
     */
    override fun onResume() {
        super.onResume()
        // We don't need to do anything here (like 'viewModel.loadTasks()')
        // because our 'observeTasks' 'Flow' is collected using
        // 'viewLifecycleOwner.lifecycleScope' and will automatically resume
        // and provide the latest data. This is a key benefit of using Flows.
    }
}