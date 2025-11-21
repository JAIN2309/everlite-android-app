package com.example.everlite.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge // For modern edge-to-edge screen display
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope // For launching coroutines safely
import coil.load // The main extension function for the Coil image loading library
import coil.transform.CircleCropTransformation // A transformation to make images circular
import com.example.everlite.MainActivity
import com.example.everlite.R
import com.example.everlite.databinding.ActivityProfileBinding // ViewBinding for this layout
import com.example.everlite.notify.IntentEmailNotifier // Your custom email service
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Dispatchers // For switching to a background thread (IO)
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await // A KTX helper to use 'suspend' with Firebase Tasks
import kotlinx.coroutines.withContext // For switching back to the Main (UI) thread

/**
 * [ProfileActivity]
 *
 * This Activity serves as the "Edit Profile" screen for the user.
 * It is responsible for:
 * 1. Loading the user's current profile data (name, email, photo, phone)
 * from both Firebase Auth and Firebase Realtime Database.
 * 2. Allowing the user to edit their name and phone number.
 * 3. Saving the updated data back to *both* Firebase services.
 * 4. Providing visual feedback (ProgressBar, Snackbar) during the save operation.
 */
class ProfileActivity : AppCompatActivity() {

    // ViewBinding property for safely accessing UI elements.
    private lateinit var binding: ActivityProfileBinding

    // A 'val' (read-only) instance of the Firebase Authentication service.
    // We use this to get the *current user*.
    private val auth = FirebaseAuth.getInstance()

    // A 'val' instance of the Firebase Realtime Database, pointed at your
    // specific "asia-southeast1" instance.
    private val db = FirebaseDatabase.getInstance(
        "https://everlite-4fab5-default-rtdb.asia-southeast1.firebasedatabase.app"
    )

    // The email notifier service.
    // This uses 'by lazy', which is a Kotlin performance optimization.
    // The 'IntentEmailNotifier' will *not* be created until the
    // *first time* the 'notifier' property is actually used (e.g., in 'saveProfileChanges').
    // This speeds up the 'onCreate' method.
    private val notifier by lazy { IntentEmailNotifier(applicationContext) }

    /**
     * The entry point for the Activity. This is called when the screen is first created.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // enableEdgeToEdge() allows the app to draw under the system
        // status bar and navigation bar for a modern, full-screen look.
        enableEdgeToEdge()

        // Standard ViewBinding inflation
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Call our helper functions to set up the screen
        setupUI()
        loadUserData()

        // Set click listeners
        binding.btnSave.setOnClickListener { saveProfileChanges() }

        // 'finish()' is the Android command to close the current
        // Activity and return to the previous screen (in this case, SettingsFragment).
        binding.btnBack.setOnClickListener { finish() }
    }

    /**
     * A helper function for one-time UI setup (e.g., styling).
     */
    private fun setupUI() {
        // Sets the status bar color (only works if not in full edge-to-edge mode)
        window.statusBarColor = getColor(R.color.white)
        // Ensure the progress bar is hidden when the screen first loads
        binding.progressBar.visibility = View.GONE
    }

    /**
     * Fetches the user's data from Firebase and populates the UI fields.
     */
    private fun loadUserData() {
        // 1. Get the 'FirebaseUser' object from the Auth service.
        val user = auth.currentUser

        // 2. Load the profile image using Coil.
        binding.ivProfile.load(user?.photoUrl) {
            crossfade(true) // Smooth fade-in animation
            // Show 'ic_person' as a fallback while loading...
            placeholder(R.drawable.ic_person)
            // ...or if the URL is invalid or fails to load.
            error(R.drawable.ic_person)
            // Apply the 'CircleCropTransformation' to make the image round.
            transformations(CircleCropTransformation())
        }

        // 3. Populate the 'Name' and 'Email' fields from the Auth object.
        // The '?: ""' (elvis operator) provides a blank string if the value is null.
        binding.etName.setText(user?.displayName ?: "")
        binding.tvEmail.text = user?.email ?: ""

        // 4. Load *extra* profile data (like 'phone') from the Realtime Database.
        val uid = user?.uid ?: return // Safety check: if no UID, stop.

        // This is a one-time 'get()' call to the database path: /users/{USER_ID}/profile
        db.getReference("users").child(uid).child("profile").get().addOnSuccessListener { snap ->
            // When the data arrives, get the 'phone' value and set it.
            val phone = snap.child("phone").getValue(String::class.java)
            binding.etPhone.setText(phone ?: "")
        }
    }

    /**
     * Saves the user's changes back to Firebase.
     * This function runs on a background thread.
     */
    private fun saveProfileChanges() {
        // 1. Get the current user and the new data from the UI
        val user = auth.currentUser ?: return // Safety check
        val newName = binding.etName.text?.toString()?.trim().orEmpty()
        val newPhone = binding.etPhone.text?.toString()?.trim().orEmpty()

        // 2. Validation: If nothing changed, just show a message and stop.
        if (newName.isEmpty() && newPhone.isEmpty()) {
            Snackbar.make(binding.root, "Nothing to update", Snackbar.LENGTH_SHORT).show()
            return
        }

        // 3. Show loading feedback
        binding.progressBar.visibility = View.VISIBLE

        // 4. Launch a coroutine for the background work.
        // 'lifecycleScope.launch' is safe: it's tied to the Activity's lifecycle.
        // 'Dispatchers.IO' is crucial: it moves this *entire* block
        // off the Main (UI) thread, so the app doesn't freeze.
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                // --- 5.A: Update Firebase Auth ---
                // 'UserProfileChangeRequest' is how you update the *Auth* object.
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(newName.ifEmpty { user.displayName }) // Keep old name if new one is empty
                    .build()

                // '.await()' is a 'suspend' function. It "pauses" the coroutine
                // until Firebase confirms the update is complete.
                user.updateProfile(profileUpdate).await()

                // --- 5.B: Update Firebase Realtime Database ---
                // We save the extra data (like 'phone') to our Realtime DB.
                val data = hashMapOf<String, Any>(
                    "displayName" to newName,
                    "phone" to newPhone
                )
                // '.await()' pauses again until this save is complete.
                db.getReference("users").child(user.uid).child("profile").updateChildren(data).await()

                // --- 5.C: Send Notification (Fire-and-Forget) ---
                // This call runs asynchronously on its own thread,
                // so we don't 'await' it.
                notifier.notifyUpdate(
                    entity = "User Profile",
                    oldDetails = "Previous name: ${user.displayName}",
                    newDetails = "New name: $newName\nNew phone: $newPhone"
                )

                // --- 6.A: Handle Success (Back on the Main Thread) ---
                // We *must* switch back to the 'Main' thread to touch any UI.
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE

                    // Show a green "success" snackbar
                    val snackbar = Snackbar.make(
                        binding.root,
                        "Profile updated successfully 🎉",
                        Snackbar.LENGTH_LONG
                    )
                    snackbar.setBackgroundTint(getColor(R.color.teal_600))
                    snackbar.setTextColor(getColor(R.color.white))
                    snackbar.show()

                    // --- 6.B: Navigate Back ---
                    // 'postDelayed' runs this code after a 1.5s delay,
                    // giving the user time to read the snackbar.
                    binding.root.postDelayed({
                        // We create a new Intent to go *back* to 'MainActivity'
                        val intent = Intent(this@ProfileActivity, MainActivity::class.java)
                        // This 'putExtra' is a custom signal to tell
                        // MainActivity to open the 'settings' tab.
                        intent.putExtra("navigate_to", "settings")
                        // These flags are important: they tell Android, "If 'MainActivity'
                        // is already running, just bring it to the front instead
                        // of creating a new one." This keeps the navigation stack clean.
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                        // Add a small fade animation
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        // Finally, 'finish()' (close) this ProfileActivity.
                        finish()

                    }, 1500)
                }

            } catch (e: Exception) {
                // --- 7. Handle Failure (Back on the Main Thread) ---
                // If anything in the 'try' block crashed (e.g., no internet),
                // this 'catch' block will run.
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    // Show a red "error" snackbar
                    Snackbar.make(binding.root, "Failed: ${e.message}", Snackbar.LENGTH_LONG).show()
                }
            }
        }
    }
}