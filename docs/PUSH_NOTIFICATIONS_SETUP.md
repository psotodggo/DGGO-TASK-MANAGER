# DGGO Task Manager — Push Notifications Deployment Guide (Windows)

This project now includes the complete native Android FCM client (`firebase-messaging`), 8 Android notification channels, `POST_NOTIFICATIONS` permission flow, deep-link routing, owner-only device-token storage (`users/{userId}/devices/{deviceId}`), Notification Settings screen, unified Alerts feed, updated Firestore security rules, and the production Cloud Functions backend in `/functions/`.

## What Still Needs to Be Deployed in Firebase Console

Inside AI Studio's sandbox, Firestore + Google Sign-In are provisioned and security rules are deployed, but **Firebase Cloud Functions** (required for background/closed-app push delivery, automatic daily deadline checks, and server-side token revocation) must be deployed to your Firebase project `gen-lang-client-0141992384` using the Firebase CLI.

### Step 1 — Upgrade Firebase Project Plan (for Cloud Functions)
1. Open [Firebase Console](https://console.firebase.google.com/).
2. Select project **`gen-lang-client-0141992384`**.
3. Click **Upgrade** (Blaze pay-as-you-go plan is required by Google Cloud to deploy Cloud Functions & Cloud Scheduler). Low-volume internal teams usually stay within the free monthly tier.

### Step 2 — Install Node.js 20 & Firebase CLI on Windows
1. Install **Node.js 20 LTS** from https://nodejs.org/.
2. Open **PowerShell** (or Command Prompt) and run:
   ```powershell
   npm install -g firebase-tools
   firebase login
   ```

### Step 3 — Deploy Cloud Functions
1. Extract your exported project ZIP to a folder on Windows, e.g. `C:\dggo-task-manager`.
2. Open **PowerShell** inside that folder:
   ```powershell
   cd C:\dggo-task-manager\functions
   npm install
   cd ..
   firebase use gen-lang-client-0141992384
   firebase deploy --only functions
   ```
3. Confirm in Firebase Console → **Build → Functions** that all triggers are deployed (`onTaskCreated`, `onTaskUpdated`, `onProgressHistoryCreated`, `onFeedbackCreated`, `onExtensionCreated`, `onExtensionUpdated`, `onDocumentUploaded`, `onMessageCreated`, `onUserUpdated`, `onImportBatchCreated`, `checkTaskDeadlines`, `onTestNotificationRequested`).

### Step 4 — Release Signing Key (If Exporting APK/AAB)
If you build a **release** APK in Android Studio, add your release keystore's **SHA-1** and **SHA-256** fingerprints under **Firebase Console → Project Settings → Your Apps → Android app (`com.aistudio.dggotasks.kqrmpv`)**, then download the updated `google-services.json` into `app/google-services.json`.

### Step 5 — Optional Web Push Setup (Only If Hosting a Separate Web App)
1. Register a Web app in Firebase Console → Project Settings.
2. Under **Cloud Messaging → Web configuration**, generate a **Web Push certificate (VAPID key)**.
3. Copy `/web-push/firebase-messaging-sw.js` to your HTTPS web app's public root and fill in your Firebase Web App config values.

### Step 6 — Real-Device Verification Checklist
Install the APK on a **physical Android device** (Android 13+ recommended) and verify:
- Permission prompt appears after sign-in/approval and denial shows the disabled warning honestly.
- Profile → **Push Notification Settings** shows **Device Token Registered** with a timestamp.
- Tap **Send Backend Test Push Request** → verify status updates to `SENT` and a normal Android notification arrives in the notification shade.
- Test with app **open** (foreground), **minimized** (background), and **swiped closed** (terminated).
- Tap a task notification → opens the exact task; tap a message notification → opens the exact thread.
- Deactivate a test user → Cloud Function revokes their device tokens immediately so they stop receiving pushes.
