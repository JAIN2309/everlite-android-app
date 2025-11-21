package com.example.everlite.data.firebase

import android.util.Log
import com.example.everlite.notify.EmailNotifier
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 🔒 Firebase Logout Manager
 * (This is a Kdoc - a documentation block explaining the class)
 *
 * Securely logs out the currently logged-in Firebase user and sends
 * a professional HTML-styled confirmation email via Everlite’s SMTP system.
 *
 * ✅ Clean HTML email format
 * ✅ Coroutine-safe
 * ✅ Handles real logged-in user
 * ✅ Instant background delivery
 */
// '@Singleton' tells Hilt (our dependency injector) to create only ONE instance
// of this class for the entire application. This is perfect for managers.
@Singleton
// '@Inject constructor()' tells Hilt how to create this class.
// Hilt will automatically "inject" (provide) the 'emailNotifier' it needs.
class FirebaseLogoutManager @Inject constructor(
    private val emailNotifier: EmailNotifier
) {
    // A private, "read-only" (val) instance of the Firebase Auth service.
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()

    // A constant for our Logcat tag. Using the class name is a best practice.
    private val TAG = "FirebaseLogoutManager"

    /**
     * 🚀 Logout Workflow:
     * This is the main public function to log out a user.
     * The 'suspend' keyword means this function can be paused and resumed,
     * allowing it to perform long-running operations (like network calls)
     * without freezing the app's main thread.
     *
     * 1️⃣ Compose and send logout email asynchronously
     * 2️⃣ Perform Firebase sign-out securely
     */
    suspend fun logoutUser() {
        // Get the user who is currently signed in.
        val currentUser = auth.currentUser
        val email = currentUser?.email

        // Use the user's display name, or default to "User" if it's not set.
        val name = currentUser?.displayName ?: "User"

        // Safety check: If there's no email, we can't send one.
        // We log a warning and proceed directly to sign-out.
        if (email.isNullOrEmpty()) {
            Log.w(TAG, "⚠️ No email found for current user. Skipping email send.")
            performSignOut()
            return // Stop the function here.
        }

        Log.i(TAG, "📤 Logging out user: $name <$email>")

        // ✅ Step 1: Send logout email asynchronously (in the background)
        // We launch a *new* coroutine in the 'IO' (Input/Output) dispatcher.
        // 'Dispatchers.IO' is a special thread pool optimized for network calls and disk access.
        // This is "fire and forget" - we start the email sending but don't wait for it.
        // This makes the logout *feel* instantaneous to the user.
        CoroutineScope(Dispatchers.IO).launch {
            sendLogoutEmail(email, name)
        }

        // ✅ Step 2: Perform Firebase sign-out immediately.
        // This happens right away while the email is being sent in the background.
        performSignOut()
    }

    /**
     * 📧 Sends a professional logout confirmation email to the user.
     * This is 'private' because no other class needs to call it directly.
     */
    private fun sendLogoutEmail(email: String, name: String) {
        // A 'try/catch' block is crucial for network operations.
        // If the email fails to send (no internet, server error),
        // our app won't crash.
        try {
            // Get the current time and format it into a human-readable string.
            val formattedTime = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.getDefault())
                .format(System.currentTimeMillis())

            // A 'trimIndent()' block is a clean way to build multi-line strings
            // in Kotlin, removing leading whitespace.
            val details = """
            👤 Name: $name
            📧 Email: $email
            🕒 Logout Time: $formattedTime
            ✅ Status: Secure logout from Everlite Mobile App
        """.trimIndent()

            // Define the subject and title for the email.
            val subject = "👋 Logout Confirmation — Everlite"
            val title = "You’ve been securely logged out."

            // --- HTML Email Body ---
            // This multi-line string defines the full HTML and CSS for a
            // professional, modern-looking email, including dark mode support.
            val htmlBody = """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="UTF-8">
            <meta name="color-scheme" content="light dark">
            <style>
                /* --- Email CSS --- */
                body {
                    font-family: 'Segoe UI', Roboto, Arial, sans-serif;
                    background: #f4f7fb;
                    color: #333;
                    margin: 0;
                    padding: 20px;
                }
                .container {
                    max-width: 580px;
                    margin: auto;
                    background: #fff;
                    border-radius: 12px;
                    box-shadow: 0 4px 12px rgba(0,0,0,0.08);
                    overflow: hidden;
                }
                .header {
                    background: linear-gradient(135deg, #3f51b5, #5c6bc0);
                    color: #fff;
                    text-align: center;
                    padding: 20px;
                }
                .header h2 { margin: 0; font-size: 22px; }
                .content {
                    padding: 20px;
                    line-height: 1.6;
                    font-size: 15px;
                }
                .card {
                    background: #f8f9fc;
                    border-left: 4px solid #3f51b5;
                    border-radius: 8px;
                    padding: 12px 16px;
                    margin: 15px 0;
                    font-family: monospace;
                    font-size: 14px;
                }
                .footer {
                    text-align: center;
                    color: #888;
                    font-size: 13px;
                    margin-top: 25px;
                    padding: 12px;
                }
                /* --- Dark Mode Support --- */
                @media (prefers-color-scheme: dark) {
                    body { background: #181a1b; color: #e4e6eb; }
                    .container { background: #242526; }
                    .card { background: #3a3b3c; border-left-color: #7e86f5; color: #ddd; }
                    .footer { color: #aaa; }
                }
            </style>
        </head>
        <body>
            <div class="container">
                <div class="header">
                    <h2>👋 Logout Confirmation</h2>
                </div>
                <div class="content">
                    <p>Hey <b>$name</b>,</p>
                    <p>$title</p>

                    <div class="card">
                        <pre style="white-space: pre-wrap;">$details</pre>
                    </div>

                    <p>If this wasn’t you, please <b>log in again</b> and reset your password immediately for your security.</p>

                    <p style="margin-top:20px;">Warm regards,<br>
                    <b>Everlite Security Team</b><br>
                    ✉️ info.everlitemobileapp@gmail.com</p>
                </div>

                <div class="footer">
                    © ${Calendar.getInstance().get(Calendar.YEAR)} Everlite App. Built with ❤️ by Krish Jain and Burhan Shaikh<br>
                    <small>This is an automated message — please do not reply.</small>
                </div>
            </div>
        </body>
        </html>
        """.trimIndent()

            // --- Send the Email ---
            Log.i(TAG, "📨 Sending logout confirmation email to $email ...")
            // Use the injected 'emailNotifier' to send the email.
            // We're using 'notifyDelete' as a generic "send this HTML" function.
            emailNotifier.notifyDelete(subject, htmlBody, email)
            Log.i(TAG, "✅ Logout confirmation email successfully triggered for $email")

        } catch (e: Exception) {
            // Log any errors that occurred during the sending process.
            Log.e(TAG, "❌ Failed to send logout email: ${e.localizedMessage}", e)
        }
    }

    /**
     * 🔐 Secure Firebase sign-out.
     * This function's only job is to sign the user out from Firebase.
     */
    private fun performSignOut() {
        try {
            // The single command to log the user out of Firebase.
            auth.signOut()
            Log.i(TAG, "✅ Firebase sign-out complete.")
        } catch (e: Exception) {
            // This is very rare, but we log it just in case.
            Log.e(TAG, "⚠️ Error during sign-out: ${e.localizedMessage}", e)
        }
    }
}