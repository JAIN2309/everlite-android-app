# Firebase Authentication Setup Guide

## Issues Fixed
✅ Added Email/Password authentication (Sign In & Sign Up)
✅ Fixed Google Sign-In configuration
✅ Updated UI with email/password input fields
✅ Added proper validation and error handling

## Required Firebase Console Configuration

### Step 1: Enable Authentication Methods

1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Select your project: **everlite-4fab5**
3. Navigate to **Authentication** → **Sign-in method**

#### Enable Email/Password Authentication
1. Click on **Email/Password** provider
2. Enable the first toggle (Email/Password)
3. Click **Save**

#### Enable Google Sign-In
1. Click on **Google** provider
2. Enable the toggle
3. Enter your **Project support email**
4. Click **Save**

### Step 2: Get OAuth 2.0 Client ID

After enabling Google Sign-In, you need to configure the OAuth client:

1. Go to **Project Settings** (gear icon) → **General**
2. Scroll down to **Your apps** section
3. Find your Android app (com.example.everlite)
4. Under **SDK setup and configuration**, you'll see the Web client ID
5. Copy this Web Client ID (format: `XXXXXXX-XXXXXXXXXXXXXXXX.apps.googleusercontent.com`)

### Step 3: Update google-services.json

1. In Firebase Console, go to **Project Settings** → **General**
2. Scroll down to **Your apps**
3. Click on your Android app
4. Click **Download google-services.json**
5. Replace the file at: `app/google-services.json`

The new file should contain an `oauth_client` array like this:
```json
"oauth_client": [
  {
    "client_id": "YOUR_CLIENT_ID.apps.googleusercontent.com",
    "client_type": 3
  }
]
```

### Step 4: Update strings.xml (IMPORTANT)

Open `app/src/main/res/values/strings.xml` and update line 147:

**Current (placeholder):**
```xml
<string name="default_web_client_id">529320092545-YOUR_WEB_CLIENT_ID.apps.googleusercontent.com</string>
```

**Replace with your actual Web Client ID from Step 2:**
```xml
<string name="default_web_client_id">529320092545-abc123xyz456.apps.googleusercontent.com</string>
```

### Step 5: Configure SHA-1 Certificate (For Google Sign-In)

Google Sign-In requires your app's SHA-1 certificate fingerprint:

#### Get SHA-1 Fingerprint

**For Debug Build:**
```bash
cd android
./gradlew signingReport
```
Or on Windows:
```powershell
cd android
.\gradlew signingReport
```

Look for the SHA-1 under `Variant: debug` → `Config: debug`

**Alternative method (using keytool):**
```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
```

#### Add SHA-1 to Firebase

1. Go to Firebase Console → **Project Settings** → **General**
2. Scroll to **Your apps** → Select your Android app
3. Click **Add fingerprint**
4. Paste your SHA-1 certificate
5. Click **Save**

### Step 6: Sync and Build

1. Open your project in Android Studio
2. Click **File** → **Sync Project with Gradle Files**
3. Clean and rebuild:
   ```bash
   ./gradlew clean
   ./gradlew build
   ```

## Testing Authentication

### Test Email/Password Authentication
1. Launch the app
2. Click **Sign Up** tab
3. Enter email and password
4. Click **Sign Up** button
5. After successful signup, you'll be redirected to MainActivity

### Test Google Sign-In
1. Launch the app
2. Click **Sign in with Google** button
3. Select your Google account
4. Grant permissions
5. You'll be redirected to MainActivity

## Troubleshooting

### Google Sign-In Fails with "Developer Error" or "Sign-in failed"

**Causes:**
- Missing or incorrect Web Client ID in `strings.xml`
- SHA-1 certificate not added to Firebase
- `google-services.json` doesn't have OAuth client configuration

**Solutions:**
1. Verify Web Client ID in `strings.xml` matches Firebase Console
2. Add SHA-1 fingerprint to Firebase (see Step 5)
3. Download fresh `google-services.json` from Firebase Console
4. Clean and rebuild project

### Email/Password Sign-In Fails

**Common Issues:**
- Email/Password authentication not enabled in Firebase Console
- Invalid email format
- Password less than 6 characters
- Network connectivity issues

**Solutions:**
1. Verify Email/Password is enabled in Firebase Console
2. Check email format is valid
3. Ensure password is at least 6 characters
4. Check internet connection

### "API key not valid" Error

**Solution:**
1. Download fresh `google-services.json` from Firebase Console
2. Replace the old file
3. Sync project with Gradle files
4. Clean and rebuild

## Features Implemented

### Email/Password Authentication
- ✅ Sign Up with email validation
- ✅ Password strength validation (minimum 6 characters)
- ✅ Confirm password matching
- ✅ Sign In with email/password
- ✅ Proper error messages
- ✅ Loading states

### Google Sign-In
- ✅ One-tap Google Sign-In
- ✅ Works for both Sign In and Sign Up
- ✅ Automatic account creation
- ✅ Error handling

### UI/UX
- ✅ Material Design 3 components
- ✅ Password visibility toggle
- ✅ Input validation with error messages
- ✅ Loading indicators
- ✅ Smooth transitions between Sign In/Sign Up

## Security Notes

1. **Never commit** your `google-services.json` to public repositories
2. Add to `.gitignore` if needed:
   ```
   google-services.json
   ```
3. Use Firebase App Check for production to prevent abuse
4. Enable email verification for production apps
5. Consider implementing password reset functionality

## Next Steps (Optional Enhancements)

1. **Email Verification**: Send verification email after signup
2. **Password Reset**: Add "Forgot Password" functionality
3. **Profile Management**: Allow users to update email/password
4. **Social Sign-In**: Add Facebook, Twitter, etc.
5. **Two-Factor Authentication**: Add extra security layer
6. **Remember Me**: Keep users signed in

## Support

If you encounter issues:
1. Check Firebase Console logs: **Authentication** → **Users** → **Errors**
2. Check Android Logcat for detailed error messages
3. Verify all steps in this guide are completed
4. Ensure you have latest Firebase SDK versions
