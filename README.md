<div align="center">

# EverLite

### A Modern Android Productivity App

*Manage your Tasks, Notes, Notebooks & Organizations — all in one place*

---

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-API%2024%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)](https://developer.android.com)
[![Firebase](https://img.shields.io/badge/Firebase-Realtime%20DB-FFCA28?style=for-the-badge&logo=firebase&logoColor=black)](https://firebase.google.com)
[![Hilt](https://img.shields.io/badge/Hilt-DI-2196F3?style=for-the-badge&logo=google&logoColor=white)](https://dagger.dev/hilt/)
[![Material3](https://img.shields.io/badge/Material-Design%203-757575?style=for-the-badge&logo=material-design&logoColor=white)](https://m3.material.io)
[![License](https://img.shields.io/badge/License-MIT-green?style=for-the-badge)](LICENSE)

</div>

---

## 📋 Overview

**EverLite** is a feature-rich Android productivity application that helps users manage their daily work through four core modules — **Tasks**, **Notes**, **Notebooks**, and **Organizations**. Built entirely in **Kotlin** with **MVVM architecture**, it offers seamless cloud sync via Firebase, offline access via Room, biometric security, dark mode, and PDF export — all wrapped in a clean **Material Design 3** interface.

> _"Your productivity companion — lite on resources, heavy on features."_

---

## ✨ Features

<details>
<summary><b>📝 Tasks</b></summary>

- Create, edit, and delete tasks with title, description, and deadline
- Three status levels — **Not Started**, **In Progress**, **Completed**
- Filter tasks by status
- Export any task as a **branded A4 PDF** saved to Downloads
- Real-time sync with Firebase Realtime Database

</details>

<details>
<summary><b>🗒️ Notes</b></summary>

- Rich note creation with title and content
- Associate notes with a **Notebook** for organized grouping
- Full CRUD with instant cloud sync
- Offline access via Room local database

</details>

<details>
<summary><b>📚 Notebooks</b></summary>

- Create notebooks to group related notes
- Manage collections with name and description
- Seamless navigation between notebook and its notes

</details>

<details>
<summary><b>🏢 Organizations</b></summary>

- Add and manage organizations with name, description, member count
- Toggle between **Public** and **Private** types
- Search and filter by name or type

</details>

<details>
<summary><b>🔐 Security</b></summary>

- **Biometric authentication** — fingerprint, face unlock, or device PIN via AndroidX Biometric
- **Privacy curtain** overlay shown when app moves to background
- Authentication state resets on `onStop()` — re-authenticate on every return
- Enable/disable biometric lock from Settings at any time

</details>

<details>
<summary><b>⚙️ Settings & Personalization</b></summary>

- **Dark mode** toggle — persisted via DataStore, applied instantly
- Biometric lock enable/disable with confirmation dialog
- App version display
- Share app with friends
- Profile screen
- Logout with confirmation

</details>

<details>
<summary><b>📄 PDF Export</b></summary>

- Generate branded **A4 PDF** from any task
- Uses native Android `PdfDocument` API — no third-party library
- Text wrapping via `StaticLayout`
- Saved to **Downloads** folder via MediaStore (Android 10+)
- Auto-opens in the device's PDF viewer after saving

</details>

<details>
<summary><b>📧 Email Notifications</b></summary>

- HTML-formatted confirmation emails on login, logout, and key CRUD operations
- Sent via **Gmail SMTP** using a build-time App Password
- Retry logic with **exponential backoff** (3 attempts)
- Branded Everlite HTML email template with dark mode CSS

</details>

---

## 🏗️ Architecture

EverLite follows **MVVM (Model-View-ViewModel)** with a clean separation of concerns across three layers:

```
┌─────────────────────────────────────────────────────┐
│                    UI Layer                         │
│         Fragments + Activities (ViewBinding)        │
├─────────────────────────────────────────────────────┤
│                 ViewModel Layer                     │
│    XxxViewModel — StateFlow<UiState> — Coroutines   │
├──────────────────────┬──────────────────────────────┤
│   Firebase Layer     │       Room Layer             │
│ FirebaseXxxRepository│  RoomXxxRepository           │
│  (default via Hilt)  │ (@RoomRepository qualifier)  │
├──────────────────────┼──────────────────────────────┤
│  Firebase Realtime   │     Room SQLite DB           │
│     Database         │    (everlite.db)             │
└──────────────────────┴──────────────────────────────┘
```

### Key Architecture Decisions

| Pattern | Where Used | Purpose |
|---|---|---|
| `StateFlow` + `UiState` | All ViewModels | Single-stream immutable UI state — no multiple LiveData |
| `callbackFlow` | Firebase Repositories | Converts Firebase listeners into Kotlin Flows |
| `@RoomRepository` qualifier | Hilt DI | Disambiguates two implementations of the same interface |
| `repeatOnLifecycle(STARTED)` | All Fragments | Lifecycle-safe Flow collection, stops when app backgrounds |
| `BaseSearchFragment` | `ui/base/` | Abstract class that injects a search bar without layout changes in subclasses |
| DataStore wrapper | `ThemeController` | Exposes dark mode, biometric, offline, lastLogin as reactive `Flow<>` |

---

## 🛠️ Tech Stack

| Category | Technology | Version |
|---|---|---|
| **Language** | Kotlin | 2.0.21 |
| **Min SDK** | Android API | 24 (Android 7.0) |
| **Target SDK** | Android API | 35 |
| **Architecture** | MVVM | — |
| **Dependency Injection** | Hilt | 2.48.1 |
| **Cloud Database** | Firebase Realtime Database | Latest |
| **Authentication** | Firebase Auth + Google Sign-In | Latest |
| **Local Database** | Room | Jetpack |
| **Preferences** | DataStore | Jetpack |
| **Navigation** | Jetpack Navigation + SafeArgs | 2.7.6 |
| **Async** | Kotlin Coroutines + StateFlow | Latest |
| **UI** | Material Design 3 + Dynamic Colors | Latest |
| **Security** | AndroidX Biometric | Latest |
| **Image Loading** | Coil | Latest |
| **PDF Generation** | Android Native `PdfDocument` | — |
| **Email** | JavaMail (Jakarta Mail) via Gmail SMTP | — |
| **Build System** | Gradle (KTS) + AGP 8.3.2 | — |

---

## 📁 Project Structure

```
com.example.everlite/
│
├── EverLiteApplication.kt          @HiltAndroidApp entry point
├── MainActivity.kt                  Single-activity host, NavHostFragment, Biometric lock
├── AuthActivity.kt                  Email + Google Sign-In / Sign-Up
├── SplashActivity.kt                Splash screen (core splashscreen API)
│
├── data/
│   ├── model/                       Note, Task, Notebook, Organization (Parcelable)
│   ├── local/                       Room DB, 4 Entities, 4 DAOs
│   ├── firebase/                    FirebaseXxxRepository (one per entity)
│   │   └── FirebaseLogoutManager    Handles logout + email notification
│   └── room/                        RoomXxxRepository (one per entity)
│
├── di/
│   ├── AppModule.kt                 Binds Firebase repos as default
│   ├── DatabaseModule.kt            Room DB + 4 DAO singletons
│   ├── FirebaseModule.kt            Firebase instances
│   └── RepositoryQualifiers.kt      @RoomRepository custom Hilt qualifier
│
├── ui/
│   ├── base/BaseSearchFragment.kt   Abstract fragment with search bar injection
│   ├── adapters/                    RecyclerView adapters (4)
│   ├── notes/                       NotesFragment + NoteEditorFragment + ViewModels
│   ├── tasks/                       TasksFragment + TaskEditorFragment + ViewModels
│   ├── notebooks/                   NotebooksFragment + NotebookEditorFragment + ViewModels
│   ├── organizations/               OrganizationsFragment + OrganizationEditorFragment + ViewModels
│   └── settings/                    SettingsFragment + ProfileActivity
│
├── notify/
│   └── EmailNotifier.kt             HTML emails via Gmail SMTP, retry with backoff
│
└── utils/
    ├── PdfManager.kt                Native PDF generation, MediaStore save, auto-open
    ├── ColorUtils.kt
    ├── TimeUtils.kt
    └── ThemeController.kt           DataStore wrapper for app preferences
```

---

## 🔑 Authentication Flow

```
App Launch
    ↓
SplashActivity (splashscreen API)
    ↓
Is user already signed in? (Firebase Auth session)
    ├── YES → MainActivity (with biometric lock if enabled)
    └── NO  → AuthActivity
                ├── Email / Password Sign-Up or Sign-In
                └── Google OAuth 2.0 Sign-In
                        ↓
                    MainActivity
```

---

## 🚀 Getting Started

### Prerequisites

- Android Studio Hedgehog or later
- JDK 17
- Android device or emulator running API 24+
- A Firebase project with **Realtime Database** and **Authentication** enabled
- A Gmail account with **App Password** enabled (for email notifications)

### Setup

**1. Clone the repository**
```bash
git clone https://github.com/JAIN2309/everlite-android-app.git
cd everlite-android-app
```

**2. Connect Firebase**

- Go to [Firebase Console](https://console.firebase.google.com)
- Create a new project or use an existing one
- Add an Android app with package name `com.example.everlite`
- Download `google-services.json` and place it in `app/`
- Enable **Email/Password** and **Google** sign-in methods in Firebase Auth
- Enable **Realtime Database** and set rules for authenticated users

**3. Configure local.properties**

Create or edit `local.properties` in the project root:
```properties
GMAIL_APP_PASSWORD=your_gmail_app_password_here
GMAIL_SENDER_EMAIL=your_email@gmail.com
```

> ⚠️ Never commit `local.properties` — it is gitignored by default.

**4. Build and Run**
```bash
./gradlew assembleDebug
```
Or press **Run ▶** in Android Studio.

---

## 🔒 Security

| Feature | Implementation |
|---|---|
| **Biometric Lock** | AndroidX Biometric — fingerprint, face, or device PIN |
| **Privacy Curtain** | Overlay shown on `onStop()` to hide content in app switcher |
| **Gmail App Password** | Injected at build time via `BuildConfig` from `local.properties` — never hardcoded |
| **Firebase Auth** | Session-based authentication with Google OAuth 2.0 support |

---

## 🌙 Dark Mode

EverLite supports full **Material You dynamic theming** with dark mode:
- Toggle from Settings — applied instantly with no restart
- Preference persisted via **DataStore**
- Supports **Material You** dynamic colors on Android 12+ devices

---

## 📦 Dual Backend — Firebase + Room

Every data entity has **two repository implementations**:

| | Firebase Repository | Room Repository |
|---|---|---|
| **Use case** | Default — cloud sync | Offline access |
| **Injection** | Unqualified (default) | `@RoomRepository` qualifier |
| **Binding** | `AppModule` | `AppModule` |

Switch between backends simply by changing the injection qualifier — no business logic changes needed.

---

## 🤝 Contributing

1. Fork the repository
2. Create your feature branch: `git checkout -b feature/amazing-feature`
3. Commit your changes: `git commit -m 'feat: add amazing feature'`
4. Push to the branch: `git push origin feature/amazing-feature`
5. Open a Pull Request

---

## 👨‍💻 Author

**KRISH JAIN**
- GitHub: [@JAIN2309](https://github.com/JAIN2309)

---

## 📄 License

This project is licensed under the MIT License — see the [LICENSE](LICENSE) file for details.

---

<div align="center">

Made with ❤️ using Kotlin & Firebase

</div>
