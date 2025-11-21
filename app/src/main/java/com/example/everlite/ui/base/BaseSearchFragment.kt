package com.example.everlite.ui.base

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.viewbinding.ViewBinding
import com.example.everlite.databinding.FragmentSearchBinding
import androidx.recyclerview.widget.RecyclerView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import android.content.Context
import android.view.inputmethod.InputMethodManager

/**
 * 🚀 [BaseSearchFragment]
 *
 * An 'abstract' base class that acts as a powerful template for any fragment
 * that needs to display a list of items with a search bar.
 *
 * It automatically provides:
 * 1. A search bar UI ('FragmentSearchBinding').
 * 2. Live search logic (handles text changes, focus, etc.).
 * 3. A search results summary (e.g., "Showing 5 of 20 items").
 * 4. Extremely advanced, keyboard-aware scrolling that automatically adds
 * padding to the bottom of the list when the keyboard appears,
 * preventing the keyboard from covering your content.
 *
 * @param T The type of data item in the list (e.g., 'Task', 'Note').
 * @param VB The ViewBinding class for the *content* fragment
 * (e.g., 'FragmentTasksBinding').
 */
abstract class BaseSearchFragment<T, VB : ViewBinding> : Fragment() {

    // --- ViewBinding Properties ---

    // This holds the binding for the *subclass's* layout (e.g., FragmentTasksBinding).
    private var _binding: VB? = null

    // This is the "safe" non-null accessor for the subclass's binding.
    // The '!!' (not-null assertion) is safe here because we only access it
    // between 'onCreateView' and 'onDestroyView'.
    protected val binding get() = _binding!!

    // This holds the binding for the *search bar* layout (FragmentSearchBinding).
    private var _searchBinding: FragmentSearchBinding? = null

    // The "safe" non-null accessor for the search bar binding.
    protected val searchBinding get() = _searchBinding!!

    // --- State Properties ---

    // Holds the user's current search query.
    protected var currentSearchQuery: String = ""

    // Holds the count of items currently being shown.
    protected var searchResultsCount: Int = 0

    // --- Abstract "Contract" Methods ---
    // These 'abstract' functions *must* be implemented by the subclass
    // (e.g., TasksFragment). This is the "contract" that allows this
    // base class to work with any type of content.

    /**
     * Contract: The subclass *must* provide its own ViewBinding.
     * Example: 'return FragmentTasksBinding.inflate(inflater, container, false)'
     */
    protected abstract fun inflateBinding(inflater: LayoutInflater, container: ViewGroup?): VB

    /**
     * Contract: The subclass *must* set up its RecyclerView (adapter, layout manager).
     */
    protected abstract fun setupRecyclerView()

    /**
     * Contract: The subclass *must* define what happens when a search is performed.
     * @param query The user's search text.
     * @return The filtered list of items.
     */
    protected abstract fun performSearch(query: String): List<T>

    /**
     * Contract: The subclass *must* be able to tell the base class
     * what the *total* number of items is (for the "X of Y" string).
     */
    protected abstract fun getTotalItemCount(): Int

    /**
     * Contract: The subclass *must* provide the singular/plural name for its items.
     * Example: 'return if (count == 1) "task" else "tasks"'
     */
    protected abstract fun getItemName(): String

    // This is used to hold the dynamically created view.
    private var _rootView: View? = null

    /**
     * --- The Magic of Composition ---
     *
     * This 'onCreateView' is the core of this base class. Instead of just
     * inflating one layout, it *composes* a new layout dynamically.
     *
     * It creates a new, vertical 'LinearLayout' and then "injects"
     * the search bar at the top, and the subclass's content right below it.
     *
     * [LinearLayout]
     * |
     * +-- [FragmentSearchBinding] (The Search Bar)
     * |
     * +-- [VB] (The Subclass's Content, e.g., FragmentTasksBinding)
     *
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        // 1. Inflate the subclass's content binding (e.g., FragmentTasksBinding)
        _binding = inflateBinding(inflater, container)

        // 2. Inflate the search bar's binding (FragmentSearchBinding)
        _searchBinding = FragmentSearchBinding.inflate(inflater, container, false)

        // 3. Create the new root 'LinearLayout' programmatically.
        val rootView = binding.root
        val layout = LinearLayout(requireContext()).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        // 4. Add the search bar to the new layout (at the top)
        layout.addView(searchBinding.root)

        // 5. Add the subclass's content to the new layout (below the search)
        // (This 'if' block is a safety check to remove the view from any
        // previous parent, which can happen during re-creation)
        if (rootView.parent != null) {
            (rootView.parent as ViewGroup).removeView(rootView)
        }
        layout.addView(rootView, ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        ))

        // 6. Save and return the new, composed layout.
        _rootView = layout
        return layout
    }

    /**
     * Called immediately after 'onCreateView' finishes.
     * This is where we set up all our logic.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Call the subclass's "contract" method to set up its list
        setupRecyclerView()

        // Set up the listeners for our search bar
        setupSearch()

        // Apply the advanced keyboard-aware scrolling logic
        enhanceScrolling()

        // Show the initial "Total: X items" message
        updateSearchResults()
    }

    /**
     * Sets up the listeners for the search 'EditText'.
     */
    private fun setupSearch() {
        // 'doAfterTextChanged' is a listener that fires *after* every keystroke.
        // This creates the "live search" effect.
        searchBinding.etSearch.doAfterTextChanged { query ->
            currentSearchQuery = query?.toString()?.trim() ?: ""
            if (currentSearchQuery.isEmpty()) {
                // If the user clears the search, restore the original state.
                clearSearchAndRestoreState()
            } else {
                // Otherwise, perform the search and update the count.
                val results = performSearch(currentSearchQuery)
                searchResultsCount = results.size
                updateSearchResults()
            }
        }

        // This handles what happens when the user "taps out" of the search bar.
        searchBinding.etSearch.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus && currentSearchQuery.isEmpty()) {
                // If the user taps away and the bar is empty,
                // restore the original state (e.g., hide keyboard).
                restoreOriginalState()
            }
        }
    }

    /**
     * Updates the 'tvSearchResults' 'TextView' to show the
     * current state of the list (e.g., "Total", "No results", "Showing X of Y").
     */
    protected fun updateSearchResults() {
        val totalItems = getTotalItemCount()
        searchBinding.tvSearchResults.visibility = View.VISIBLE

        // 'when' is Kotlin's powerful version of 'switch'
        searchBinding.tvSearchResults.text = when {
            // Case 1: Search is active, but 0 results
            currentSearchQuery.isNotEmpty() && searchResultsCount == 0 -> "No results found"
            // Case 2: Search is active, with results
            currentSearchQuery.isNotEmpty() -> "Showing $searchResultsCount of $totalItems ${getItemName()}"
            // Case 3: Search is inactive (default state)
            else -> "Total: $totalItems ${getItemName()}"
        }
    }

    // A 'protected' helper to clear the search results count.
    protected open fun clearSearch() {
        searchResultsCount = 0
        updateSearchResults()
    }

    // A private helper to chain the 'clear' and 'restore' actions.
    private fun clearSearchAndRestoreState() {
        clearSearch()
        restoreOriginalState()
    }

    /**
     * Resets the UI to its original, non-searching state.
     */
    private fun restoreOriginalState() {
        // Remove the cursor/focus from the 'EditText'.
        searchBinding.etSearch.clearFocus()

        // Force the keyboard to hide.
        hideKeyboard()

        // Call the 'onRestoreOriginalState' hook, which the subclass
        // can implement to re-load its full list.
        onRestoreOriginalState()
    }

    /**
     * A utility function to force the soft keyboard to hide.
     */
    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(searchBinding.etSearch.windowToken, 0)
    }

    /**
     * A "hook" that subclasses can optionally override.
     * This is called by 'restoreOriginalState' to give the subclass
     * a chance to reset its list (e.g., 'viewModel.searchTasks("")').
     */
    protected open fun onRestoreOriginalState() {
        // Default implementation is empty. Subclasses provide the logic.
    }

    /**
     * A public method that can be called from outside (e.g., by the Activity)
     * to manually reset the search bar.
     */
    fun clearSearchManually() {
        searchBinding.etSearch.setText("")
        currentSearchQuery = ""
        clearSearchAndRestoreState()
    }

    /**
     * --- Advanced Keyboard & Inset Handling ---
     *
     * This is the most complex (and powerful) part of this class.
     * It finds the 'RecyclerView' and attaches a 'WindowInsetsListener'.
     * This listener *automatically* detects when the keyboard (IME)
     * or system navigation bars appear/disappear, and it adds/removes
     * padding from the bottom of the list so that the keyboard
     * *never* covers the last item.
     */
    private fun enhanceScrolling() {
        // 1. Find the RecyclerView inside the subclass's layout.
        val scrollable = findScrollableView(binding.root)
        scrollable?.let { v ->
            if (v is RecyclerView) {
                // 'clipToPadding = false' is essential. It allows the
                // RecyclerView's content to scroll *under* the padding area.
                v.clipToPadding = false
            }
            // 2. Save the *original* padding so we can restore it.
            val initialPadding = intArrayOf(v.paddingLeft, v.paddingTop, v.paddingRight, v.paddingBottom)

            // 3. Attach the modern Insets listener.
            ViewCompat.setOnApplyWindowInsetsListener(v) { _, insets ->
                // Get the system bar (nav bar) insets
                val sys = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                // Check if the keyboard (IME) is visible
                val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
                // Get the keyboard (IME) insets
                val ime = insets.getInsets(WindowInsetsCompat.Type.ime())

                // 4. Determine the *correct* amount of bottom padding to add.
                // If the keyboard is visible, use its height.
                // Otherwise, use the system nav bar's height.
                val bottom = if (imeVisible) ime.bottom else sys.bottom

                // 5. Get the height of the app's BottomNavigationView.
                // (This is a smart addition, ensuring we also don't
                // cover the list with the *main app navigation*).
                val bottomNavExtra = bottomNavHeight()

                // 6. Apply the new padding!
                v.updatePadding(
                    left = initialPadding[0],
                    top = initialPadding[1] + dp(8), // Add a little top padding
                    right = initialPadding[2],
                    // The final padding is:
                    //   Original Padding
                    // + The keyboard/system bar height
                    // + The app's BottomNav height
                    // + A little extra (26dp)
                    bottom = initialPadding[3] + bottom + bottomNavExtra + dp(26)
                )
                insets // Return the insets
            }
        }
    }

    /**
     * A recursive helper function to find the *first* scrollable view
     * (like a RecyclerView) inside a complex layout.
     */
    private fun findScrollableView(root: View): View? {
        if (root is RecyclerView) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val found = findScrollableView(root.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
    }

    /**
     * A utility to convert 'dp' (density-independent pixels) to 'px' (pixels).
     */
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    /**
     * A helper to get the height of the 'BottomNavigationView'.
     * It safely looks up the Material Design dimension, or
     * falls back to a standard 56dp.
     */
    private fun bottomNavHeight(): Int {
        val res = resources
        val id = res.getIdentifier("design_bottom_navigation_height", "dimen", requireContext().packageName)
        return if (id != 0) res.getDimensionPixelSize(id) else dp(56)
    }

    /**
     * --- CRITICAL: Memory Leak Prevention ---
     *
     * In Fragments, Views live longer than the Fragment's 'view' reference.
     * We *must* null out our ViewBinding properties in 'onDestroyView'
     * to prevent memory leaks.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        _searchBinding = null
        _rootView = null // Clear the dynamically created layout
    }
}