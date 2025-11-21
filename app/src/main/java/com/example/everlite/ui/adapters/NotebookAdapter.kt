package com.example.everlite.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Notebook
import com.example.everlite.databinding.ItemNotebookBinding
import com.example.everlite.utils.TimeUtils

class NotebookAdapter(
    private val onNotebookClick: (Notebook) -> Unit = {},
    private val onNotebookEdit: (Notebook) -> Unit = {},
    private val onNotebookShare: (Notebook) -> Unit = {},
    private val onNotebookDelete: (Notebook) -> Unit = {},
    // ✅ New Callback for PDF Download
    private val onNotebookDownloadPdf: (Notebook) -> Unit = {}
) : ListAdapter<Notebook, NotebookAdapter.NotebookViewHolder>(NotebookDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): NotebookViewHolder {
        val binding = ItemNotebookBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return NotebookViewHolder(binding)
    }

    override fun onBindViewHolder(holder: NotebookViewHolder, position: Int) {
        val notebook = getItem(position)
        holder.bind(notebook)
    }

    inner class NotebookViewHolder(
        private val binding: ItemNotebookBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                if (bindingAdapterPosition != RecyclerView.NO_POSITION) {
                    onNotebookClick(getItem(bindingAdapterPosition))
                }
            }
        }

        fun bind(notebook: Notebook) {
            binding.apply {
                tvNotebookName.text = notebook.name

                if (notebook.description.isNotEmpty()) {
                    tvNotebookDescription.text = notebook.description
                    tvNotebookDescription.visibility = View.VISIBLE
                } else {
                    tvNotebookDescription.visibility = View.GONE
                }

                val displayTime = if (notebook.updatedAt > notebook.createdAt) {
                    notebook.updatedAt
                } else {
                    notebook.createdAt
                }
                // val timeText = TimeUtils.formatRelativeTime(displayTime, notebook.updatedAt > notebook.createdAt)

                if (notebook.color != 0) {
                    try {
                        val color = ContextCompat.getColor(itemView.context, notebook.color)
                        cardNotebookIcon.setCardBackgroundColor(color)
                    } catch (e: Exception) {
                        cardNotebookIcon.setCardBackgroundColor(
                            ContextCompat.getColor(itemView.context, R.color.colorPrimaryLight)
                        )
                    }
                } else {
                    cardNotebookIcon.setCardBackgroundColor(
                        ContextCompat.getColor(itemView.context, R.color.colorPrimaryLight)
                    )
                }

                btnOverflow.setOnClickListener { view ->
                    showOverflowMenu(view, notebook)
                }
            }
        }

        private fun showOverflowMenu(view: View, notebook: Notebook) {
            val popup = PopupMenu(view.context, view)
            popup.menuInflater.inflate(R.menu.notebook_item_menu, popup.menu)

            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    // ✅ Handle Download Click
                    R.id.action_download_pdf -> {
                        onNotebookDownloadPdf(notebook)
                        true
                    }
                    R.id.action_edit -> {
                        onNotebookEdit(notebook)
                        true
                    }
                    R.id.action_share -> {
                        onNotebookShare(notebook)
                        true
                    }
                    R.id.action_delete -> {
                        onNotebookDelete(notebook)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }
}

class NotebookDiffCallback : DiffUtil.ItemCallback<Notebook>() {
    override fun areItemsTheSame(oldItem: Notebook, newItem: Notebook): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Notebook, newItem: Notebook): Boolean {
        return oldItem == newItem
    }
}