package com.example.everlite

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import com.google.android.material.color.DynamicColors
import com.google.firebase.FirebaseApp

@HiltAndroidApp
class EverLiteApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        
        // Initialize Firebase
        FirebaseApp.initializeApp(this)
        
        // Apply Material You dynamic color on supported devices (Android 12+)
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
