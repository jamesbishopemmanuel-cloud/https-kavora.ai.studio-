# Kavora Native Android

This is a native Android recreation of the supplied Kavora website. The Android interface is written in **Kotlin + Jetpack Compose**. It does not use a WebView.

## Included native screens
- Firebase email/password sign-in and registration
- Home dashboard
- Discover / marketplace backed by the existing Firestore products collection
- Creator Studio product listing and product metadata publishing
- Wallet bank directory and live Flutterwave account-name resolution through the authenticated backend
- Save verified bank account and submit withdrawal request
- Account, affiliate entry point, purchased library entry point, and appearance settings
- Native bottom navigation, Material 3, dark appearance toggle

## Open and build
1. Open this repository in Android Studio.
2. Install Android SDK Platform 35 and JDK 17.
3. Allow Gradle sync to finish.
4. Build > Build Bundle(s) / APK(s) > Build APK(s).
5. For release, configure a signing key using Build > Generate Signed Bundle / APK.

Command line: `gradle :app:assembleDebug`

Expected output: `app/build/outputs/apk/debug/app-debug.apk`

## Firebase setup required
The source website supplied Firebase project `stunning-fragment-qskhn`, custom Firestore database `ai-studio-kavora-719f420b-6846-4a76-ab2e-c6bb86ffb283`, and storage bucket `stunning-fragment-qskhn.firebasestorage.app`. These are in `FirebaseConfig.kt`.

Before distribution:
1. Register Android package `com.kavora.app` in Firebase Console.
2. Add signing SHA-1 and SHA-256 fingerprints.
3. Replace `APP_ID` in `FirebaseConfig.kt` with the Android app ID.
4. Enable Email/Password authentication.
5. Confirm the custom Firestore database and security rules allow the native client.
6. Review Firestore rules for all collections.

Native sign-in currently uses email/password. Native Google Sign-In needs an Android OAuth client and Credential Manager configuration.

## Backend
The app calls `https://kavora.ai.studio` for authenticated bank APIs:
- `GET /api/banks/ng`
- `POST /api/banks/verify`
- `POST /api/banks/validate-token`

All Flutterwave secret keys must remain on the backend, never in the APK. If the backend is hosted on another origin, change `apiBase` in `KavoraRepository.kt`.

## Port status
This is a first native Android port of the supplied source, not a WebView wrapper. Marketplace reads Firestore products. Creator Studio currently publishes product metadata; secure product and cover uploads still need to be wired to the deployed upload endpoints. Checkout/payment verification, complete purchased library, affiliate reporting, notifications and admin moderation still need native flows before production release.

A compiled APK is not committed yet. Build this project in Android Studio after completing Firebase Android registration.
