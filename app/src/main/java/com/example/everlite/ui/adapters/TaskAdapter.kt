package com.example.everlite.ui.adapters

import android.graphics.Paint
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Task
import com.example.everlite.data.model.TaskStatus
import com.example.everlite.databinding.ItemTaskBinding
import com.example.everlite.utils.TimeUtils

/**
 * TaskAdapter is a highly efficient RecyclerView adapter for displaying a list of Tasks.
 *
 * It uses [ListAdapter], which is an advanced version of RecyclerView.Adapter.
 * ListAdapter automatically handles list updates using [DiffUtil] in a background thread,
 * which provides smooth animations and high performance (no more 'notifyDataSetChanged()').
 *
 * @param onToggle A "lambda" function (a function passed as a parameter) that gets called
 * when the user taps the checkbox. It passes the task's ID and new checked state.
 * @param onOpen   A lambda function called when the user taps on the main item area.
 * @param onEdit   A lambda function called from the overflow menu.
 * @param onShare  A lambda function called from the overflow menu.
 * @param onDelete A lambda function called from the overflow menu.
 */
class TaskAdapter(
    private val onToggle: (taskId: Long, checked: Boolean) -> Unit,
    private val onOpen: (task: Task) -> Unit,
    private val onEdit: (task: Task) -> Unit = {},
    private val onShare: (task: Task) -> Unit = {},
    private val onDelete: (task: Task) -> Unit = {}
)
    : ListAdapter<Task, TaskAdapter.VH>(DIFF) { // We pass our DiffUtil object to the ListAdapter

    /**
     * A companion object holds static items for the class.
     * In this case, it holds our [DiffUtil] implementation.
     */
    companion object {
        /**
         * [DiffUtil] is a powerful tool that calculates the difference between two lists.
         * This allows the ListAdapter to automatically know which items were added,
         * removed, moved, or changed, resulting in perfect, efficient animations.
         */
        private val DIFF = object : DiffUtil.ItemCallback<Task>() {
            /**
             * Called to check if two items *represent* the same object.
             * (e.g., "Are these both Task ID 5?")
             */
            override fun areItemsTheSame(o: Task, n: Task) = o.id == n.id

            /**
             * Called *only if* [areItemsTheSame] is true.
             * This checks if the *content* of the item has changed.
             * (e.g., "Is Task ID 5's title or status different now?")
             */
            override fun areContentsTheSame(o: Task, n: Task) = o == n
        }
    }

    /**
     * The [VH] (ViewHolder) class.
     * This class holds a reference to the [ItemTaskBinding] for a single row.
     * Instead of calling 'findViewById' over and over, the ViewHolder "holds"
     * all the UI elements for a list item, making it extremely fast to access.
     */
    inner class VH(val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root)

    /**
     * Called by the RecyclerView when it needs to create a new [VH] (a new row).
     * This method "inflates" (creates) the XML layout [ItemTaskBinding]
     * and returns it wrapped in our [VH] class.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        // Inflate the XML layout file for a single task item.
        val binding = ItemTaskBinding.inflate(
            LayoutInflater.from(parent.context),
            parent, // The parent is the RecyclerView itself
            false
        )
        // Create a new ViewHolder and pass the binding to it.
        return VH(binding)
    }

    /**
     * Called by the RecyclerView to "bind" data to a specific [VH] (row).
     * This is where we take a [Task] object from our list and set all the text,
     * colors, and click listeners for the corresponding row.
     *
     * @param holder The ViewHolder for this row, which we created in [onCreateViewHolder].
     * @param position The index of the item in the list.
     */
    override fun onBindViewHolder(holder: VH, position: Int) {
        // Get the specific Task object for this row from the ListAdapter's internal list.
        val item = getItem(position)

        // --- Data Calculation ---
        // It's best practice to calculate your state once at the top.
        val status = TaskStatus.fromValue(item.status)
        val isCompleted = (status == TaskStatus.COMPLETED)

        // 'with(holder.binding)' is a Kotlin feature that lets us access
        // all elements from 'holder.binding' directly (e.g., 'tvTaskTitle'
        // instead of 'holder.binding.tvTaskTitle').
        with(holder.binding) {

            // --- 1. Set Main Text ---
            tvTaskTitle.text = item.title
            tvTaskDescription.text = item.description

            // Only show the description TextView if the description is not empty.
            tvTaskDescription.isVisible = item.description.isNotEmpty()

            // --- 2. Set Checkbox State ---
            // We set the listener to null first to prevent the 'onToggle'
            // from being accidentally triggered while we're just setting the initial state.
            cbDone.setOnCheckedChangeListener(null)
            cbDone.isChecked = isCompleted

            // --- 3. Set Visual Styles (Based on Completion) ---

            // Apply a "strikethrough" line on the title if the task is complete.
            tvTaskTitle.paintFlags = if (isCompleted) {
                // Add the strikethrough flag
                tvTaskTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                // Remove the strikethrough flag
                tvTaskTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }

            // Dim the text to make completed tasks look "faded".
            val titleAlpha = if (isCompleted) 0.6f else 1.0f
            val descAlpha = if (isCompleted) 0.5f else 0.7f
            tvTaskTitle.alpha = titleAlpha
            tvTaskDescription.alpha = descAlpha

            // --- 4. Set the Status Chip ---
            chipStatus.text = status.displayName

            // Set the chip's background color based on the status
            chipStatus.setChipBackgroundColorResource(
                when (status) {
                    TaskStatus.NOT_STARTED -> R.color.status_not_started_bg
                    TaskStatus.IN_PROGRESS -> R.color.status_in_progress_bg
                    TaskStatus.COMPLETED -> R.color.status_completed_bg
                }
            )

            // --- 5. Set Timestamp ---
            // Display the most recent time (either created or updated).
            val displayTime = if (item.updatedAt > item.createdAt) item.updatedAt else item.createdAt
            val isUpdated = item.updatedAt > item.createdAt
            // Use our TimeUtils to get a "smart" relative string (e.g., "Edited 5 min ago")
            val timeText = TimeUtils.formatRelativeTime(displayTime, !isUpdated)
            tvUpdatedTime.text = timeText

            // --- 6. Set Click Listeners ---

            // Now that the initial state is set, re-attach the real click listener.
            cbDone.setOnCheckedChangeListener { _, isChecked ->
                // Call the 'onToggle' lambda function we received in our constructor.
                onToggle(item.id, isChecked)
            }

            // Make the entire item clickable to open the task editor.
            root.setOnClickListener {
                // Call the 'onOpen' lambda.
                onOpen(item)
            }

            // Set up the 3-dot overflow menu.
            btnOverflow.setOnClickListener { view ->
                // Create a PopupMenu anchored to the button that was clicked.
                val popup = PopupMenu(view.context, view)
                // Inflate our menu XML resource into the popup.
                popup.menuInflater.inflate(R.menu.task_item_menu, popup.menu)
                // Set a listener to handle clicks on the menu items.
                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        R.id.action_edit -> { onEdit(item); true } // Call 'onEdit' lambda
                        R.id.action_share -> { onShare(item); true } // Call 'onShare' lambda
                        R.id.action_delete -> { onDelete(item); true } // Call 'onDelete' lambda
                        else -> false
                    }
                }
                // Show the menu.
                popup.show()
            }
        }
    }
}