package com.example.everlite.ui.adapters

import android.graphics.Paint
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

class TaskAdapter(
    private val onToggle: (taskId: Long, checked: Boolean) -> Unit,
    private val onOpen: (task: Task) -> Unit,
    private val onEdit: (task: Task) -> Unit = {},
    private val onShare: (task: Task) -> Unit = {},
    private val onDelete: (task: Task) -> Unit = {},
    // ✅ New Callback
    private val onDownloadPdf: (task: Task) -> Unit = {}
) : ListAdapter<Task, TaskAdapter.VH>(DIFF) {

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Task>() {
            override fun areItemsTheSame(o: Task, n: Task) = o.id == n.id
            override fun areContentsTheSame(o: Task, n: Task) = o == n
        }
    }

    inner class VH(val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemTaskBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val status = TaskStatus.fromValue(item.status)
        val isCompleted = (status == TaskStatus.COMPLETED)

        with(holder.binding) {
            tvTaskTitle.text = item.title
            tvTaskDescription.text = item.description
            tvTaskDescription.isVisible = item.description.isNotEmpty()

            cbDone.setOnCheckedChangeListener(null)
            cbDone.isChecked = isCompleted

            tvTaskTitle.paintFlags = if (isCompleted) {
                tvTaskTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            } else {
                tvTaskTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            }

            val titleAlpha = if (isCompleted) 0.6f else 1.0f
            val descAlpha = if (isCompleted) 0.5f else 0.7f
            tvTaskTitle.alpha = titleAlpha
            tvTaskDescription.alpha = descAlpha

            chipStatus.text = status.displayName
            chipStatus.setChipBackgroundColorResource(
                when (status) {
                    TaskStatus.NOT_STARTED -> R.color.status_not_started_bg
                    TaskStatus.IN_PROGRESS -> R.color.status_in_progress_bg
                    TaskStatus.COMPLETED -> R.color.status_completed_bg
                }
            )

            val displayTime = if (item.updatedAt > item.createdAt) item.updatedAt else item.createdAt
            val isUpdated = item.updatedAt > item.createdAt
            tvUpdatedTime.text = TimeUtils.formatRelativeTime(displayTime, !isUpdated)

            cbDone.setOnCheckedChangeListener { _, isChecked -> onToggle(item.id, isChecked) }
            root.setOnClickListener { onOpen(item) }

            btnOverflow.setOnClickListener { view ->
                val popup = PopupMenu(view.context, view)
                popup.menuInflater.inflate(R.menu.task_item_menu, popup.menu)
                popup.setOnMenuItemClickListener { menuItem ->
                    when (menuItem.itemId) {
                        // ✅ Handle Download Click
                        R.id.action_download_pdf -> { onDownloadPdf(item); true }
                        R.id.action_edit -> { onEdit(item); true }
                        R.id.action_share -> { onShare(item); true }
                        R.id.action_delete -> { onDelete(item); true }
                        else -> false
                    }
                }
                popup.show()
            }
        }
    }
}