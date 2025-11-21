package com.example.everlite.ui.tasks

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter // Used to populate the status dropdown
import androidx.appcompat.app.AlertDialog // For building confirmation dialogs
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels // Hilt's 'by viewModels()' for easy ViewModel access
import androidx.lifecycle.lifecycleScope // For launching coroutines tied to the fragment's lifecycle
import androidx.navigation.fragment.findNavController
import com.example.everlite.R
import com.example.everlite.data.model.TaskStatus // The enum for our task status
import com.example.everlite.databinding.FragmentTaskEditorBinding // ViewBinding
import com.example.everlite.utils.TimeUtils // Your custom time formatting utility
import com.google.android.material.snackbar.Snackbar // For showing success/error messages
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.collectLatest // A flow collector that only gets the latest value
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

/**
 * [TaskEditorFragment]
 *
 * This Fragment is the screen for both **creating** a new task and
 * **editing** an existing one. It acts as the "View" in an MVVM pattern.
 *
 * - It gets its 'taskId' from navigation arguments.
 * - If 'taskId' is 0, it's in "Create Mode".
 * - If 'taskId' > 0, it's in "Edit Mode".
 * - It uses [TaskEditorViewModel] to handle all business logic (saving, loading, deleting).
 * - It observes [TaskEditorUiState] to update the UI.
 * - It handles complex UI inputs like a status dropdown and a date/time picker.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use '@Inject' and 'by viewModels()'.
@AndroidEntryPoint
class TaskEditorFragment : Fragment() {

    // --- ViewBinding ---
    // This is the standard, memory-safe way to use ViewBinding in Fragments.
    private var _binding: FragmentTaskEditorBinding? = null
    // 'binding' is a non-null "getter" that we use everywhere else.
    private val binding get() = _binding!!

    // --- ViewModel ---
    // 'by viewModels()' is the Hilt/AndroidX way to get a ViewModel.
    // It automatically scopes the ViewModel to this Fragment's lifecycle.
    private val viewModel: TaskEditorViewModel by viewModels()

    // --- Internal State ---

    // This variable will hold the ID of the task we are editing.
    // It defaults to 0, which we treat as "Create Mode".
    private var taskId: Long = 0L

    // These hold the *current* selections from the UI, which we will
    // send to the ViewModel when the user clicks "Save".
    private var selectedStatus: TaskStatus = TaskStatus.NOT_STARTED
    private var selectedDeadline: Long? = null // 'Long?' (nullable) for the timestamp

    // A standard formatter to display the selected date and time in the 'EditText'.
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    /**
     * Called to create the Fragment's view hierarchy.
     * This is where we "inflate" the XML layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTaskEditorBinding.inflate(inflater, container, false)
        return binding.root
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners, observe data,
     * and load initial content.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- 1. Toolbar Setup ---
        // Set the click listener for the "up" (back) arrow
        binding.toolbar.setNavigationOnClickListener {
            if (isTaskModified()) {
                // If the user has typed text, show the "Unsaved Changes" dialog.
                showUnsavedChangesDialog()
            } else {
                // If no changes, just navigate back up the stack.
                findNavController().navigateUp()
            }
        }
        // Inflate the menu resource (e.g., 'Delete' and 'Share' icons)
        binding.toolbar.inflateMenu(R.menu.menu_task_editor)
        // Set the listener for when a menu item (e.g., 'Delete') is clicked.
        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_delete -> { showDeleteConfirmation(); true }
                R.id.action_share -> { shareTask(); true }
                else -> false // 'false' means we didn't handle the click
            }
        }

        // --- 2. Data Loading ---
        // Get the 'taskId' from the navigation arguments.
        // The '?: 0L' is the "elvis operator" - it provides 0 as a default if the arg is missing.
        taskId = arguments?.getLong("taskId") ?: 0L
        if (taskId > 0) {
            // "Edit Mode": We have a real ID, so tell the ViewModel to load it.
            viewModel.loadTask(taskId)
        } else {
            // "Create Mode": The ID is 0, so tell the ViewModel to set up a new, blank state.
            viewModel.createNewTask()
        }

        // --- 3. Setup Listeners & Observers ---
        binding.fabSaveTask.setOnClickListener { saveTask() }
        setupStatusDropdown() // Configure the "Status" AutoCompleteTextView
        setupDeadlinePicker() // Configure the "Deadline" EditText to open a picker
        observeUi() // Start listening to the ViewModel
    }

    /**
     * Gathers data from *all* UI fields, validates it, and tells the ViewModel to save.
     */
    private fun saveTask() {
        // 1. Get the text from the UI fields and 'trim()' whitespace.
        val title = binding.etTitle.text?.toString()?.trim().orEmpty()
        val description = binding.etDescription.text?.toString()?.trim().orEmpty()

        // 2. --- Validation ---
        // If the title is empty, show an error on the 'EditText' and stop.
        if (title.isEmpty()) {
            binding.etTitle.error = getString(R.string.title_required)
            return // 'return' stops the saveTask() function here.
        }

        // 3. --- Delegate to ViewModel ---
        // We launch a coroutine to call the ViewModel's 'suspend' save function.
        // We pass it *all* the data from the UI state.
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.saveTask(title, description, selectedStatus.value, selectedDeadline)
        }
    }

    /**
     * A simple "dirty check" to see if the user has unsaved changes.
     * @return 'true' if the title or description fields are not blank.
     */
    private fun isTaskModified(): Boolean {
        // A more advanced check would compare this to the *original* loaded data.
        return binding.etTitle.text?.isNotBlank() == true ||
                binding.etDescription.text?.isNotBlank() == true
    }

    /**
     * Shows a standard 'AlertDialog' to ask the user what to do with unsaved changes.
     */
    private fun showUnsavedChangesDialog() {
        val taskTitle = binding.etTitle.text?.toString()?.trim()?.ifEmpty { "Untitled Task" }
            ?: "Untitled Task"

        AlertDialog.Builder(requireContext())
            .setTitle("💾 Save \"$taskTitle\"?")
            .setMessage("You have unsaved changes in this task.\n\nWhat would you like to do?")
            .setPositiveButton("💾 Save & Exit") { _, _ ->
                saveTask() // This will save and navigate back via 'observeUi'
            }
            .setNegativeButton("🗑️ Discard") { _, _ ->
                findNavController().navigateUp() // Just go back
            }
            .setNeutralButton("Cancel", null) // Do nothing
            .setIcon(android.R.drawable.ic_dialog_info)
            .show()
    }

    /**
     * Shows a standard 'AlertDialog' to confirm a destructive action (delete).
     */
    private fun showDeleteConfirmation() {
        val taskTitle = binding.etTitle.text?.toString()?.trim()?.ifEmpty { getString(R.string.untitled) }
            ?: getString(R.string.untitled)

        AlertDialog.Builder(requireContext())
            .setTitle("Delete \"$taskTitle\"")
            .setMessage("Are you sure you want to delete this task?\n\nThis action cannot be undone.")
            .setPositiveButton("Yes, Delete") { _, _ ->
                // On click, launch a coroutine to call the ViewModel's
                // 'suspend' delete function.
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteTask()
                }
            }
            .setNegativeButton("Cancel", null)
            .setIcon(android.R.drawable.ic_dialog_alert)
            .show()
    }

    /**
     * Configures the 'AutoCompleteTextView' to act as a dropdown menu
     * for selecting the 'TaskStatus'.
     */
    private fun setupStatusDropdown() {
        // 1. Get the list of "display names" (e.g., "Not Started", "In Progress")
        //    from our 'TaskStatus' enum.
        val statusOptions = TaskStatus.values().map { it.displayName }

        // 2. Create a simple default 'ArrayAdapter' to show the strings.
        val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, statusOptions)

        // 3. Set this adapter on our 'AutoCompleteTextView' (actvStatus).
        binding.actvStatus.setAdapter(adapter)

        // 4. Set a listener for when the user *selects* an item.
        binding.actvStatus.setOnItemClickListener { _, _, position, _ ->
            // 'position' is the index (0, 1, or 2) of the item clicked.
            // We use this to get the *actual* enum value (NOT_STARTED, etc.)
            // and store it in our 'selectedStatus' variable.
            selectedStatus = TaskStatus.values()[position]
        }
    }

    /**
     * Configures the 'etDeadline' 'EditText' to open a Date/Time picker
     * when clicked.
     */
    private fun setupDeadlinePicker() {
        // We make the 'EditText' *non-focusable* in the XML (android:focusable="false").
        // This prevents the keyboard from popping up. We just use its
        // 'setOnClickListener' to trigger our dialog.
        binding.etDeadline.setOnClickListener {
            showDateTimePicker()
        }

        // Add a "long-click-to-clear" feature for convenience.
        binding.etDeadline.setOnLongClickListener {
            selectedDeadline = null // Clear the saved timestamp
            binding.etDeadline.setText("") // Clear the 'EditText'
            true // 'true' means we consumed the click
        }
    }

    /**
     * A helper function that shows a 'DatePickerDialog' and, when it's
     * finished, immediately shows a 'TimePickerDialog'.
     */
    private fun showDateTimePicker() {
        // 1. Get a Calendar instance.
        //    If a deadline is *already* set, start the picker at that date/time.
        //    Otherwise, start it at the current date/time.
        val calendar = Calendar.getInstance()
        selectedDeadline?.let { calendar.timeInMillis = it }

        // 2. Create and show the 'DatePickerDialog' (for Date)
        DatePickerDialog(
            requireContext(),
            // This is the "onDateSet" listener. It's called when the user clicks "OK".
            { _, year, month, dayOfMonth ->

                // 3. *Inside* the Date listener, create and show the 'TimePickerDialog' (for Time).
                //    This "chains" the two dialogs together.
                TimePickerDialog(
                    requireContext(),
                    // This is the "onTimeSet" listener.
                    { _, hourOfDay, minute ->
                        // 4. Now we have all the data (Year, Month, Day, Hour, Minute).
                        //    Set the 'calendar' object with all these new values.
                        calendar.set(year, month, dayOfMonth, hourOfDay, minute)

                        // 5. Save the final timestamp.
                        selectedDeadline = calendar.timeInMillis

                        // 6. Format the timestamp and display it in the 'EditText'.
                        binding.etDeadline.setText(dateTimeFormat.format(Date(selectedDeadline!!)))
                    },
                    calendar.get(Calendar.HOUR_OF_DAY),
                    calendar.get(Calendar.MINUTE),
                    false // 'false' for 24-hour view, 'true' for 12-hour AM/PM
                ).show() // <-- Don't forget to 'show()' the Time picker
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show() // <-- Don't forget to 'show()' the Date picker
    }

    /**
     * This is the *most important function* in the Fragment.
     * It launches a coroutine to 'collect' (observe) the 'uiState'
     * from the ViewModel.
     *
     * The 'when (state)' block acts as a state machine, updating the
     * UI to match the current state.
     */
    private fun observeUi() {
        viewLifecycleOwner.lifecycleScope.launch {
            // 'collectLatest' is smart: if a new state comes in quickly,
            // it cancels the *previous* block and only runs for the *latest* state.
            viewModel.uiState.collectLatest { state ->
                when (state) {

                    // --- State 1: Loading ---
                    is TaskEditorUiState.Loading -> {
                        // (You would show a progress bar here)
                        // binding.progressBar.isVisible = true
                    }

                    // --- State 2: Loaded ---
                    // The main state. The ViewModel has data for us to display.
                    is TaskEditorUiState.Loaded -> {
                        // (You would hide a progress bar here)
                        // binding.progressBar.isVisible = false

                        // --- Toolbar setup ---
                        binding.toolbar.title = if (state.isNewTask) getString(R.string.add_task) else getString(R.string.edit_task)
                        binding.toolbar.menu.findItem(R.id.action_delete)?.isVisible = !state.isNewTask
                        binding.toolbar.menu.findItem(R.id.action_share)?.isVisible = !state.isNewTask

                        // --- Smart Text Setting ---
                        // This 'if' check is critical to prevent the user's
                        // cursor from jumping to the start on every state update.
                        if (binding.etTitle.text?.toString() != state.title) binding.etTitle.setText(state.title)
                        if (binding.etDescription.text?.toString() != state.description) binding.etDescription.setText(state.description)

                        // --- Set Status Dropdown ---
                        // 1. Get the 'TaskStatus' enum from the raw string value.
                        selectedStatus = TaskStatus.fromValue(state.status ?: TaskStatus.NOT_STARTED.value)
                        // 2. Set the *text* of the dropdown to the "display name".
                        //    'false' prevents the dropdown from showing.
                        binding.actvStatus.setText(selectedStatus.displayName, false)

                        // --- Set Deadline ---
                        // 1. Save the loaded deadline to our local variable.
                        selectedDeadline = state.deadline
                        // 2. If it's not null, format and display it.
                        if (selectedDeadline != null) {
                            binding.etDeadline.setText(dateTimeFormat.format(Date(selectedDeadline!!)))
                        }

                        // --- Show Timestamp ---
                        if (!state.isNewTask) {
                            // Format a "smart" timestamp (e.g., "Updated 5 min ago")
                            val timeText = if (state.updatedAt != null && state.createdAt != null) {
                                if (state.updatedAt > state.createdAt) {
                                    "Updated ${TimeUtils.formatSmartTime(state.updatedAt)}"
                                } else {
                                    "Created ${TimeUtils.formatSmartTime(state.createdAt)}"
                                }
                            } else {
                                // Fallback for any partial data
                                "Created ${TimeUtils.formatSmartTime(System.currentTimeMillis())}"
                            }
                            binding.tvTimestamp.text = timeText
                            binding.tvTimestamp.visibility = View.VISIBLE
                        } else {
                            // Hide timestamp for new tasks
                            binding.tvTimestamp.visibility = View.GONE
                        }

                        // Update our local 'taskId'
                        taskId = state.id
                    }

                    // --- State 3: Saved ---
                    // The ViewModel is telling us the save was successful.
                    is TaskEditorUiState.Saved -> {
                        // Show a green "success" snackbar
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()

                        // Wait 1.5 seconds (so the user can *see* the snackbar)
                        // and *then* navigate back.
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    // --- State 4: Deleted ---
                    // The ViewModel is telling us the delete was successful.
                    is TaskEditorUiState.Deleted -> {
                        // Show a green "success" snackbar
                        val snackbar = Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT)
                        snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                        snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                        snackbar.show()

                        // Wait 1.5 seconds and then navigate back.
                        binding.root.postDelayed({
                            findNavController().navigateUp()
                        }, 1500)
                    }

                    // --- State 5: Error ---
                    // The ViewModel is telling us something went wrong.
                    is TaskEditorUiState.Error -> {
                        // Show a red "error" snackbar
                        Snackbar.make(binding.root, state.message, Snackbar.LENGTH_SHORT).show()
                    }
                    else -> Unit // Handle any other states (like 'Loading')
                }
            }
        }
    }

    /**
     * Gathers the current task data and opens the standard Android share sheet.
     */
    private fun shareTask() {
        // Get the current text from the UI
        val title = binding.etTitle.text?.toString()?.ifBlank { getString(R.string.untitled) } ?: getString(R.string.untitled)
        val description = binding.etDescription.text?.toString().orEmpty()
        val appName = getString(R.string.app_name)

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
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share)))
    }

    /**
     * --- CRITICAL: Memory Leak Prevention ---
     *
     * Called when the Fragment's view is being destroyed.
     * We *must* set '_binding' to 'null' here. This breaks the
     * binding's reference to the (now destroyed) view, preventing
     * a memory leak.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}