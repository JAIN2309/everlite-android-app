# Gmail Authentication Setup Guide

This guide will help you set up Gmail authentication with Google Sign-In for the EverLite app.

## ✅ What's Been Implemented

All authentication code has been consolidated into a single file: **`AuthActivity.kt`**

### Features Implemented:
- ✅ Google Sign-In authentication
- ✅ Sign-Up functionality (via Google)
- ✅ Login functionality (via Google)
- ✅ Logout functionality
- ✅ Authentication state checking
- ✅ Beautiful authentication UI
- ✅ AuthActivity set as launcher activity

## 🔧 Setup Instructions

### Step 1: Get OAuth 2.0 Web Client ID from Firebase Console

1. Go to [Firebase Console](https://console.firebase.google.com/)
2. Select your project: **everlite-4fab5**
3. Click on **Project Settings** (gear icon)
4. Go to the **General** tab
5. Scroll down to **Your apps** section
6. Click on your Android app
7. Under **SDK setup and configuration**, you'll see the `google-services.json` file
8. Go to the **Authentication** section in the left sidebar
9. Click on **Sign-in method** tab
10. Enable **Google** as a sign-in provider
11. After enabling, you'll see the **Web SDK configuration**
12. Copy the **Web client ID** (it looks like: `529320092545-xxxxxxxxxx.apps.googleusercontent.com`)

### Step 2: Update the Web Client ID in Your App

Open the file: `app/src/main/res/values/strings.xml`

Find this line:
```xml
<string name="default_web_client_id">529320092545-YOUR_WEB_CLIENT_ID.apps.googleusercontent.com</string>
```

Replace `YOUR_WEB_CLIENT_ID` with the actual Web Client ID you copied from Firebase Console.

Example:
```xml
<string name="default_web_client_id">529320092545-abc123xyz456.apps.googleusercontent.com</string>
```

### Step 3: Add SHA-1 Fingerprint to Firebase (Important!)

For Google Sign-In to work, you need to add your app's SHA-1 fingerprint to Firebase:

#### Get SHA-1 Fingerprint:

**For Debug Build:**
```bash
cd android
./gradlew signingReport
```

Or using keytool:
```bash
keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android
```

**For Release Build:**
```bash
keytool -list -v -keystore your-release-key.keystore -alias your-key-alias
```

#### Add SHA-1 to Firebase:

1. Go to Firebase Console → Project Settings
2. Scroll down to **Your apps** section
3. Click on your Android app
4. Click **Add fingerprint**
5. Paste your SHA-1 fingerprint
6. Click **Save**
7. Download the updated `google-services.json` file
8. Replace the old `google-services.json` in `app/` directory

### Step 4: Sync and Build

1. Sync your Gradle files
2. Clean and rebuild the project:
   ```bash
   ./gradlew clean
   ./gradlew build
   ```

## 📱 How It Works

### App Flow:

1. **App Launch** → `AuthActivity` (Launcher Activity)
   - If user is already signed in → Navigate to `MainActivity`
   - If user is not signed in → Show Sign-In/Sign-Up screen

2. **Sign In/Sign Up**
   - User clicks "Sign in with Google" or "Sign up with Google"
   - Google Sign-In dialog appears
   - User selects their Google account
   - Firebase authenticates the user
   - User is redirected to `MainActivity`

3. **Logout**
   - User clicks the logout option in the toolbar menu
   - User is signed out from Firebase and Google
   - User is redirected back to `AuthActivity`

### Authentication Code Location:

**All authentication logic is in one file:**
- **File:** `app/src/main/java/com/example/everlite/AuthActivity.kt`
- **Contains:**
  - Google Sign-In configuration
  - Sign-In functionality
  - Sign-Up functionality (same as sign-in for Google)
  - Logout functionality
  - Authentication state checking
  - UI toggle between Sign-In and Sign-Up views

## 🎨 UI Features

- Clean and modern authentication screen
- Google Sign-In button with Google icon
- Toggle between Sign-In and Sign-Up views
- Loading indicator during authentication
- Error handling with Toast messages
- Welcome message on successful sign-in

## 🔒 Security Notes

- Firebase Authentication handles all security
- OAuth 2.0 tokens are managed by Google Sign-In SDK
- User credentials are never stored in the app
- Authentication state is managed by Firebase

## 🐛 Troubleshooting

### Issue: "Sign-In Failed" or "Authentication Failed"

**Solution:**
- Make sure you've added the correct SHA-1 fingerprint to Firebase
- Verify the Web Client ID in `strings.xml` is correct
- Check that Google Sign-In is enabled in Firebase Console
- Ensure you've downloaded the latest `google-services.json`

### Issue: "API not enabled" error

**Solution:**
- Go to Google Cloud Console
- Enable the **Google Sign-In API**
- Wait a few minutes for the API to be enabled

### Issue: App crashes on sign-in

**Solution:**
- Check Logcat for error messages
- Verify all dependencies are properly synced
- Make sure `google-services.json` is in the correct location (`app/` directory)

## 📝 Code Structure

```
app/
├── src/main/
│   ├── java/com/example/everlite/
│   │   ├── AuthActivity.kt          # All authentication logic
│   │   └── MainActivity.kt          # Main app with logout
│   ├── res/
│   │   ├── layout/
│   │   │   └── activity_auth.xml    # Authentication UI
│   │   ├── drawable/
│   │   │   ├── ic_google.xml        # Google icon
│   │   │   └── ic_logout.xml        # Logout icon
│   │   ├── menu/
│   │   │   └── main_menu.xml        # Toolbar menu with logout
│   │   └── values/
│   │       └── strings.xml          # Web Client ID
│   └── AndroidManifest.xml          # AuthActivity as launcher
└── build.gradle                      # Dependencies
```

## 🚀 Testing

1. Run the app
2. You should see the authentication screen first
3. Click "Sign in with Google"
4. Select your Google account
5. After successful authentication, you'll be redirected to the main app
6. To test logout, click the three dots menu in the toolbar and select "Logout"

## ✨ Next Steps

After setting up authentication, you can:
- Customize the authentication UI colors and styles
- Add more authentication providers (Facebook, Twitter, etc.)
- Implement user profile management
- Add email verification
- Implement password reset functionality

---

**Note:** Remember to replace the placeholder Web Client ID with your actual Web Client ID from Firebase Console!
