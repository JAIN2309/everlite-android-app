package com.example.everlite.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.biometric.BiometricManager // ✅ Crucial Import
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.everlite.AboutActivity
import com.example.everlite.AuthActivity
import com.example.everlite.BuildConfig
import com.example.everlite.R
import com.example.everlite.data.firebase.FirebaseLogoutManager
import com.example.everlite.databinding.FragmentSettingsBinding
import com.example.everlite.utils.AppPreferencesController
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@AndroidEntryPoint
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var preferencesController: AppPreferencesController

    @Inject
    lateinit var logoutManager: FirebaseLogoutManager

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        preferencesController = AppPreferencesController(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupObservers()
        setupClickListeners()

        // Set Version
        binding.tvVersion.text = "Version ${BuildConfig.VERSION_NAME}"
    }

    private fun setupObservers() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                // 1. Observe Dark Mode
                launch {
                    preferencesController.isDarkMode.collect { isDark ->
                        // Temporarily remove listener to prevent loops
                        binding.switchDarkMode.setOnCheckedChangeListener(null)
                        binding.switchDarkMode.isChecked = isDark
                        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
                            preferencesController.setDarkMode(isChecked)
                        }
                    }
                }

                // 2. Observe Biometric Lock
                launch {
                    preferencesController.isBiometricEnabled.collect { isEnabled ->
                        // Temporarily remove listener to prevent loops
                        binding.switchBiometric.setOnCheckedChangeListener(null)
                        binding.switchBiometric.isChecked = isEnabled
                        // Re-attach the custom listener logic
                        binding.switchBiometric.setOnCheckedChangeListener(biometricSwitchListener)
                    }
                }
            }
        }
    }

    /**
     * ✅ Custom Listener for Biometric Switch
     * Handles the "Are you sure?" dialog logic.
     */
    private val biometricSwitchListener = { _: View, isChecked: Boolean ->
        if (isChecked) {
            // User trying to ENABLE lock
            if (canUseBiometrics()) {
                showEnableBiometricDialog()
            } else {
                // Hardware not supported
                binding.switchBiometric.isChecked = false
                Snackbar.make(binding.root, "Fingerprint/Face ID not set up on this device.", Snackbar.LENGTH_LONG).show()
            }
        } else {
            // User trying to DISABLE lock - Allow immediately
            //preferencesController.setBiometricEnabled(false)
            showDisableBiometricDialog()
        }
    }

    private fun canUseBiometrics(): Boolean {
        val biometricManager = BiometricManager.from(requireContext())
        // ✅ ADDED: BIOMETRIC_WEAK (Required for Face Unlock)
        val result = biometricManager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        return result == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun showEnableBiometricDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Enable App Lock?")
            // ✅ Updated Message
            .setMessage("Secure your app using your Face, Fingerprint, or Screen Lock PIN.")
            .setIcon(R.drawable.ic_fingerprint)
            .setPositiveButton("Yes, Enable") { _, _ ->
                preferencesController.setBiometricEnabled(true)

                // ✅ STYLED SNACKBAR (Matching your Note Editor style)
                val snackbar = Snackbar.make(
                    binding.root,
                    getString(R.string.app_lock_enabled), // Uses the new string
                    Snackbar.LENGTH_SHORT
                )
                // Set Green Background
                snackbar.setBackgroundTint(ContextCompat.getColor(requireContext(), R.color.success))
                // Set White Text
                snackbar.setTextColor(ContextCompat.getColor(requireContext(), android.R.color.white))
                snackbar.show()
            }
            .setNegativeButton("Cancel") { _, _ ->
                binding.switchBiometric.isChecked = false
            }
            .setOnCancelListener {
                binding.switchBiometric.isChecked = false
            }
            .show()
    }

    // ✅ NEW: Confirmation Dialog for Disabling
    private fun showDisableBiometricDialog() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Disable App Lock?")
            .setMessage("Are you sure you want to remove the security lock? Anyone with access to your phone will be able to open Everlite.")
            .setIcon(R.drawable.ic_fingerprint) // Reusing the icon for context
            .setPositiveButton("Yes, Disable") { _, _ ->
                preferencesController.setBiometricEnabled(false)

                // Optional: Show a neutral snackbar to confirm
                Snackbar.make(binding.root, "App Lock Disabled 🔓", Snackbar.LENGTH_SHORT).show()
            }
            .setNegativeButton("Cancel") { _, _ ->
                // User cancelled, flip switch back to ON (Enabled)
                binding.switchBiometric.isChecked = true
            }
            .setOnCancelListener {
                // Dialog dismissed, flip switch back to ON (Enabled)
                binding.switchBiometric.isChecked = true
            }
            .show()
    }

    private fun setupClickListeners() {
        binding.layoutProfileEntry.setOnClickListener {
            startActivity(Intent(requireContext(), ProfileActivity::class.java))
        }

        binding.layoutAbout.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }

        binding.layoutShareApp.setOnClickListener {
            val appPackage = requireContext().packageName
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Check out Everlite")
                putExtra(Intent.EXTRA_TEXT, "https://play.google.com/store/apps/details?id=$appPackage")
            }
            startActivity(Intent.createChooser(shareIntent, "Share App"))
        }

        binding.layoutLogout.setOnClickListener {
            showLogoutDialog()
        }
    }

    private fun showLogoutDialog() {
        val user = FirebaseAuth.getInstance().currentUser
        val who = user?.displayName ?: user?.email ?: getString(R.string.app_name)
        MaterialAlertDialogBuilder(requireContext())
            .setIcon(R.drawable.ic_logout)
            .setTitle("Log out")
            .setMessage("Are you sure you want to log out as $who?")
            .setPositiveButton("Log out") { d, _ ->
                d.dismiss()
                performSignOut()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun performSignOut() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            try {
                logoutManager.logoutUser()
                withContext(Dispatchers.Main) {
                    val intent = Intent(requireContext(), AuthActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                    requireActivity().finish()
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Snackbar.make(binding.root, "Logout error: ${e.message}", Snackbar.LENGTH_SHORT).show()
                }
            }
        }

        // Google Sign Out
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        GoogleSignIn.getClient(requireContext(), gso).signOut()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}