package com.example.everlite

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
// This is the *key* import for the modern Android 12+ Splash Screen API.
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

/**
 * [SplashActivity]
 *
 * This is the "Entry Point" of the application (as defined in 'AndroidManifest.xml').
 *
 * Its *only* job is to display the app's brand/logo (using a special theme)
 * and then immediately decide which "real" screen to navigate to.
 *
 * This class uses the modern 'androidx.core.splashscreen' API, which
 * replaces the old "Timer" or "Handler" based splash screens.
 */
class SplashActivity : AppCompatActivity() {

    /**
     * The entry point for the Activity.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        // --- 1. Install the Splash Screen ---
        // This is the *most critical* call.
        // It *must* be called *before* 'super.onCreate()' and *before*
        // 'setContentView()'.
        //
        // 'installSplashScreen()' "hijacks" the app's launch and
        // keeps the system-provided splash screen (defined in your
        // 'themes.xml' with 'Theme.App.Starting') visible
        // until your app is ready (i.e., until this 'onCreate' method finishes).
        installSplashScreen()

        // This is the normal Activity creation call.
        super.onCreate(savedInstanceState)

        // --- 2. (Optional) Don't Call setContentView() ---
        // As your original comment noted:
        // No 'setContentView(R.layout.activity_splash)' is needed.
        // The UI for the splash screen is defined *entirely* by the
        // 'windowSplashScreenBackground' and 'windowSplashScreenAnimatedIcon'
        // attributes in your 'themes.xml'. This makes the launch much faster.

        // --- 3. Navigate to the Main App ---
        // Once the splash screen is done, we immediately
        // create an 'Intent' to open our 'MainActivity'.
        //
        // 'MainActivity' itself has an "Auth Guard" (a check in its
        // 'onCreate') that will redirect to 'AuthActivity' if the
        // user isn't logged in. This is a clean "hand-off".
        startActivity(Intent(this, MainActivity::class.java))

        // --- 4. Finish this Activity ---
        // This is *critically* important. We call 'finish()' to
        // *remove* the 'SplashActivity' from the navigation back stack.
        //
        // If we don't do this, when the user presses the "Back" button
        // from 'MainActivity', they would see the splash screen again,
        // which is a bad user experience.
        finish()
    }
}