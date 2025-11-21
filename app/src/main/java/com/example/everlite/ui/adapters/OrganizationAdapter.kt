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
import com.example.everlite.data.model.Organization
import com.example.everlite.databinding.ItemOrganizationBinding

/**
 * [OrganizationAdapter] is a highly efficient RecyclerView adapter for displaying a list of Organizations.
 */
class OrganizationAdapter(
    private val onOrganizationClick: (Organization) -> Unit = {},
    private val onOrganizationLongClick: (Organization) -> Unit = {},
    private val onOrganizationEdit: (Organization) -> Unit = {},
    private val onOrganizationShare: (Organization) -> Unit = {},
    private val onOrganizationDelete: (Organization) -> Unit = {},
    // ✅ New Callback for PDF Download
    private val onOrganizationDownloadPdf: (Organization) -> Unit = {}
) : ListAdapter<Organization, OrganizationAdapter.OrganizationViewHolder>(OrganizationDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrganizationViewHolder {
        val binding = ItemOrganizationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        // Pass the new callback to the ViewHolder
        return OrganizationViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OrganizationViewHolder, position: Int) {
        val organization = getItem(position)
        holder.bind(organization)
    }

    inner class OrganizationViewHolder(
        private val binding: ItemOrganizationBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        init {
            binding.root.setOnClickListener {
                if (bindingAdapterPosition != RecyclerView.NO_POSITION) {
                    onOrganizationClick(getItem(bindingAdapterPosition))
                }
            }

            binding.root.setOnLongClickListener {
                if (bindingAdapterPosition != RecyclerView.NO_POSITION) {
                    onOrganizationLongClick(getItem(bindingAdapterPosition))
                    true
                } else {
                    false
                }
            }
        }

        fun bind(organization: Organization) {
            binding.apply {
                tvOrgName.text = organization.name

                if (organization.description.isNotEmpty()) {
                    tvOrgDesc.text = organization.description
                    tvOrgDesc.visibility = View.VISIBLE
                } else {
                    tvOrgDesc.visibility = View.GONE
                }

                val count = organization.memberCount ?: 0
                val memberText = itemView.context.resources
                    .getQuantityString(
                        R.plurals.members_count,
                        count,
                        count
                    )

                val privacyText = if (organization.organizationType == "private") {
                    itemView.context.getString(R.string.private_org)
                } else {
                    itemView.context.getString(R.string.public_org)
                }
                tvMemberPrivacy.text = "$memberText • $privacyText"

                val initial = organization.name.take(1).uppercase()
                tvOrgInitial.text = initial

                val colors = itemView.context.resources.getIntArray(R.array.organization_colors)
                val colorIndex = kotlin.math.abs(organization.id.hashCode()) % colors.size
                viewInitialBg.setBackgroundColor(colors[colorIndex])

                btnOverflow.setOnClickListener { view ->
                    showOverflowMenu(view, organization)
                }
            }
        }

        private fun showOverflowMenu(view: View, organization: Organization) {
            val popup = PopupMenu(view.context, view)
            popup.menuInflater.inflate(R.menu.organization_item_menu, popup.menu)

            popup.setOnMenuItemClickListener { menuItem ->
                when (menuItem.itemId) {
                    // ✅ Handle Download Click
                    R.id.action_download_pdf -> {
                        onOrganizationDownloadPdf(organization)
                        true
                    }
                    R.id.action_edit -> {
                        onOrganizationEdit(organization)
                        true
                    }
                    R.id.action_share -> {
                        onOrganizationShare(organization)
                        true
                    }
                    R.id.action_delete -> {
                        onOrganizationDelete(organization)
                        true
                    }
                    else -> false
                }
            }
            popup.show()
        }
    }
}

class OrganizationDiffCallback : DiffUtil.ItemCallback<Organization>() {
    override fun areItemsTheSame(oldItem: Organization, newItem: Organization): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Organization, newItem: Organization): Boolean {
        return oldItem == newItem
    }
}