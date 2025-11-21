package com.example.everlite.di

import android.content.Context
import com.example.everlite.R
import com.example.everlite.data.firebase.FirebaseManager
import com.example.everlite.notify.EmailNotifier
import com.example.everlite.notify.IntentEmailNotifier
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.firebase.auth.FirebaseAuth
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Provides concrete Firebase & utility dependencies that don't need @Binds.
 * Keeps your repository module clean and abstract-only.
 */
@Module
@InstallIn(SingletonComponent::class)
object FirebaseProviderModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    @Singleton
    fun provideGoogleSignInClient(
        @ApplicationContext context: Context
    ): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    @Provides
    @Singleton
    fun provideFirebaseManager(): FirebaseManager = FirebaseManager()

    // ✅ Correct binding for your IntentEmailNotifier implementation
    @Provides
    @Singleton
    fun provideEmailNotifier(
        impl: IntentEmailNotifier
    ): EmailNotifier = impl
}
