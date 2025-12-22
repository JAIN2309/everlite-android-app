package com.example.everlite

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.everlite.databinding.ActivityMainBinding
import com.example.everlite.utils.AppPreferencesController
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var themeController: AppPreferencesController
    private lateinit var navController: NavHostFragment
    private lateinit var auth: FirebaseAuth

    // Biometric Variables
    private lateinit var executor: Executor
    private lateinit var biometricPrompt: BiometricPrompt
    private lateinit var promptInfo: BiometricPrompt.PromptInfo
    private var isBiometricEnabled = false
    private var isAuthenticated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 1. Initialize Auth
        auth = FirebaseAuth.getInstance()
        if (auth.currentUser == null) {
            startActivity(Intent(this, AuthActivity::class.java))
            finish()
            return
        }

        // 2. Setup UI Components
        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)
        setupNavigation()
        setupFabClickListener()

        // 3. Setup Biometrics (Prepare the prompt)
        setupBiometricPrompt()
        binding.btnUnlock.setOnClickListener { checkBiometricSecurity() }

        // 4. Start Observing Settings
        themeController = AppPreferencesController(this)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.CREATED) {
                // Theme
                launch {
                    themeController.isDarkMode.collect { isDark -> themeController.setDarkMode(isDark) }
                }

                // ✅ SECURITY CHECK (This logic is now safer)
                launch {
                    themeController.isBiometricEnabled.collect { enabled ->
                        isBiometricEnabled = enabled

                        if (enabled) {
                            // Security IS enabled.
                            // If we aren't authenticated yet, the curtain is ALREADY visible (from XML).
                            // We just need to trigger the prompt.
                            if (!isAuthenticated) {
                                lockApp() // Ensure UI is hidden behind curtain
                                checkBiometricSecurity()
                            }
                        } else {
                            // Security is DISABLED.
                            // Remove the curtain immediately.
                            unlockApp()
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Handle app resuming from background
        if (auth.currentUser != null && isBiometricEnabled && !isAuthenticated) {
            lockApp()
            checkBiometricSecurity()
        }
    }

    override fun onStop() {
        super.onStop()
        // Immediately lock when app goes to background
        if (isBiometricEnabled) {
            isAuthenticated = false
            lockApp()
        }
    }

    private fun setupBiometricPrompt() {
        executor = ContextCompat.getMainExecutor(this)
        biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val authType = getAuthMethodName(result)
                    logUnlockEvent(authType)
                    unlockApp() // ✅ User verified
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    // If error (like cancel), curtain stays UP.
                }
            })

        promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Everlite")
            .setSubtitle("Use Face, Fingerprint, or PIN")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
    }

    private fun checkBiometricSecurity() {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS) {
            biometricPrompt.authenticate(promptInfo)
        } else {
            // Fallback: If device has NO security set up, we must unlock.
            unlockApp()
        }
    }

    private fun lockApp() {
        // Show Curtain
        binding.layoutPrivacyCurtain.visibility = View.VISIBLE
        // Hide Content
        binding.navHostFragment.visibility = View.INVISIBLE
        binding.bottomNav.visibility = View.INVISIBLE
        binding.fabAdd.hide()
        binding.toolbar.visibility = View.INVISIBLE
    }

    private fun unlockApp() {
        isAuthenticated = true
        // Hide Curtain
        binding.layoutPrivacyCurtain.visibility = View.GONE
        // Show Content
        binding.navHostFragment.visibility = View.VISIBLE

        // Restore UI state based on current screen
        val destId = navController.navController.currentDestination?.id
        if (destId != R.id.noteEditorFragment && destId != R.id.taskEditorFragment &&
            destId != R.id.notebookEditorFragment && destId != R.id.organizationEditorFragment) {

            binding.toolbar.visibility = View.VISIBLE
            binding.bottomNav.visibility = View.VISIBLE

            if (destId != R.id.settingsFragment) {
                binding.fabAdd.show()
            }
        }
    }

    private fun setupNavigation() {
        val navHostFragment = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        navController = navHostFragment
        binding.bottomNav.setupWithNavController(navController.navController)

        navController.navController.addOnDestinationChangedListener { _, destination, _ ->
            // 🔒 Security Check: If locked, don't update UI visibility yet
            if (!isAuthenticated && isBiometricEnabled) return@addOnDestinationChangedListener

            when (destination.id) {
                R.id.notesFragment, R.id.tasksFragment, R.id.notebooksFragment, R.id.organizationsFragment -> {
                    binding.toolbar.visibility = View.VISIBLE
                    binding.bottomNav.visibility = View.VISIBLE
                    binding.fabAdd.show()
                    when(destination.id) {
                        R.id.notesFragment -> binding.fabAdd.setImageResource(R.drawable.ic_note)
                        R.id.tasksFragment -> binding.fabAdd.setImageResource(R.drawable.ic_tasks)
                        R.id.notebooksFragment -> binding.fabAdd.setImageResource(R.drawable.ic_notebooks)
                        R.id.organizationsFragment -> binding.fabAdd.setImageResource(R.drawable.ic_organizations)
                    }
                }
                R.id.settingsFragment -> {
                    binding.toolbar.visibility = View.VISIBLE
                    binding.bottomNav.visibility = View.VISIBLE
                    binding.fabAdd.hide()
                }
                else -> {
                    binding.toolbar.visibility = View.GONE
                    binding.bottomNav.visibility = View.GONE
                    binding.fabAdd.hide()
                }
            }
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, insets ->
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            val bottomInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()).bottom
            val destId = navController.navController.currentDestination?.id
            val isMainScreen = destId == R.id.notesFragment || destId == R.id.tasksFragment ||
                    destId == R.id.notebooksFragment || destId == R.id.organizationsFragment ||
                    destId == R.id.settingsFragment

            if (isAuthenticated || !isBiometricEnabled) {
                binding.bottomNav.visibility = if (!imeVisible && isMainScreen) View.VISIBLE else View.GONE
                binding.navHostFragment.setPadding(0, 0, 0, if (imeVisible) bottomInsets else 0)
            }
            insets
        }
    }

    private fun setupFabClickListener() {
        binding.fabAdd.setOnClickListener {
            when (navController.navController.currentDestination?.id) {
                R.id.notesFragment -> navController.navController.navigate(R.id.action_notes_to_noteEditor, bundleOf("noteId" to 0L))
                R.id.tasksFragment -> navController.navController.navigate(R.id.taskEditorFragment)
                R.id.notebooksFragment -> navController.navController.navigate(R.id.notebookEditorFragment)
                R.id.organizationsFragment -> navController.navController.navigate(R.id.action_organizations_to_organizationEditor)
            }
        }
    }
    private fun getAuthMethodName(result: BiometricPrompt.AuthenticationResult): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return when (result.authenticationType) {
                BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC -> "Biometric (Face/Fingerprint)"
                BiometricPrompt.AUTHENTICATION_RESULT_TYPE_DEVICE_CREDENTIAL -> "Device Credential (PIN/Pattern)"
                else -> "Unknown Method"
            }
        }
        return "Biometric/PIN (Legacy Device)"
    }

    private fun logUnlockEvent(method: String) {
        val uid = auth.currentUser?.uid ?: return
        val dbRef = FirebaseDatabase.getInstance()
            .getReference("users")
            .child(uid)
            .child("security_logs")

        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        val logEntry = mapOf(
            "event" to "App Unlock",
            "auth_method" to method,
            "timestamp" to timestamp,
            "device_model" to Build.MODEL,
            "device_manufacturer" to Build.MANUFACTURER,
            "android_version" to Build.VERSION.SDK_INT
        )
        dbRef.push().setValue(logEntry)
    }

}