package com.example.everlite.ui.settings

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import coil.load
import coil.transform.CircleCropTransformation
import com.example.everlite.MainActivity
import com.example.everlite.R
import com.example.everlite.databinding.ActivityProfileBinding
import com.example.everlite.notify.IntentEmailNotifier
import com.example.everlite.utils.AppPreferencesController // ✅ Import
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first // ✅ Import for reading DataStore once
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat // ✅ Import
import java.util.* // ✅ Import

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseDatabase.getInstance(
        "https://everlite-4fab5-default-rtdb.asia-southeast1.firebasedatabase.app"
    )
    private val notifier by lazy { IntentEmailNotifier(applicationContext) }

    // ✅ Initialize Preferences Controller
    private val prefs by lazy { AppPreferencesController(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        loadUserData()

        binding.btnSave.setOnClickListener { saveProfileChanges() }
        binding.btnBack.setOnClickListener { finish() }
    }

    private fun setupUI() {
        window.statusBarColor = getColor(R.color.white)
        binding.progressBar.visibility = View.GONE
    }

    private fun loadUserData() {
        val user = auth.currentUser
        binding.ivProfile.load(user?.photoUrl) {
            crossfade(true)
            placeholder(R.drawable.ic_person)
            error(R.drawable.ic_person)
            transformations(CircleCropTransformation())
        }

        binding.etName.setText(user?.displayName ?: "")
        binding.tvEmail.text = user?.email ?: ""



        val uid = user?.uid ?: return
        db.getReference("users").child(uid).child("profile").get().addOnSuccessListener { snap ->
            val phone = snap.child("phone").getValue(String::class.java)
            binding.etPhone.setText(phone ?: "")
        }
    }

    private fun saveProfileChanges() {
        val user = auth.currentUser ?: return
        val newName = binding.etName.text?.toString()?.trim().orEmpty()
        val newPhone = binding.etPhone.text?.toString()?.trim().orEmpty()

        if (newName.isEmpty() && newPhone.isEmpty()) {
            Snackbar.make(binding.root, "Nothing to update", Snackbar.LENGTH_SHORT).show()
            return
        }

        binding.progressBar.visibility = View.VISIBLE

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                val profileUpdate = UserProfileChangeRequest.Builder()
                    .setDisplayName(newName.ifEmpty { user.displayName })
                    .build()
                user.updateProfile(profileUpdate).await()

                val data = hashMapOf<String, Any>(
                    "displayName" to newName,
                    "phone" to newPhone
                )
                db.getReference("users").child(user.uid).child("profile").updateChildren(data).await()

                notifier.notifyUpdate(
                    entity = "User Profile",
                    oldDetails = "Previous name: ${user.displayName}",
                    newDetails = "New name: $newName\nNew phone: $newPhone"
                )

                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    val snackbar = Snackbar.make(
                        binding.root,
                        "Profile updated successfully 🎉",
                        Snackbar.LENGTH_LONG
                    )
                    snackbar.setBackgroundTint(getColor(R.color.teal_600))
                    snackbar.setTextColor(getColor(R.color.white))
                    snackbar.show()

                    binding.root.postDelayed({
                        val intent = Intent(this@ProfileActivity, MainActivity::class.java)
                        intent.putExtra("navigate_to", "settings")
                        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(intent)
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
                        finish()
                    }, 1500)
                }

            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    binding.progressBar.visibility = View.GONE
                    Snackbar.make(binding.root, "Failed: ${e.message}", Snackbar.LENGTH_LONG).show()
                }
            }
        }
    }
}