package com.example.everlite.utils

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate // This is the class that *actually* changes the app's theme
import androidx.datastore.preferences.core.booleanPreferencesKey // A key for a Boolean value
import androidx.datastore.preferences.core.edit // The 'suspend' function to save data
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore // The builder for creating the DataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// --- DataStore Creation ---
// This is the core of Jetpack DataStore.
// It's a Kotlin "extension property" on 'Context'.
// 'preferencesDataStore("settings")' creates a *singleton* instance
// of a DataStore file named "settings.preferences_pb".
// Any call to 'context.dataStore' *anywhere in the app* will
// get this *exact same* instance.
private val Context.dataStore by preferencesDataStore("settings")

/**
 * [AppPreferencesController]
 *
 * This is a "Manager" or "Wrapper" class. Its job is to make the
 * DataStore easy to use for the rest of the app (like 'SettingsFragment').
 *
 * It's responsible for:
 * 1. Exposing 'Flows' of data *out* of DataStore (e.g., 'isDarkMode').
 * 2. Providing simple functions to save data *into* DataStore (e.g., 'setDarkMode').
 */
class AppPreferencesController(
    private val context: Context,
    // A CoroutineScope is needed to launch 'save' operations.
    // We default to 'Dispatchers.Main' because 'setDarkMode' *must*
    // call 'AppCompatDelegate' on the Main thread.
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main)
) {

    /**
     * A 'companion object' holds "static" properties for the class.
     * These 'booleanPreferencesKey' objects are the *keys* we use
     * to find and save data in the DataStore file.
     */
    companion object {
        // The key for our "Dark Mode" boolean setting
        private val DARK_MODE_KEY = booleanPreferencesKey("dark_mode")
        // The key for our "Offline Mode" boolean setting
        private val OFFLINE_MODE_KEY = booleanPreferencesKey("offline_mode")
        // ✅ Add this key
        private val BIOMETRIC_ENABLED_KEY = booleanPreferencesKey("biometric_enabled")
        // ✅ New Key for Last Login
        private val LAST_LOGIN_KEY = longPreferencesKey("last_login_timestamp")
    }

    /**
     * --- Read: Dark Mode Flow ---
     *
     * This is the "reactive" way to read data. This is *not* a
     * simple 'Boolean'. It's a 'Flow<Boolean>'.
     *
     * A 'Flow' is an *asynchronous stream* of data. The 'SettingsFragment'
     * can "collect" this Flow, and this block of code will automatically
     * re-run and "emit" a new boolean value *every time* the
     * 'DARK_MODE_KEY' changes in the DataStore.
     */
    val isDarkMode: Flow<Boolean> = context.dataStore.data
        // '.data' gives us a 'Flow<Preferences>' (the raw settings object).
        // We use the '.map' operator to *transform* that Flow.
        .map { prefs ->
            // 1. Get the value for our 'DARK_MODE_KEY'.
            // 2. '?: false' is the "elvis operator". It provides 'false'
            //    as the default value if the key doesn't exist yet (e.g., first app run).
            prefs[DARK_MODE_KEY] ?: false
        } // The result is a clean 'Flow<Boolean>'

    /**
     * --- Read: Offline Mode Flow ---
     * This is the exact same pattern as 'isDarkMode', but for our
     * "Offline Mode" setting.
     */
    val isOfflineMode: Flow<Boolean> = context.dataStore.data
        .map { prefs -> prefs[OFFLINE_MODE_KEY] ?: false }
    /** ✅ Biometric Enabled Flow */
    val isBiometricEnabled: Flow<Boolean> = context.dataStore.data
        .map { prefs -> prefs[BIOMETRIC_ENABLED_KEY] ?: false }
    /**
     * --- Write: Set Dark Mode ---
     *
     * This function performs two actions:
     * 1. **Immediately** changes the app's current theme (for this session).
     * 2. **Asynchronously** saves the user's choice for all future app launches.
     *
     * @param enabled The new value from the 'Switch' (true/false).
     */
    /** ✅ Last Login Flow (Returns 0 if never logged in) */
    val lastLoginTime: Flow<Long> = context.dataStore.data
        .map { prefs -> prefs[LAST_LOGIN_KEY] ?: 0L }
    fun setDarkMode(enabled: Boolean) {
        // We 'launch' a coroutine on the 'scope' (which is 'Dispatchers.Main').
        scope.launch {
            // 1. --- Save the Preference (Asynchronously) ---
            // 'context.dataStore.edit' is a 'suspend' function.
            // The coroutine will "pause" here, and the 'edit' block
            // will run safely on a background thread (Dispatchers.IO).
            context.dataStore.edit { prefs ->
                // This is the save operation.
                prefs[DARK_MODE_KEY] = enabled
            }
            // After 'edit' is done, the coroutine resumes on the 'Main' thread.

            // 2. --- Apply the Theme (Immediately) ---
            // This 'AppCompatDelegate' call *must* be done on the Main thread,
            // which is why we launched on 'Dispatchers.Main'.
            // This changes the theme for the *currently running* app.
            AppCompatDelegate.setDefaultNightMode(
                if (enabled) AppCompatDelegate.MODE_NIGHT_YES
                else AppCompatDelegate.MODE_NIGHT_NO
            )
        }
    }

    /**
     * --- Write: Set Offline Mode ---
     *
     * This function just saves the preference. It doesn't have an
     * immediate UI effect like 'setDarkMode'.
     *
     * @param enabled The new value from the 'Switch' (true/false).
     */
    fun setOfflineMode(enabled: Boolean) {
        scope.launch {
            // This 'suspend' 'edit' call runs in the background.
            context.dataStore.edit { prefs ->
                prefs[OFFLINE_MODE_KEY] = enabled
            }
        }
    }
    /** ✅ Save Biometric Setting */
    fun setBiometricEnabled(enabled: Boolean) {
        scope.launch {
            context.dataStore.edit { prefs ->
                prefs[BIOMETRIC_ENABLED_KEY] = enabled
            }
        }
    }
    /** ✅ Save Current Timestamp */
    fun setLastLoginTime(timestamp: Long) {
        scope.launch {
            context.dataStore.edit { prefs -> prefs[LAST_LOGIN_KEY] = timestamp }
        }
    }
}