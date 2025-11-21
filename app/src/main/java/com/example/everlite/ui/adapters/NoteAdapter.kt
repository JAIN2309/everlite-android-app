package com.example.everlite.ui.adapters

import android.content.Context
import android.graphics.Color
import android.text.TextUtils // A utility for truncating text (e.g., "...")
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu // For the 3-dot overflow menu
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil // The core of ListAdapter's performance
import androidx.recyclerview.widget.ListAdapter // The modern, high-performance adapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Note
import com.example.everlite.databinding.ItemNoteBinding // ViewBinding for the item layout
import com.example.everlite.utils.TimeUtils // Your custom date formatting utility
import java.text.SimpleDateFormat
import java.util.*

// --- Type Aliases ---
// 'typealias' is a Kotlin feature that creates a "nickname" for a complex type.
// This makes the code *much* more readable.
// For example, 'OnNoteClick' is easier to read than '(Note) -> Unit'.

// A "lambda" function type that takes a 'Note' and returns nothing ('Unit').
typealias OnNoteClick = (Note) -> Unit
// A lambda function type that takes the 'Note' and the 'View' that was clicked.
typealias OnNoteLongClick = (Note, View) -> Unit
// A lambda function type that just takes the 'Note' to be edited.
typealias OnNoteEdit = (Note) -> Unit
// A lambda function type that just takes the 'Note' to be shared.
typealias OnNoteShare = (Note) -> Unit
// A lambda function type that just takes the 'Note' to be deleted.
typealias OnNoteDelete = (Note) -> Unit

/**
 * [NoteAdapter] is a highly efficient RecyclerView adapter for displaying a list of Notes.
 *
 * It uses [ListAdapter], which automatically handles list updates on a background
 * thread using [DiffUtil]. This provides high performance and smooth animations.
 *
 * @param onNoteClick Lambda function called when the user taps on the main item.
 * @param onNoteLongClick Lambda function called when the user long-presses the item.
 * @param onNoteEdit Lambda function called from the overflow menu.
 * @param onNoteShare Lambda function called from the overflow menu.
 * @param onNoteDelete Lambda function called from the overflow menu.
 */
class NoteAdapter(
    private val onNoteClick: OnNoteClick,
    private val onNoteLongClick: OnNoteLongClick,
    private val onNoteEdit: OnNoteEdit = {},
    private val onNoteShare: OnNoteShare = {},
    private val onNoteDelete: OnNoteDelete = {}
) : ListAdapter<Note, NoteAdapter.NoteViewHolder>(NoteDiffCallback()) {
    // We pass our custom 'NoteDiffCallback' to the ListAdapter's constructor

    /**
     * Called by the RecyclerView when it needs to create a new [NoteViewHolder] (a new row).
     * This method "inflates" (creates) the XML layout [ItemNoteBinding]
     * and returns it wrapped in our [NoteViewHolder] class.
     *
     * This is the "factory" part of the adapter.
     */
    override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): NoteViewHolder {
        // Inflate the XML layout file for a single note item
        val binding = ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)

        // Create a new NoteViewHolder, passing it the binding *and* all the
        // click listeners. The ViewHolder will be responsible for handling its own clicks.
        return NoteViewHolder(binding, onNoteClick, onNoteLongClick, onNoteEdit, onNoteShare, onNoteDelete)
    }

    /**
     * Called by the RecyclerView to "bind" data to a specific [NoteViewHolder] (row).
     *
     * This method is designed to be *very fast* and is called often (e.g., during scrolling).
     * Its only job is to get the 'Note' object for that position and tell the
     * 'ViewHolder' to 'bind' it. All the complex logic is inside the ViewHolder.
     */
    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        holder.bind(getItem(position)) // Get the Note and pass it to the ViewHolder
    }

    /**
     * The [NoteViewHolder] class.
     *
     * This class holds a reference to all the UI elements (Views) for a single row,
     * which are contained in the 'binding' object.
     *
     * By moving all the logic *inside* the ViewHolder, we create a clean,
     * self-contained component.
     */
    class NoteViewHolder(
        private val binding: ItemNoteBinding,
        // It holds a private copy of all the click listeners
        private val onNoteClick: OnNoteClick,
        private val onNoteLongClick: OnNoteLongClick,
        private val onNoteEdit: OnNoteEdit,
        private val onNoteShare: OnNoteShare,
        private val onNoteDelete: OnNoteDelete
    ) : RecyclerView.ViewHolder(binding.root) { // 'binding.root' is the CardView

        /**
         * The core logic. This function is called from 'onBindViewHolder'
         * to update the row's UI with a specific 'Note's data.
         */
        fun bind(note: Note) {
            // 'with(binding)' is a Kotlin feature that lets us access
            // all elements from 'binding' directly (e.g., 'tvTitle'
            // instead of 'binding.tvTitle').
            with(binding) {
                val context = root.context // Get the context from the root view

                // --- 1. Set Text ---
                // If the title is empty, show "Untitled" (from strings.xml)
                tvTitle.text = note.title.ifEmpty { context.getString(R.string.untitled) }
                tvTitle.ellipsize = TextUtils.TruncateAt.END // Add "..." if text is too long
                tvTitle.maxLines = 1 // Limit title to one line

                tvContent.text = note.content
                tvContent.ellipsize = TextUtils.TruncateAt.END // Add "..." if text is too long
                tvContent.maxLines = 3 // Limit content to three lines

                // --- 2. Set Date ---
                // Show 'updatedAt' if it's more recent than 'createdAt'
                val displayTime = if (note.updatedAt > note.createdAt) {
                    note.updatedAt
                } else {
                    note.createdAt
                }

                val isUpdated = note.updatedAt > note.createdAt
                // Use the shared 'TimeUtils' to get a "smart" relative string
                val timeText = TimeUtils.formatRelativeTime(displayTime, !isUpdated)
                tvDate.text = timeText

                // --- 3. Set Colors ---
                // Set default/base colors. This is important because RecyclerView
                // *recycles* views. Without this, a recycled view might keep
                // the colors from a different note.
                binding.cardView.setCardBackgroundColor(
                    ContextCompat.getColor(context, R.color.card_background)
                )
                tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                tvContent.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                tvDate.setTextColor(ContextCompat.getColor(context, R.color.text_hint))

                // --- 4. Set Click Listeners ---
                // Set up the 3-dot overflow menu button
                btnOverflow.setOnClickListener { view ->
                    showOverflowMenu(view, note) // Call our helper function
                }

                // Set the click listener for the *entire* card
                root.setOnClickListener { onNoteClick(note) }

                // Set the long-click listener for the *entire* card
                root.setOnLongClickListener {
                    onNoteLongClick(note, it) // 'it' refers to the view (the card)
                    true // 'true' means we "consumed" the click and it won't bubble up
                }
            }
        }

        /**
         * A private helper function to create and show the 3-dot overflow menu.
         * This keeps the 'bind' method cleaner.
         */
        private fun showOverflowMenu(view: View, note: Note) {
            val popup = PopupMenu(view.context, view)
            popup.menuInflater.inflate(R.menu.note_item_menu, popup.menu)

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_edit -> {
                        onNoteEdit(note) // Call the 'onNoteEdit' lambda
                        true
                    }
                    R.id.action_share -> {
                        onNoteShare(note) // Call the 'onNoteShare' lambda
                        true
                    }
                    R.id.action_delete -> {
                        onNoteDelete(note) // Call the 'onNoteDelete' lambda
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }

        // --- Date Helper Functions (Currently Unused) ---
        // These are great helper functions for date logic.
        // In this adapter, they are not being called because the
        // 'TimeUtils.formatRelativeTime' helper is being used instead.
        // They are left here as they might be useful for other logic.

        private fun isToday(time: Long): Boolean {
            val today = Calendar.getInstance()
            val date = Calendar.getInstance().apply { timeInMillis = time }
            return today.get(Calendar.YEAR) == date.get(Calendar.YEAR) &&
                    today.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
        }

        private fun isYesterday(time: Long): Boolean {
            val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            val date = Calendar.getInstance().apply { timeInMillis = time }
            return yesterday.get(Calendar.YEAR) == date.get(Calendar.YEAR) &&
                    yesterday.get(Calendar.DAY_OF_YEAR) == date.get(Calendar.DAY_OF_YEAR)
        }

        private fun isThisWeek(time: Long): Boolean {
            val today = Calendar.getInstance()
            val date = Calendar.getInstance().apply { timeInMillis = time }
            val daysDiff = (today.timeInMillis - time) / (24 * 60 * 60 * 1000)
            return daysDiff in 2..6 && today.get(Calendar.YEAR) == date.get(Calendar.YEAR)
        }
    }

    /**
     * [NoteDiffCallback] is the "engine" of the ListAdapter.
     * It tells the adapter how to calculate the differences between
     * the old list and the new list.
     */
    private class NoteDiffCallback : DiffUtil.ItemCallback<Note>() {

        /**
         * Called to check if two items *represent* the same object.
         * (e.g., "Are these both Note ID 42?")
         */
        override fun areItemsTheSame(oldItem: Note, newItem: Note) = oldItem.id == newItem.id

        /**
         * Called *only if* [areItemsTheSame] is true.
         * This checks if the *content* of the item has changed.
         * (e.g., "Is Note 42's title, content, or date different now?")
         *
         * Because 'Note' is a 'data class', the '==' operator automatically
         * checks all properties, which is exactly what we want.
         */
        override fun areContentsTheSame(oldItem: Note, newItem: Note) = oldItem == newItem
    }
}