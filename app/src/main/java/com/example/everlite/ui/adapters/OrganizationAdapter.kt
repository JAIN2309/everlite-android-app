package com.example.everlite.ui.adapters

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu // For the 3-dot overflow menu
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil // The core of ListAdapter's performance
import androidx.recyclerview.widget.ListAdapter // The modern, high-performance adapter
import androidx.recyclerview.widget.RecyclerView
import com.example.everlite.R
import com.example.everlite.data.model.Organization
import com.example.everlite.databinding.ItemOrganizationBinding // ViewBinding for the item layout

/**
 * [OrganizationAdapter] is a highly efficient RecyclerView adapter for displaying a list of Organizations.
 *
 * It uses [ListAdapter], which automatically handles list updates on a background
 * thread using [DiffUtil]. This provides high performance and smooth animations.
 *
 * @param onOrganizationClick Lambda function called when the user taps on the main item.
 * @param onOrganizationLongClick Lambda function called when the user long-presses the item.
 * @param onOrganizationEdit Lambda function called from the overflow menu.
 * @param onOrganizationShare Lambda function called from the overflow menu.
 * @param onOrganizationDelete Lambda function called from the overflow menu.
 */
class OrganizationAdapter(
    private val onOrganizationClick: (Organization) -> Unit = {},
    private val onOrganizationLongClick: (Organization) -> Unit = {},
    private val onOrganizationEdit: (Organization) -> Unit = {},
    private val onOrganizationShare: (Organization) -> Unit = {},
    private val onOrganizationDelete: (Organization) -> Unit = {}
) : ListAdapter<Organization, OrganizationAdapter.OrganizationViewHolder>(OrganizationDiffCallback()) {
    // We pass our custom 'OrganizationDiffCallback' to the ListAdapter's constructor

    /**
     * Called by the RecyclerView when it needs to create a new [OrganizationViewHolder] (a new row).
     * This method "inflates" (creates) the XML layout [ItemOrganizationBinding]
     * and returns it wrapped in our [OrganizationViewHolder] class.
     *
     * This is the "factory" part of the adapter.
     */
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrganizationViewHolder {
        // Inflate the XML layout file for a single organization item
        val binding = ItemOrganizationBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        // Create a new ViewHolder and pass the binding to it.
        return OrganizationViewHolder(binding)
    }

    /**
     * Called by the RecyclerView to "bind" data to a specific [OrganizationViewHolder] (row).
     *
     * This method is designed to be *very fast* and is called often (e.g., during scrolling).
     * Its only job is to get the 'Organization' object for that position and tell the
     * 'ViewHolder' to 'bind' it. All the complex logic is inside the ViewHolder.
     */
    override fun onBindViewHolder(holder: OrganizationViewHolder, position: Int) {
        val organization = getItem(position)
        holder.bind(organization) // Get the Organization and pass it to the ViewHolder
    }

    /**
     * The [OrganizationViewHolder] class.
     *
     * This is an 'inner class', which means it has access to the members
     * of the 'OrganizationAdapter' (like the 'onOrganizationClick' lambdas).
     *
     * It holds a reference to all the UI elements (Views) for a single row,
     * which are contained in the 'binding' object.
     */
    inner class OrganizationViewHolder(
        private val binding: ItemOrganizationBinding
    ) : RecyclerView.ViewHolder(binding.root) { // 'binding.root' is the CardView

        /**
         * The 'init' block is run *once* when the ViewHolder is created.
         * This is the perfect place to set click listeners that
         * don't depend on the specific 'organization' data.
         */
        init {
            // Set the standard click listener
            binding.root.setOnClickListener {
                // We must use 'bindingAdapterPosition', the modern, safe way
                // to get the item's position inside a click listener.
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    // 'NO_POSITION' is a constant (-1) that indicates the
                    // item is no longer in the list (e.g., it was just deleted).
                    // This check prevents a crash.
                    onOrganizationClick(getItem(position))
                }
            }

            // Set the long-click listener
            binding.root.setOnLongClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) {
                    onOrganizationLongClick(getItem(position))
                    true // 'true' means we "consumed" the click
                } else {
                    false // 'false' means we did not consume the click
                }
            }
        }

        /**
         * The core logic. This function is called from 'onBindViewHolder'
         * to update the row's UI with a specific 'Organization's data.
         */
        fun bind(organization: Organization) {
            // 'binding.apply { ... }' is a Kotlin scope function.
            // It lets us access all views from 'binding' directly
            // (e.g., 'tvOrgName' instead of 'binding.tvOrgName').
            binding.apply {
                // --- 1. Set Text ---
                tvOrgName.text = organization.name

                // Set organization description or hide if empty
                if (organization.description.isNotEmpty()) {
                    tvOrgDesc.text = organization.description
                    tvOrgDesc.visibility = View.VISIBLE
                } else {
                    // It's important to set GONE if the 'description' is empty,
                    // because this ViewHolder might be *recycled* from a
                    // row that *did* have a description.
                    tvOrgDesc.visibility = View.GONE
                }

                // --- 2. Set Member & Privacy Text ---

                // --- FIX 1: Handle nullable memberCount ---
                // The '?: 0' (elvis operator) provides a default value
                // if 'organization.memberCount' is null.
                val count = organization.memberCount ?: 0

                // 'getQuantityString' is the correct way to handle plurals.
                // It will automatically choose "1 member" or "X members"
                // from your 'R.plurals.members_count' resource.
                val memberText = itemView.context.resources
                    .getQuantityString(
                        R.plurals.members_count,
                        count, // The 'count' to check against
                        count  // The 'count' to format into the string
                    )

                // --- FIX 2: Check organizationType instead of isPrivate ---
                // This logic maps the data model's 'organizationType' string
                // to a user-friendly string from 'strings.xml'.
                val privacyText = if (organization.organizationType == "private") {
                    itemView.context.getString(R.string.private_org)
                } else {
                    itemView.context.getString(R.string.public_org)
                }

                // Combine the two strings, e.g., "5 members • Public"
                tvMemberPrivacy.text = "$memberText • $privacyText"

                // --- 3. Set "Text Avatar" (Initial + Color) ---

                // Get the first character, or an empty string if 'name' is empty.
                val initial = organization.name.take(1).uppercase()
                tvOrgInitial.text = initial

                // Set a consistent, "random" background color for the avatar.
                // We use the 'id.hashCode()' so that the *same organization*
                // *always* gets the *same color*.
                val colors = itemView.context.resources.getIntArray(R.array.organization_colors)
                // 'abs(hashCode()) % size' is a classic algorithm to
                // turn any number into a valid index for an array.
                val colorIndex = kotlin.math.abs(organization.id.hashCode()) % colors.size
                val color = colors[colorIndex]
                viewInitialBg.setBackgroundColor(color)

                // --- 4. Set Click Listeners ---
                // Set up the 3-dot overflow menu button
                btnOverflow.setOnClickListener { view ->
                    val popup = PopupMenu(view.context, view)
                    popup.menuInflater.inflate(R.menu.organization_item_menu, popup.menu)
                    popup.setOnMenuItemClickListener { menuItem ->
                        when (menuItem.itemId) {
                            R.id.action_edit -> {
                                onOrganizationEdit(organization)
                                true // 'true' means we "consumed" the click
                            }
                            R.id.action_share -> {
                                onOrganizationShare(organization)
                                true
                            }
                            R.id.action_delete -> {
                                onOrganizationDelete(organization)
                                true
                            }
                            else -> false // 'false' means we didn't handle the click
                        }
                    }
                    popup.show()
                }
            }
        }
    }
}

/**
 * [OrganizationDiffCallback] is the "engine" of the ListAdapter.
 * It tells the adapter how to calculate the differences between
 * the old list and the new list.
 */
class OrganizationDiffCallback : DiffUtil.ItemCallback<Organization>() {

    /**
     * Called to check if two items *represent* the same object.
     * (e.g., "Are these both Organization ID 12?")
     */
    override fun areItemsTheSame(oldItem: Organization, newItem: Organization): Boolean {
        return oldItem.id == newItem.id
    }

    /**
     * Called *only if* [areItemsTheSame] is true.
     * This checks if the *content* of the item has changed.
     * (e.g., "Is Organization 12's name or member count different now?")
     *
     * Because 'Organization' is a 'data class', the '==' operator automatically
     * checks all properties, which is exactly what we want.
     */
    override fun areContentsTheSame(oldItem: Organization, newItem: Organization): Boolean {
        return oldItem == newItem
    }
}