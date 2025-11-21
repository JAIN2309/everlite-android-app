package com.example.everlite.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu // For the 3-dot overflow menu
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil // The core of ListAdapter's performance
import androidx.recyclerview.widget.ListAdapter // The modern, high-performance adapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Notebook
import com.example.everlite.databinding.ItemNotebookBinding // ViewBinding for the item layout
import com.example.everlite.utils.TimeUtils // Your custom date formatting utility

/**
 * [NotebookAdapter] is a highly efficient RecyclerView adapter for displaying a list of Notebooks.
 *
 * It uses [ListAdapter], which automatically handles list updates on a background
 * thread using [DiffUtil]. This provides high performance and smooth animations.
 *
 * @param onNotebookClick Lambda function called when the user taps on the main item.
 * @param onNotebookEdit Lambda function called from the overflow menu.
 * @param onNotebookShare Lambda function called from the overflow menu.
 * @param onNotebookDelete Lambda function called from the overflow menu.
 */
class NotebookAdapter(
    private val onNotebookClick: (Notebook) -> Unit = {},
    private val onNotebookEdit: (Notebook) -> Unit = {},
    private val onNotebookShare: (Notebook) -> Unit = {},
    private val onNotebookDelete: (Notebook) -> Unit = {}
) : ListAdapter<Notebook, NotebookAdapter.NotebookViewHolder>(NotebookDiffCallback()) {
    // We pass our custom 'NotebookDiffCallback' to the ListAdapter's constructor

    /**
     * Called by the RecyclerView when it needs to create a new [NotebookViewHolder] (a new row).
     * This method "inflates" (creates) the XML layout [ItemNotebookBinding]
     * and returns it wrapped in our [NotebookViewHolder] class.
     *
     * This is the "factory" part of the adapter.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotebookViewHolder {
        // Inflate the XML layout file for a single notebook item
        val binding = ItemNotebookBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        // Create a new ViewHolder and pass the binding to it.
        return NotebookViewHolder(binding)
    }

    /**
     * Called by the RecyclerView to "bind" data to a specific [NotebookViewHolder] (row).
     *
     * This method is designed to be *very fast* and is called often (e.g., during scrolling).
     * Its only job is to get the 'Notebook' object for that position and tell the
     * 'ViewHolder' to 'bind' it. All the complex logic is inside the ViewHolder.
     */
    override fun onBindViewHolder(holder: NotebookViewHolder, position: Int) {
        val notebook = getItem(position)
        holder.bind(notebook) // Get the Notebook and pass it to the ViewHolder
    }

    /**
     * The [NotebookViewHolder] class.
     *
     * This is an 'inner class', which means it has access to the members
     * of the 'NotebookAdapter' (like the 'onNotebookClick' lambdas).
     *
     * It holds a reference to all the UI elements (Views) for a single row,
     * which are contained in the 'binding' object.
     */
    inner class NotebookViewHolder(
        private val binding: ItemNotebookBinding
    ) : RecyclerView.ViewHolder(binding.root) { // 'binding.root' is the CardView

        /**
         * The 'init' block is run *once* when the ViewHolder is created.
         * This is the perfect place to set click listeners that
         * don't depend on the specific 'notebook' data.
         */
        init {
            binding.root.setOnClickListener {
                // We must check 'bindingAdapterPosition' instead of 'adapterPosition'.
                // 'bindingAdapterPosition' is the modern, safe way to get the
                // position of the item, especially within a click listener.
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    // 'NO_POSITION' is a constant (-1) that indicates the
                    // item is no longer in the list (e.g., it was just deleted).
                    // This check prevents a crash.

                    // Call the lambda from the adapter, passing the
                    // correct 'Notebook' for this position.
                    onNotebookClick(getItem(position))
                }
            }
        }

        /**
         * The core logic. This function is called from 'onBindViewHolder'
         * to update the row's UI with a specific 'Notebook's data.
         */
        fun bind(notebook: Notebook) {
            // 'binding.apply { ... }' is a Kotlin scope function.
            // It lets us access all views from 'binding' directly
            // (e.g., 'tvNotebookName' instead of 'binding.tvNotebookName').
            binding.apply {
                // --- 1. Set Text ---
                tvNotebookName.text = notebook.name

                // Set notebook description or hide if empty
                if (notebook.description.isNotEmpty()) {
                    tvNotebookDescription.text = notebook.description
                    tvNotebookDescription.visibility = View.VISIBLE
                } else {
                    // It's important to set GONE if the 'description' is empty,
                    // because this ViewHolder might be *recycled* from a
                    // row that *did* have a description.
                    tvNotebookDescription.visibility = View.GONE
                }

                // 🟢 HIDE note count completely (logic + view)
                // This feature is currently disabled in the adapter.
                // tvNoteCount.visibility = View.GONE

                // --- 2. Set Date ---
                // Show 'updatedAt' if it's more recent than 'createdAt'
                val displayTime = if (notebook.updatedAt > notebook.createdAt) {
                    notebook.updatedAt
                } else {
                    notebook.createdAt
                }

                val isUpdated = notebook.updatedAt > notebook.createdAt
                // Use the shared 'TimeUtils' to get a "smart" relative string
                val timeText = TimeUtils.formatRelativeTime(displayTime, !isUpdated)

                // This view seems to be commented out, so we don't set its text.
                // chipDate.text = timeText

                // --- 3. Set Color ---
                // Set notebook icon background color
                if (notebook.color != 0) {
                    // A 'try/catch' is good practice here.
                    // 'notebook.color' *must* be an R.color resource ID
                    // (e.g., R.color.my_red). If it's a raw color int
                    // (like Color.RED), ContextCompat.getColor() will fail.
                    try {
                        val color = ContextCompat.getColor(itemView.context, notebook.color)
                        cardNotebookIcon.setCardBackgroundColor(color)
                    } catch (e: Exception) {
                        // Fallback: If the color ID is invalid, use a default.
                        cardNotebookIcon.setCardBackgroundColor(
                            ContextCompat.getColor(itemView.context, R.color.colorPrimaryLight)
                        )
                    }
                } else {
                    // Fallback: If no color is set (it's 0), use a default.
                    cardNotebookIcon.setCardBackgroundColor(
                        ContextCompat.getColor(itemView.context, R.color.colorPrimaryLight)
                    )
                }

                // --- 4. Set Click Listeners ---
                // Set up the 3-dot overflow menu button
                btnOverflow.setOnClickListener { view ->
                    showOverflowMenu(view, notebook) // Call our helper function
                }
            }
        }

        /**
         * A private helper function to create and show the 3-dot overflow menu.
         * This keeps the 'bind' method cleaner.
         */
        private fun showOverflowMenu(view: View, notebook: Notebook) {
            val popup = PopupMenu(view.context, view)
            popup.menuInflater.inflate(R.menu.notebook_item_menu, popup.menu)

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_edit -> {
                        onNotebookEdit(notebook) // Call the 'onNotebookEdit' lambda
                        true // 'true' means we "consumed" the click
                    }
                    R.id.action_share -> {
                        onNotebookShare(notebook) // Call the 'onNotebookShare' lambda
                        true
                    }
                    R.id.action_delete -> {
                        onNotebookDelete(notebook) // Call the 'onNotebookDelete' lambda
                        true
                    }
                    else -> false // 'false' means we didn't handle the click
                }
            }
            popup.show()
        }
    }
}

/**
 * [NotebookDiffCallback] is the "engine" of the ListAdapter.
 * It tells the adapter how to calculate the differences between
 * the old list and the new list.
 */
class NotebookDiffCallback : DiffUtil.ItemCallback<Notebook>() {

    /**
     * Called to check if two items *represent* the same object.
     * (e.g., "Are these both Notebook ID 5?")
     */
    override fun areItemsTheSame(oldItem: Notebook, newItem: Notebook): Boolean {
        return oldItem.id == newItem.id
    }

    /**
     * Called *only if* [areItemsTheSame] is true.
     * This checks if the *content* of the item has changed.
     * (e.g., "Is Notebook 5's name or description different now?")
     *
     * Because 'Notebook' is a 'data class', the '==' operator automatically
     * checks all properties, which is exactly what we want.
     */
    override fun areContentsTheSame(oldItem: Notebook, newItem: Notebook): Boolean {
        return oldItem == newItem
    }
}