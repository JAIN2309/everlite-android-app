package com.example.everlite.notify

import android.content.Context
import android.util.Log
import com.example.everlite.BuildConfig
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.util.*
import javax.mail.*
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage

/**
 * 📧 Everlite Corporate Email Notifier
 *
 * Sends instant background emails for CRUD operations using Gmail SMTP.
 * ✅ Works for the *currently logged-in user* or a passed-in email (for logout).
 * ✅ Secure & retry-safe
 */
interface EmailNotifier {
    fun notifyCreate(entity: String, details: String)
    fun notifyUpdate(entity: String, oldDetails: String, newDetails: String)
    fun notifyDelete(entity: String, details: String, recipientEmail: String? = null)
}

@Singleton
class IntentEmailNotifier @Inject constructor(
    @ApplicationContext private val context: Context
) : EmailNotifier {

    private val TAG = "EmailNotifier"

    // ✅ SMTP configuration
    private val smtpHost = "smtp.gmail.com"
    private val smtpPort = "587"
    private val senderEmail = "info.everlitemobileapp@gmail.com"
    private val senderPassword = BuildConfig.GMAIL_APP_PASSWORD // ⚠️ Gmail App Password only

    // ✅ Lazy session initialization (thread-safe)
    private val mailSession: Session by lazy {
        val props = Properties().apply {
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.host", smtpHost)
            put("mail.smtp.port", smtpPort)
            put("mail.smtp.connectiontimeout", "10000")
            put("mail.smtp.timeout", "10000")
            put("mail.smtp.writetimeout", "10000")
        }

        Session.getInstance(props, object : Authenticator() {
            override fun getPasswordAuthentication() =
                PasswordAuthentication(senderEmail, senderPassword)
        })
    }

    /**
     * Returns current Firebase user email OR fallback admin.
     */
    private fun currentRecipient(): String {
        val email = FirebaseAuth.getInstance().currentUser?.email ?: "admin@everlite.com"
        Log.d(TAG, "📩 Current Firebase user email: $email")
        return email
    }

    private fun buildHtmlBody(title: String, details: String, name: String?): String {
        val currentYear = Calendar.getInstance().get(Calendar.YEAR)
        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
            <meta charset="UTF-8">
            <meta name="color-scheme" content="light dark">
            <style>
                body {
                    font-family: 'Segoe UI', Roboto, Arial, sans-serif;
                    background: #f4f7fb;
                    color: #333;
                    margin: 0;
                    padding: 20px;
                }
                .container {
                    max-width: 600px;
                    margin: auto;
                    background: #fff;
                    border-radius: 12px;
                    box-shadow: 0 4px 12px rgba(0,0,0,0.1);
                    overflow: hidden;
                }
                .header {
                    background: linear-gradient(135deg, #3f51b5, #5c6bc0);
                    color: #fff;
                    text-align: center;
                    padding: 24px;
                }
                .header h2 { margin: 0; font-size: 22px; }
                .content {
                    padding: 20px;
                    line-height: 1.6;
                }
                .info {
                    background: #f3f4f6;
                    padding: 12px;
                    border-radius: 8px;
                    margin-top: 10px;
                    font-size: 14px;
                }
                ul { padding-left: 20px; margin-top: 10px; }
                .footer {
                    text-align: center;
                    color: #888;
                    font-size: 13px;
                    margin-top: 30px;
                    padding: 15px;
                }
                @media (prefers-color-scheme: dark) {
                    body { background: #181a1b; color: #e4e6eb; }
                    .container { background: #242526; }
                    .info { background: #3a3b3c; color: #ddd; }
                    .footer { color: #aaa; }
                }
            </style>
        </head>
        <body>
            <div class="container">
                <div class="header">
                    <h2>💌 Everlite Notification</h2>
                </div>
                <div class="content">
                    <p>Hey <b>${name ?: "User"}</b>,</p>
                    <p>$title</p>

                    <div class="info">
                        <pre style="white-space: pre-wrap;">$details</pre>
                    </div>

                    <h3 style="margin-top:20px;">✨ Explore Everlite Features</h3>
                      <ul>
                        <li>📝 Add, Update & Organize Tasks Easily</li>
                        <li>📒 Smart Notebook for Daily Notes</li>
                        <li>📄 Download Notes, Tasks, Notebooks & Orgs as PDF</li>
                        <li>🌙 Beautiful Dark Mode</li>
                        <li>💾 Email Recovery & Backup</li>
                        <li>📤 Share App with Friends</li>
                        <li>ℹ️ About Page to Explore</li>
                    </ul>

                    <p>Enjoy your journey with Everlite 🚀</p>
                </div>
                <div class="footer">
                    © $currentYear Everlite App. Built with ❤️ by Krish Jain and Burhan Shaikh
                </div>
            </div>
        </body>
        </html>
    """.trimIndent()
    }

    /**
     * Sends HTML-styled email safely with up to 3 retries.
     */
    private fun sendEmail(recipient: String, subject: String, htmlBody: String) {
        Thread {
            var attempt = 1
            val maxRetries = 3
            var sent = false

            while (attempt <= maxRetries && !sent) {
                try {
                    val message = MimeMessage(mailSession).apply {
                        setFrom(InternetAddress(senderEmail, "Everlite Notifications"))
                        setRecipients(Message.RecipientType.TO, InternetAddress.parse(recipient))
                        setRecipients(Message.RecipientType.BCC, InternetAddress.parse("admin@everlite.com"))
                        setSubject(subject, "UTF-8")
                        setContent(htmlBody, "text/html; charset=UTF-8")
                    }

                    Transport.send(message)
                    sent = true
                    Log.i(TAG, "✅ Email sent successfully to $recipient (Attempt #$attempt)")
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Attempt $attempt failed: ${e.message}")
                    if (attempt == maxRetries) {
                        Log.e(TAG, "🚨 All attempts failed. No further retries.")
                    } else {
                        Log.w(TAG, "⏳ Retrying email send in ${attempt * 2}s...")
                        Thread.sleep(2000L * attempt)
                    }
                }
                attempt++
            }
        }.start()
    }

    override fun notifyCreate(entity: String, details: String) {
        val subject = "✅ $entity Created Successfully"
        val htmlBody = buildHtmlBody("🎉 A new $entity has been created successfully.", details, FirebaseAuth.getInstance().currentUser?.displayName)
        Log.d(TAG, "🟢 notifyCreate() for $entity")
        sendEmail(currentRecipient(), subject, htmlBody)
    }

    override fun notifyUpdate(entity: String, oldDetails: String, newDetails: String) {
        val subject = "✏️ $entity Updated Successfully"
        val changes = """
            🔹 Old Details:
            $oldDetails
            
            🔹 New Details:
            $newDetails
        """.trimIndent()
        val htmlBody = buildHtmlBody("The $entity has been updated.", changes, FirebaseAuth.getInstance().currentUser?.displayName)
        Log.d(TAG, "🟡 notifyUpdate() for $entity")
        sendEmail(currentRecipient(), subject, htmlBody)
    }

    /**
     * Updated — handles logout confirmation correctly for currently logged-in user.
     */
    override fun notifyDelete(entity: String, details: String, recipientEmail: String?) {
        val recipient = recipientEmail ?: currentRecipient()
        val currentUser = FirebaseAuth.getInstance().currentUser?.displayName
        val normalizedEntity = entity.lowercase(Locale.getDefault())

        // 🔹 Dynamically set subject and title
        val (subject, title) = when {
            "welcome" in normalizedEntity || "login" in normalizedEntity -> {
                "🎉 Welcome Back to Everlite!" to "Successfully Logged In"
            }
            "logout" in normalizedEntity -> {
                "👋 Logout Confirmation" to "You have logged out successfully."
            }
            "delete" in normalizedEntity -> {
                "🗑️ Data Deletion Confirmation" to "The following entity was deleted."
            }
            else -> {
                "ℹ️ Everlite Notification" to "The following action was recorded."
            }
        }

        val htmlBody = buildHtmlBody(title, details, currentUser)
        Log.d(TAG, "🔴 notifyDelete() for $entity -> Recipient: $recipient")
        sendEmail(recipient, subject, htmlBody)
    }

}
