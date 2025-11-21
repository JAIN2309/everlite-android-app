# Quick Setup - Fix Google Sign-In & Add Email/Password Auth

## ⚡ Quick Steps (5 minutes)

### 1. Enable Authentication in Firebase Console
- Go to https://console.firebase.google.com/
- Select project: **everlite-4fab5**
- Go to **Authentication** → **Sign-in method**
- Enable **Email/Password** ✅
- Enable **Google** ✅

### 2. Get Your Web Client ID
- In Firebase Console → **Project Settings** → **General**
- Find your Android app section
- Copy the **Web client ID** (looks like: `529320092545-xxxxx.apps.googleusercontent.com`)

### 3. Update strings.xml
Open: `app/src/main/res/values/strings.xml`

Find line 147 and replace with your Web Client ID:
```xml
<string name="default_web_client_id">YOUR_ACTUAL_WEB_CLIENT_ID_HERE</string>
```

### 4. Add SHA-1 Certificate to Firebase

**Get SHA-1:**
```bash
cd d:\everlite_project
.\gradlew signingReport
```

**Add to Firebase:**
- Firebase Console → **Project Settings** → **Your apps**
- Click **Add fingerprint**
- Paste SHA-1
- Click **Save**

### 5. Download Fresh google-services.json
- Firebase Console → **Project Settings** → **Your apps**
- Click **Download google-services.json**
- Replace: `app/google-services.json`

### 6. Build & Run
```bash
.\gradlew clean
.\gradlew build
```

## ✅ What's Been Fixed

### Code Changes Made:
1. ✅ Added Email/Password input fields to Sign In screen
2. ✅ Added Email/Password input fields to Sign Up screen
3. ✅ Implemented `signInWithEmail()` function
4. ✅ Implemented `signUpWithEmail()` function
5. ✅ Added input validation (email format, password length, matching passwords)
6. ✅ Updated loading states for all buttons
7. ✅ Updated Play Services Auth to v21.2.0

### New Features:
- **Email/Password Sign In** with validation
- **Email/Password Sign Up** with confirm password
- **Google Sign-In** (fixed configuration)
- Password visibility toggle
- Proper error messages
- Loading indicators

## 🔧 What You Need to Do:

### Required (Must Do):
1. ✅ Enable Email/Password in Firebase Console
2. ✅ Enable Google Sign-In in Firebase Console
3. ✅ Update Web Client ID in `strings.xml` (line 147)
4. ✅ Add SHA-1 certificate to Firebase
5. ✅ Download and replace `google-services.json`

### Optional (Recommended):
- Add SHA-256 certificate for release builds
- Enable email verification
- Add password reset functionality

## 🐛 Common Issues

### Google Sign-In shows "Developer Error"
**Fix:** Update Web Client ID in `strings.xml` and add SHA-1 to Firebase

### "API key not valid"
**Fix:** Download fresh `google-services.json` from Firebase Console

### Email Sign-In not working
**Fix:** Enable Email/Password authentication in Firebase Console

## 📱 Test Your App

1. **Test Email Sign-Up:**
   - Open app → Click "Sign Up"
   - Enter email and password (min 6 chars)
   - Click "Sign Up"

2. **Test Email Sign-In:**
   - Open app → Enter credentials
   - Click "Sign In"

3. **Test Google Sign-In:**
   - Click "Sign in with Google"
   - Select Google account
   - Grant permissions

## 📚 Full Documentation
See `FIREBASE_SETUP_GUIDE.md` for detailed instructions and troubleshooting.
