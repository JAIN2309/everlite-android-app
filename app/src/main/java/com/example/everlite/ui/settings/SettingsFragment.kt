package com.example.everlite.ui.settings

import android.animation.ObjectAnimator
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle // The modern, lifecycle-safe way to collect Flows
import com.example.everlite.AboutActivity
import com.example.everlite.AuthActivity
import com.example.everlite.BuildConfig // Auto-generated class to access 'build.gradle' values
import com.example.everlite.R
import com.example.everlite.data.firebase.FirebaseLogoutManager // Your custom logout class
import com.example.everlite.databinding.FragmentSettingsBinding // ViewBinding
import com.example.everlite.utils.AppPreferencesController // Your custom settings manager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder // Modern Material dialog
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers // For switching to a background thread (IO)
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext // For switching back to the Main (UI) thread
import javax.inject.Inject // Hilt's 'Inject' annotation

/**
 * [SettingsFragment]
 *
 * This Fragment is the main "settings" hub for the user. It allows them to:
 * 1. Navigate to their Profile.
 * 2. Toggle app settings like Dark Mode.
 * 3. Navigate to the "About" screen.
 * 4. Share the app.
 * 5. Log out of their account.
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Fragment.
// This allows us to use the '@Inject' annotation.
@AndroidEntryPoint
class SettingsFragment : Fragment() {

    // --- ViewBinding ---
    // This is the standard, memory-safe way to use ViewBinding in Fragments.
    private var _binding: FragmentSettingsBinding? = null
    // 'binding' is a non-null "getter" that we use everywhere else.
    private val binding get() = _binding!!

    // --- Properties ---

    // This is your custom class for managing 'DataStore' or 'SharedPreferences'.
    private lateinit var preferencesController: AppPreferencesController

    // '@Inject' tells Hilt: "Please find a 'FirebaseLogoutManager'
    // (which you know how to create because it's '@Singleton')
    // and provide it to this 'logoutManager' variable."
    // 'lateinit' means Hilt will initialize this *for us* after
    // the Fragment is created but before 'onViewCreated'.
    @Inject
    lateinit var logoutManager: FirebaseLogoutManager

    /**
     * Called to create the Fragment's view hierarchy.
     * This is where we "inflate" the XML layout.
     */
    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        // We initialize our preferences controller, passing it the 'context'.
        preferencesController = AppPreferencesController(requireContext())
        return binding.root
    }

    /**
     * Called immediately after 'onCreateView()' has returned.
     * This is the perfect place to set up listeners and observe data.
     */
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // --- 1. Observe Live Data ---
        // We launch a coroutine to observe our settings 'Flows'
        viewLifecycleOwner.lifecycleScope.launch {
            // 'repeatOnLifecycle(Lifecycle.State.STARTED)' is the *best practice*
            // for collecting Flows in the UI. It automatically starts
            // collecting when the Fragment is 'STARTED' (visible)
            // and *stops* when it's 'STOPPED' (backgrounded), saving resources
            // and preventing crashes.
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {

                // --- Observe Dark Mode ---
                // We launch a *nested* coroutine to collect the 'isDarkMode' Flow.
                launch {
                    preferencesController.isDarkMode.collect { isDark ->
                        // This block re-runs *every time* the 'isDarkMode'
                        // preference changes in our 'preferencesController'.
                        // We update the switch's state to match.
                        binding.switchDarkMode.isChecked = isDark
                    }
                }

                // (You could launch another nested coroutine here to
                // observe 'isOfflineMode', for example)
            }
        }

        // --- 2. Set Up Click Listeners ---

        // Navigate to the 'ProfileActivity' screen
        binding.layoutProfileEntry.setOnClickListener {
            startActivity(Intent(requireContext(), ProfileActivity::class.java))
        }

        // Handle the Dark Mode toggle
        // This is the *other* direction: the user *changes* the switch.
        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            // We call our controller to *save* the new 'isChecked' value.
            preferencesController.setDarkMode(isChecked)
        }

        // Navigate to the 'AboutActivity' screen
        binding.layoutAbout.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }

        // --- Share App (via Android Share Sheet) ---
        binding.layoutShareApp.setOnClickListener {
            val appPackage = requireContext().packageName
            val playStoreUrl = "https://play.google.com/store/apps/details?id=$appPackage"

            // 1. Create a standard 'ACTION_SEND' Intent
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain" // We are sharing plain text
                putExtra(Intent.EXTRA_SUBJECT, "Check out Everlite")
                putExtra(Intent.EXTRA_TEXT, playStoreUrl) // The content to share
            }
            // 2. 'createChooser' shows the "Share with..." dialog
            startActivity(Intent.createChooser(shareIntent, "Share App"))
        }

        // --- Logout ---
        binding.layoutLogout.setOnClickListener {
            // We don't log out immediately. First, we show a
            // confirmation dialog as a safety net.
            showLogoutDialog()
        }

        // --- 3. Set Dynamic UI ---
        // Get the app version (e.g., "1.0") from 'BuildConfig'
        // (which is auto-generated from your 'build.gradle' file).
        val versionName = BuildConfig.VERSION_NAME
        binding.tvVersion.text = "Version $versionName"
    }

    /**
     * A private helper to show a "safety net" dialog before logging out.
     */
    private fun showLogoutDialog() {
        val user = FirebaseAuth.getInstance().currentUser
        // Get the user's name or email to personalize the dialog.
        val who = user?.displayName ?: user?.email ?: getString(R.string.app_name)

        MaterialAlertDialogBuilder(requireContext())
            .setIcon(R.drawable.ic_logout) // Set a title icon
            .setTitle("Log out")
            .setMessage("Are you sure you want to log out as $who?")
            .setPositiveButton("Log out") { d, _ ->
                d.dismiss() // Close the dialog
                performSignOut() // Start the actual logout process
            }
            .setNegativeButton("Cancel", null) // "Cancel" does nothing
            .show()
    }

    /**
     * The core logout function.
     * This performs a *two-part* logout and then navigates to the Auth screen.
     */
    private fun performSignOut() {
        val user = FirebaseAuth.getInstance().currentUser
        val email = user?.email ?: "Unknown"
        val name = user?.displayName ?: "User"

        // --- 1. Custom Logout Logic (Firebase Auth + Email) ---
        // We launch this in an 'IO' (background) coroutine because
        // 'logoutManager.logoutUser()' does network I/O (sending email).
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                // 'logoutUser()' is a 'suspend' function that handles:
                // 1. Sending the "You have logged out" email.
                // 2. Calling 'FirebaseAuth.getInstance().signOut()'.
                logoutManager.logoutUser()

                // --- Success: Switch back to the Main thread for UI ---
                withContext(Dispatchers.Main) {
                    showLogoutSuccessAndNavigate()
                }
            } catch (e: Exception) {
                // --- Failure: Switch back to the Main thread for UI ---
                withContext(Dispatchers.Main) {
                    Snackbar.make(binding.root, "Logout failed: ${e.localizedMessage}", Snackbar.LENGTH_LONG).show()
                }
            }
        }

        // --- 2. Google-Specific Logout ---
        // This is a CRITICAL step. 'FirebaseAuth.signOut()' logs you
        // out of *Firebase*, but it does *not* log you out of *Google*.
        // If we don't do this, the next time the user clicks "Sign in with Google",
        // it will *automatically* log them in as the same user,
        // without asking for an account.
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        val googleClient = GoogleSignIn.getClient(requireContext(), gso)
        // This 'signOut()' clears the Google token from this device.
        googleClient.signOut()
    }

    /**
     * A helper function for UI "polish" after a successful logout.
     * It shows a "pop" animation, a 'Snackbar', and then navigates
     * back to the 'AuthActivity' (login screen).
     */
    private fun showLogoutSuccessAndNavigate() {
        // --- 1. "Pop" Animation ---
        // We animate the 'layoutLogout' button that was just clicked.
        val target = binding.layoutLogout
        // Animate the 'scaleX' property from 1f -> 1.06f (bounces out) -> 1f (bounces back)
        ObjectAnimator.ofFloat(target, View.SCALE_X, 1f, 1.06f, 1f).apply {
            duration = 280
            interpolator = OvershootInterpolator() // A "bouncy" animation style
            start()
        }
        ObjectAnimator.ofFloat(target, View.SCALE_Y, 1f, 1.06f, 1f).apply {
            duration = 280
            interpolator = OvershootInterpolator()
            start()
        }

        // --- 2. Show Success Message ---
        Snackbar.make(binding.root, "Signed out successfully", Snackbar.LENGTH_SHORT).show()

        // --- 3. Navigate to Login Screen ---
        // 'postDelayed' runs this code after a 650ms delay,
        // giving the user time to *see* the animation and 'Snackbar'.
        binding.root.postDelayed({
            // Create an Intent to go back to the 'AuthActivity' (login screen)
            val intent = Intent(requireContext(), AuthActivity::class.java).apply {
                // **CRITICAL FLAGS**
                // These flags 'NEW_TASK' and 'CLEAR_TASK' work together
                // to *completely wipe the navigation history*.
                // This prevents the user from hitting the "back" button
                // on the login screen and ending up back *inside* the
                // logged-in app. This is a vital security step.
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            startActivity(intent)
            // 'finish()' the current 'MainActivity' (which holds this Fragment)
            // to remove it from memory.
            requireActivity().finish()
        }, 650)
    }

    /**
     * --- CRITICAL: Memory Leak Prevention ---
     *
     * Called when the Fragment's view is being destroyed.
     * We *must* set '_binding' to 'null' here. This breaks the
     * binding's reference to the (now destroyed) view, preventing
     * a memory leak.
     */
    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}