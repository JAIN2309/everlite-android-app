package com.example.everlite

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.everlite.data.firebase.FirebaseManager
import com.example.everlite.databinding.ActivityAuthBinding // ViewBinding
import com.example.everlite.notify.EmailNotifier // Your custom email service
import com.example.everlite.utils.AppPreferencesController // ✅ Import Preferences
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient // The Google client
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth // Firebase Auth service
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider // The "link" between Google and Firebase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers // For background threads
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

/**
 * [AuthActivity] - The "Front Door" of the App
 *
 * This Activity handles all user authentication:
 * ✅ Email/Password Sign In
 * ✅ Email/Password Sign Up
 * ✅ Google Sign-In
 * ✅ Auto-login for returning users
 * ✅ Sends a "Welcome" email on successful login
 */
// '@AndroidEntryPoint' tells Hilt to enable dependency injection in this Activity.
@AndroidEntryPoint
class AuthActivity : AppCompatActivity() {

    // --- Properties ---

    // ViewBinding for this layout (activity_auth.xml)
    private lateinit var binding: ActivityAuthBinding

    // '@Inject' tells Hilt to provide these dependencies for us.
    @Inject lateinit var auth: FirebaseAuth
    @Inject lateinit var googleSignInClient: GoogleSignInClient
    @Inject lateinit var firebaseManager: FirebaseManager
    @Inject lateinit var emailNotifier: EmailNotifier

    // ✅ Add Preferences Controller to save login time
    private lateinit var preferencesController: AppPreferencesController

    /**
     * 'companion object' holds "static" constants for the class.
     */
    companion object {
        // A 'TAG' for all our Logcat messages, for easy debugging
        private const val TAG = "AuthActivity"
        // This is a "Request Code". It's a unique number we send
        // with the Google Sign-In Intent. When the result comes back,
        // we check for this number in 'onActivityResult' to know
        // *who* is sending us the result.
        private const val RC_SIGN_IN = 9001
    }

    /**
     * The entry point for the Activity. This is called when the screen is first created.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- ViewBinding Setup ---
        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // ✅ Initialize Preferences Controller
        preferencesController = AppPreferencesController(this)

        // --- Hilt/DI Initialization ---
        // (Note: Hilt @Injects are not ready until *after* 'super.onCreate()'.
        // This 'auth' init is a bit redundant since Hilt injects it,
        // but it's harmless.)
        auth = FirebaseAuth.getInstance()

        // --- Google Sign-In Setup ---
        // We configure the Google Sign-In options.
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            // 'requestIdToken' is CRITICAL. This asks Google for a special
            // token that we can exchange with *Firebase* to log in.
            // The 'getString' call pulls the ID from your 'strings.xml'.
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail() // Ask for the user's email address
            .build()

        // (This is also redundant with Hilt, but required if not using Hilt)
        googleSignInClient = GoogleSignIn.getClient(this, gso)

        // --- 🚀 AUTO-LOGIN CHECK ---
        // This is the first and most important check.
        // Is a user *already* logged in from a previous session?
        val currentUser = auth.currentUser
        if (currentUser != null) {
            // Yes! Don't even show this screen.
            // Immediately navigate to the main app.
            navigateToMainActivity()
            return // 'return' stops the 'onCreate' method here.
        }

        // --- Setup for New Users ---
        // If 'currentUser' was null, the user is *not* logged in.
        // We proceed to set up the click listeners for the buttons.
        setupClickListeners()
    }

    /**
     * A private helper to wire up all the buttons on the screen.
     */
    private fun setupClickListeners() {
        // --- Email/Password Sign In ---
        binding.btnSignIn.setOnClickListener {
            val email = binding.etSignInEmail.text.toString().trim()
            val password = binding.etSignInPassword.text.toString().trim()
            signInWithEmail(email, password)
        }

        // --- Email/Password Sign Up ---
        binding.btnSignUp.setOnClickListener {
            val email = binding.etSignUpEmail.text.toString().trim()
            val password = binding.etSignUpPassword.text.toString().trim()
            val confirmPassword = binding.etSignUpConfirmPassword.text.toString().trim()
            signUpWithEmail(email, password, confirmPassword)
        }

        // --- Google Sign In ---
        // Both Google buttons do the same thing: start the Google flow.
        binding.btnSignInWithGoogle.setOnClickListener {
            showLoading(true)
            signInWithGoogle()
        }
        binding.btnSignUpWithGoogle.setOnClickListener {
            showLoading(true)
            signInWithGoogle()
        }

        // --- UI Toggles ---
        // These just show/hide the "Sign In" vs "Sign Up" forms.
        binding.tvSwitchToSignUp.setOnClickListener {
            toggleAuthMode(isSignUp = true)
        }
        binding.tvSwitchToSignIn.setOnClickListener {
            toggleAuthMode(isSignUp = false)
        }
    }

    /**
     * A helper to just show/hide the Sign In vs. Sign Up layouts.
     */
    private fun toggleAuthMode(isSignUp: Boolean) {
        if (isSignUp) {
            binding.layoutSignIn.visibility = View.GONE
            binding.layoutSignUp.visibility = View.VISIBLE
            binding.tvTitle.text = "Create Account"
        } else {
            binding.layoutSignUp.visibility = View.GONE
            binding.layoutSignIn.visibility = View.VISIBLE
            binding.tvTitle.text = "Welcome Back"
        }
    }

    /**
     * Starts the Google Sign-In process.
     */
    private fun signInWithGoogle() {
        // 1. Get the 'Intent' (the "request to open a screen") from the Google Client.
        val signInIntent = googleSignInClient.signInIntent

        // 2. Launch that Intent. This will open the Google "Choose an Account"
        //    dialog over our app.
        // We 'startActivityForResult' because we *expect a result back*
        // (i.e., which account the user picked).
        // We pass our 'RC_SIGN_IN' (9001) code so we know who sent the result.
        startActivityForResult(signInIntent, RC_SIGN_IN)
    }

    /**
     * This is the "callback" function.
     * It's called automatically by Android *after* the Google
     * "Choose an Account" screen closes.
     */
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)

        // 1. Check if the result is from *our* Google Sign-In request.
        if (requestCode == RC_SIGN_IN) {
            // 2. Get the 'Task' (the result) from the 'Intent' data.
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)

            // 3. Pass this 'Task' to our helper to be parsed.
            handleSignInResult(task)
        }
    }

    /**
     * A helper to parse the result from the Google Sign-In Task.
     */
    private fun handleSignInResult(completedTask: Task<GoogleSignInAccount>) {
        try {
            // 1. --- Success ---
            // This 'getResult' call will succeed *if* the user
            // successfully picked an account.
            // 'ApiException' is the specific error it throws on failure.
            val account = completedTask.getResult(ApiException::class.java)

            // 2. Log success and get the *ID Token* from the account.
            Log.d(TAG, "firebaseAuthWithGoogle: ${account.id}")

            // 3. This is the goal: Pass this *Google ID Token* to *Firebase*
            //    to perform the *actual* login.
            firebaseAuthWithGoogle(account.idToken!!)

        } catch (e: ApiException) {
            // --- Failure ---
            // The user cancelled, or there was a network error.
            Log.w(TAG, "Google sign in failed", e)
            showLoading(false) // Hide the progress bar
            Toast.makeText(this, "Google sign in failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * --- This is the most important part of Google Sign-In ---
     * This function "exchanges" the Google ID Token for a
     * *Firebase Auth Credential*, and then signs the user into *Firebase*.
     *
     * @param idToken The token we got from 'handleSignInResult'.
     */
    private fun firebaseAuthWithGoogle(idToken: String) {
        // 1. Create the credential (the "ticket") using the token.
        val credential = GoogleAuthProvider.getCredential(idToken, null)

        // 2. Tell Firebase Auth to sign in using this "ticket".
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task ->
                showLoading(false) // Hide the progress bar
                if (task.isSuccessful) {
                    // --- Success ---
                    Log.d(TAG, "signInWithCredential:success")
                    val user = auth.currentUser
                    updateUI(user) // Go to the "success" handler
                } else {
                    // --- Failure ---
                    Log.w(TAG, "signInWithCredential:failure", task.exception)
                    Toast.makeText(
                        this,
                        "Authentication failed: ${task.exception?.message}",
                        Toast.LENGTH_SHORT
                    ).show()
                    updateUI(null)
                }
            }
    }

    /**
     * A central "success" handler. Called after *any* successful
     * login (Email or Google).
     *
     * @param user The 'FirebaseUser' who just logged in.
     */
    private fun updateUI(user: FirebaseUser?) {
        if (user != null) {
            // 1. Show a welcome message
            Toast.makeText(this, "Welcome ${user.displayName ?: "User"}!", Toast.LENGTH_SHORT).show()

            // ✅ 2. SAVE LOGIN TIME (This fixes the "Just Now" issue)
            preferencesController.setLastLoginTime(System.currentTimeMillis())

            // 3. Send the "Welcome" email (in the background)
            sendLoginSuccessEmail(user)

            // 4. Navigate to the main app
            navigateToMainActivity()
        } else {
            // (This is a failure case, e.g., if 'user' was null)
            Toast.makeText(this, "Please sign in to continue", Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * A helper to build and send the "Welcome" email on a background thread.
     */
    private fun sendLoginSuccessEmail(user: FirebaseUser) {
        val email = user.email ?: return // If no email, can't send.
        val name = user.displayName ?: "User"

        // Get the current time for the email body
        val formattedTime = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
            .format(System.currentTimeMillis())

        // Build the 'details' string
        val details = """
        👤 Name: $name
        📧 Email: $email
        🕒 Login Time: $formattedTime
        ✅ Status: Successfully logged into Everlite App
    """.trimIndent()

        // We launch this in a 'CoroutineScope' on the 'IO' (background)
        // dispatcher. This is "fire and forget." The UI does *not* wait
        // for this to finish, so the login feels instantaneous.
        CoroutineScope(Dispatchers.IO).launch {
            try {
                Log.i(TAG, "📧 Sending login confirmation email to $email ...")
                // We re-use 'notifyDelete' as a generic "send this HTML" function.
                emailNotifier.notifyDelete("🎉 Welcome back to Everlite!", details, email)
                Log.i(TAG, "✅ Login confirmation email sent to $email")
            } catch (e: Exception) {
                // We just log the error. We don't bother the user if
                // the *welcome email* fails to send.
                Log.e(TAG, "❌ Failed to send login email: ${e.localizedMessage}", e)
            }
        }
    }

    /**
     * A helper function to navigate to the 'MainActivity'.
     */
    private fun navigateToMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        // **CRITICAL FLAGS**
        // These flags 'NEW_TASK' and 'CLEAR_TASK' work together
        // to *completely wipe the navigation history*.
        // This prevents the user from hitting the "back" button
        // on the main screen and ending up back *here* (the login screen).
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish() // 'finish()' closes this 'AuthActivity'.
    }

    /**
     * Handles the standard Firebase "Email & Password" sign-in.
     */
    private fun signInWithEmail(email: String, password: String) {
        // --- Validation ---
        if (email.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Email and Password required", Toast.LENGTH_SHORT).show()
            return
        }

        showLoading(true) // Show progress bar

        // --- Firebase Call ---
        auth.signInWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                showLoading(false) // Hide progress bar
                if (task.isSuccessful) {
                    // --- Success ---
                    val user = auth.currentUser
                    updateUI(user) // Go to the "success" handler
                } else {
                    // --- Failure ---
                    Toast.makeText(
                        this,
                        "Authentication failed: ${task.exception?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                    updateUI(null)
                }
            }
    }

    /**
     * Handles the standard Firebase "Email & Password" sign-up.
     */
    private fun signUpWithEmail(email: String, password: String, confirmPassword: String) {
        // --- Validation ---
        if (password != confirmPassword) {
            Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show()
            return
        }

        showLoading(true) // Show progress bar

        // --- Firebase Call ---
        auth.createUserWithEmailAndPassword(email, password)
            .addOnCompleteListener(this) { task ->
                showLoading(false) // Hide progress bar
                if (task.isSuccessful) {
                    // --- Success ---
                    val user = auth.currentUser
                    updateUI(user) // Go to the "success" handler
                } else {
                    // --- Failure ---
                    Toast.makeText(
                        this,
                        "Sign up failed: ${task.exception?.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    /**
     * A helper to show/hide the 'ProgressBar' and enable/disable
     * all buttons to prevent double-clicks while loading.
     */
    private fun showLoading(isLoading: Boolean) {
        binding.progressBar.visibility = if (isLoading) View.VISIBLE else View.GONE
        binding.btnSignIn.isEnabled = !isLoading
        binding.btnSignUp.isEnabled = !isLoading
        binding.btnSignInWithGoogle.isEnabled = !isLoading
        binding.btnSignUpWithGoogle.isEnabled = !isLoading
    }

    /**
     * This 'signOut' function is not called by anything in *this* file,
     * but it's a good public utility function to have.
     * It correctly signs out of *both* Firebase and Google.
     */
    fun signOut() {
        // 1. Sign out of Firebase
        auth.signOut()

        // 2. Sign out of Google
        googleSignInClient.signOut().addOnCompleteListener(this) {
            // 3. When *both* are done, navigate back to this 'AuthActivity'
            Toast.makeText(this, "Signed out successfully", Toast.LENGTH_SHORT).show()
            val intent = Intent(this, AuthActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }
    }

    /**
     * This is an Android Lifecycle method. It's called *after* 'onCreate'
     * and also every time the user *returns* to this screen.
     */
    override fun onStart() {
        super.onStart()
        // We run the "auto-login" check here *again* as a safety net.
        // This ensures that if the user hits "back" to this screen
        // *while they are logged in*, it just sends them forward
        // to 'MainActivity' again.
        val currentUser = auth.currentUser
        if (currentUser != null) navigateToMainActivity()
    }
}