package com.example.everlite.ui.adapters

import android.content.Context
import android.graphics.Color
import android.text.TextUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Note
import com.example.everlite.databinding.ItemNoteBinding
import com.example.everlite.utils.TimeUtils
import java.util.*

// Type Aliases
typealias OnNoteClick = (Note) -> Unit
typealias OnNoteLongClick = (Note, View) -> Unit
typealias OnNoteEdit = (Note) -> Unit
typealias OnNoteShare = (Note) -> Unit
typealias OnNoteDelete = (Note) -> Unit
// ✅ New Alias for PDF Download
typealias OnNoteDownloadPdf = (Note) -> Unit

class NoteAdapter(
    private val onNoteClick: OnNoteClick,
    private val onNoteLongClick: OnNoteLongClick,
    private val onNoteEdit: OnNoteEdit = {},
    private val onNoteShare: OnNoteShare = {},
    private val onNoteDelete: OnNoteDelete = {},
    // ✅ New Callback Parameter
    private val onNoteDownloadPdf: OnNoteDownloadPdf = {}
) : ListAdapter<Note, NoteAdapter.NoteViewHolder>(NoteDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NoteViewHolder {
        val binding = ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        // Pass all listeners to ViewHolder
        return NoteViewHolder(
            binding,
            onNoteClick,
            onNoteLongClick,
            onNoteEdit,
            onNoteShare,
            onNoteDelete,
            onNoteDownloadPdf
        )
    }

    override fun onBindViewHolder(holder: NoteViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class NoteViewHolder(
        private val binding: ItemNoteBinding,
        private val onNoteClick: OnNoteClick,
        private val onNoteLongClick: OnNoteLongClick,
        private val onNoteEdit: OnNoteEdit,
        private val onNoteShare: OnNoteShare,
        private val onNoteDelete: OnNoteDelete,
        // ✅ Receive new listener
        private val onNoteDownloadPdf: OnNoteDownloadPdf
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(note: Note) {
            with(binding) {
                val context = root.context
                tvTitle.text = note.title.ifEmpty { context.getString(R.string.untitled) }
                tvTitle.ellipsize = TextUtils.TruncateAt.END
                tvTitle.maxLines = 1

                tvContent.text = note.content
                tvContent.ellipsize = TextUtils.TruncateAt.END
                tvContent.maxLines = 3

                val displayTime = if (note.updatedAt > note.createdAt) note.updatedAt else note.createdAt
                val isUpdated = note.updatedAt > note.createdAt
                tvDate.text = TimeUtils.formatRelativeTime(displayTime, !isUpdated)

                binding.cardView.setCardBackgroundColor(ContextCompat.getColor(context, R.color.card_background))
                tvTitle.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                tvContent.setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                tvDate.setTextColor(ContextCompat.getColor(context, R.color.text_hint))

                btnOverflow.setOnClickListener { view ->
                    showOverflowMenu(view, note)
                }

                root.setOnClickListener { onNoteClick(note) }
                root.setOnLongClickListener {
                    onNoteLongClick(note, it)
                    true
                }
            }
        }

        private fun showOverflowMenu(view: View, note: Note) {
            val popup = PopupMenu(view.context, view)
            popup.menuInflater.inflate(R.menu.note_item_menu, popup.menu)

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    // ✅ Handle PDF Download Click
                    R.id.action_download_pdf -> {
                        onNoteDownloadPdf(note)
                        true
                    }
                    R.id.action_edit -> {
                        onNoteEdit(note)
                        true
                    }
                    R.id.action_share -> {
                        onNoteShare(note)
                        true
                    }
                    R.id.action_delete -> {
                        onNoteDelete(note)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }

    private class NoteDiffCallback : DiffUtil.ItemCallback<Note>() {
        override fun areItemsTheSame(oldItem: Note, newItem: Note) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Note, newItem: Note) = oldItem == newItem
    }
}