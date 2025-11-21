package com.example.everlite

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle // The modern, lifecycle-safe way to collect Flows
import androidx.navigation.findNavController
import androidx.navigation.fragment.NavHostFragment // The "window" for all your fragments
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController // The magic function to link BottomNav to NavController
import com.example.everlite.databinding.ActivityMainBinding // ViewBinding
import com.example.everlite.utils.AppPreferencesController // Your custom settings manager
import kotlinx.coroutines.launch
import androidx.core.os.bundleOf // A KTX helper for creating 'Bundle' objects
import dagger.hilt.android.AndroidEntryPoint
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat // For reacting to the keyboard (IME)
import com.google.firebase.auth.FirebaseAuth

/**
 * [MainActivity]
 *
 * This is the *only* Activity in the main, logged-in part of the app.
 * It acts as a "shell" that hosts all the other Fragments
 * (Tasks, Notes, Settings, etc.) in its 'NavHostFragment'.
 *
 * This is a "Single-Activity Architecture."
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Activity.
// This is necessary for Hilt to work in the Fragments hosted by this Activity.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    // --- Properties ---

    // ViewBinding for this layout (activity_main.xml)
    private lateinit var binding: ActivityMainBinding

    // Your custom class for managing 'DataStore' (for Dark Mode, etc.)
    private lateinit var themeController: AppPreferencesController

    // The 'NavHostFragment' that hosts all our destination Fragments.
    private lateinit var navController: NavHostFragment

    // (This property is not used, but is part of standard Nav setup)
    private lateinit var appBarConfiguration: AppBarConfiguration

    // The Firebase Authentication service
    private lateinit var auth: FirebaseAuth

    /**
     * The entry point for the Activity. This is called when the screen is first created.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- ViewBinding Setup ---
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // --- 1. Authentication Check (The "Guard") ---
        // We initialize auth *first*.
        auth = FirebaseAuth.getInstance()

        // This is the "guard" that protects the app.
        if (auth.currentUser == null) {
            // If *no one* is logged in, do not proceed.
            // Immediately redirect back to the 'AuthActivity' (login screen).
            startActivity(Intent(this, AuthActivity::class.java))
            finish() // 'finish()' closes this 'MainActivity'
            return // 'return' stops the 'onCreate' method here.
        }

        // If we are here, 'auth.currentUser' is *not* null, so the user is logged in.
        Log.d("AuthCheck", "UID=" + FirebaseAuth.getInstance().currentUser?.uid)

        // --- 2. Toolbar Setup ---
        // Set our custom 'Toolbar' (from activity_main.xml) to act as the app's
        // official 'ActionBar'.
        setSupportActionBar(binding.toolbar)
        // We disable the default title because we have our own
        // custom 'TextView' in the toolbar layout.
        supportActionBar?.setDisplayShowTitleEnabled(false)

        // --- 3. Theme Setup ---
        // Initialize our 'DataStore' manager
        themeController = AppPreferencesController(this)

        // We launch a coroutine to *load* the user's saved theme preference.
        // This 'collect' block will run *immediately* with the saved value.
        lifecycleScope.launch {
            // 'repeatOnLifecycle(Lifecycle.State.CREATED)' is a safety wrapper.
            // It ensures this coroutine only runs when the Activity is 'CREATED'.
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                // 'collect' the 'isDarkMode' Flow.
                themeController.isDarkMode.collect { isDark ->
                    // 'setDarkMode' applies the theme (Day or Night)
                    // to the entire application.
                    themeController.setDarkMode(isDark)
                }
            }
        }

        // --- 4. Navigation & FAB Setup ---
        // These are the "brains" of the Activity.
        setupNavigation()
        setupFabClickListener()
    }

    /**
     * This is the "brain" of the MainActivity.
     * It connects the 'BottomNavigationView' to the 'NavHostFragment'
     * and controls the visibility of all UI "chrome" (FAB, Toolbar, etc.)
     * based on *which fragment* is currently visible.
     */
    private fun setupNavigation() {
        // 1. Get the 'NavHostFragment' from the layout
        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment

        // 2. Connect the 'BottomNavigationView' to the 'NavController'.
        // This is the "magic" line that makes the bottom nav
        // automatically handle fragment navigation.
        binding.bottomNav.setupWithNavController(navController.navController)

        // --- 3. Context-Aware UI Controller ---
        // This listener fires *every time* we navigate to a new screen.
        navController.navController.addOnDestinationChangedListener { _, destination, _ ->
            // 'when' is Kotlin's powerful version of 'switch'
            when (destination.id) {
                // --- Case 1: We are on a "main" list screen ---
                // (Notes, Tasks, Notebooks, Orgs)
                R.id.notesFragment -> {
                    binding.fabAdd.setImageResource(R.drawable.ic_note) // Set FAB icon
                    binding.fabAdd.show() // Show the FAB
                    binding.toolbar.visibility = View.VISIBLE // Show the Toolbar
                    binding.bottomNav.visibility = View.VISIBLE // Show the BottomNav
                }
                R.id.tasksFragment -> {
                    binding.fabAdd.setImageResource(R.drawable.ic_tasks)
                    binding.fabAdd.show()
                    binding.toolbar.visibility = View.VISIBLE
                    binding.bottomNav.visibility = View.VISIBLE
                }
                R.id.notebooksFragment -> {
                    binding.fabAdd.setImageResource(R.drawable.ic_notebooks)
                    binding.fabAdd.show()
                    binding.toolbar.visibility = View.VISIBLE
                    binding.bottomNav.visibility = View.VISIBLE
                }
                R.id.organizationsFragment -> {
                    binding.fabAdd.setImageResource(R.drawable.ic_organizations)
                    binding.fabAdd.show()
                    binding.toolbar.visibility = View.VISIBLE
                    binding.bottomNav.visibility = View.VISIBLE
                }

                // --- Case 2: We are on an "editor" screen ---
                // (e.g., NoteEditor, TaskEditor)
                // We want a "full-screen, focused" experience.
                R.id.noteEditorFragment,
                R.id.taskEditorFragment,
                R.id.notebookEditorFragment,
                R.id.organizationEditorFragment -> {
                    binding.fabAdd.hide() // Hide the FAB
                    binding.toolbar.visibility = View.GONE // Hide the Toolbar
                    binding.bottomNav.visibility = View.GONE // Hide the BottomNav
                }

                // --- Default Case ---
                // For any other screen (like Settings), just hide the FAB.
                else -> binding.fabAdd.hide()
            }
        }

        // --- 4. Advanced Keyboard (IME) Handling ---
        // This listener is a modern, powerful way to react to the
        // keyboard, system bars, and other "insets" (screen overlays).
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->

            // Check if the keyboard (IME) is currently visible
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())

            // Get the *total height* of the system bars OR the keyboard
            // (whichever is bigger).
            val bottomInsets = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            ).bottom

            // Get the ID of the current screen
            val destId = navController.navController.currentDestination?.id

            // --- Logic for BottomNav Visibility ---
            // We should show the BottomNav *only if*:
            // 1. The keyboard (IME) is *not* visible.
            // 2. We are *not* on an editor screen.
            val shouldShowBottomNav = !imeVisible &&
                    destId != R.id.noteEditorFragment &&
                    destId != R.id.taskEditorFragment &&
                    destId != R.id.notebookEditorFragment &&
                    destId != R.id.organizationEditorFragment

            binding.bottomNav.visibility = if (shouldShowBottomNav) View.VISIBLE else View.GONE

            // --- Logic for Keyboard Padding ---
            // This is the magic part. We set the 'padding' on the
            // 'navHostFragment' (the content area).
            // If the keyboard is visible, 'bottomInsets' will be its height,
            // "pushing" the content (like an 'EditText') up above the keyboard.
            // If the keyboard is not visible, 'bottomInsets' will be 0 (or
            // the nav bar height, which 'setPadding' handles correctly).
            binding.navHostFragment.setPadding(0, 0, 0, if (imeVisible) bottomInsets else 0)

            // Return the insets to be consumed.
            insets
        }
    }

    /**
     * Sets up the *single* Floating Action Button (FAB).
     * This listener is "context-aware" - its action changes
     * based on which fragment is currently visible.
     */
    private fun setupFabClickListener() {
        binding.fabAdd.setOnClickListener {
            // 'when' we click, check the ID of the current screen:
            when (navController.navController.currentDestination?.id) {

                // If on 'NotesFragment', navigate to the note editor
                // (passing 0L as the ID to mean "Create Mode")
                R.id.notesFragment -> {
                    val args = bundleOf("noteId" to 0L)
                    navController.navController.navigate(R.id.action_notes_to_noteEditor, args)
                }

                // If on 'TasksFragment', navigate to the task editor
                R.id.tasksFragment -> {
                    navController.navController.navigate(R.id.taskEditorFragment)
                }

                // If on 'NotebooksFragment', navigate to the notebook editor
                R.id.notebooksFragment -> {
                    navController.navController.navigate(R.id.notebookEditorFragment)
                }

                // If on 'OrganizationsFragment', navigate to the org editor
                R.id.organizationsFragment -> {
                    navController.navController.navigate(R.id.action_organizations_to_organizationEditor)
                }
            }
        }
    }

    // Note: Logout is handled in 'SettingsFragment',
    // which then navigates back to 'AuthActivity' and 'finish()'es
    // this 'MainActivity'. This is a clean separation of concerns.
}