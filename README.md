# Kavora Native Android

This is a native Android recreation of the supplied Kavora website. The Android interface is written in **Kotlin + Jetpack Compose**. It does not use a WebView.

## Included native screens
- Firebase email/password sign-in and registration
- Home dashboard
- Discover / marketplace backed by the existing Firestore products collection
- Creator Studio product listing and product metadata publishing
- Native Flutterwave checkout initialization and server-side transaction verification
- Purchase settlement records, seller/affiliate commission splits, purchase notifications, and paid-order Library
- Affiliate Hub: eligible product discovery, referral-code generation, link copying, click/conversion counters, and earned-commission totals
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
This is a first native Android port of the supplied source, not a WebView wrapper. Marketplace reads Firestore products. Creator Studio currently publishes product metadata; secure product and cover uploads still need to be wired to the deployed upload endpoints. Product and cover file uploads, automatic return-from-Flutterwave deep linking, server-authoritative order settlement, downloadable-file access hardening, full affiliate reporting charts, notifications inbox and admin moderation still need additional work before production release.

A compiled APK is not committed yet. Build this project in Android Studio after completing Firebase Android registration.


## Native checkout and affiliate flow (current implementation)
- Buyers choose a marketplace product, optionally enter an affiliate code, and start a checkout session through the authenticated `/api/payments/initialize` endpoint.
- The app opens the returned Flutterwave hosted checkout URL in the browser. After payment, the buyer returns to the app and enters the Flutterwave transaction ID; the app calls `/api/payments/verify` before adding the purchase to the Library.
- A verified purchase records the order, calculates the 5% platform fee and product commission rate (capped by the source site's 50% rule), credits the seller and referring affiliate, increments sales/conversion metrics, and creates notifications.
- Affiliate links use the same `affiliateLinks` and `affiliateCodes` Firestore collections and the same `?product=<slug>&ref=<code>` URL convention as the supplied website.
- The Library lists paid orders and opens the stored download URL when one exists.

## Important production requirements
- The current supplied backend has payment initialization and verification endpoints, but no native deep-link callback or server-authoritative order-settlement endpoint. The Android implementation follows the supplied website's Firestore order-finalization pattern after server verification. Before real-money production use, move order creation, wallet credits, affiliate commissions, and idempotency enforcement into a trusted backend transaction; do not rely on a modified client APK to settle balances.
- Configure Android App Links or a backend redirect to return users directly to the app after Flutterwave checkout. Until then, the app asks the buyer to paste the Flutterwave transaction ID after returning from hosted checkout.
- Confirm Firebase Authentication email-verification requirements and Firestore rules. The supplied rules require verified accounts for writes to orders, affiliate links, wallet records, and related collections.
- Product delivery files must already be uploaded and protected delivery metadata must exist at `products/{productId}/delivery/file`. Products without a delivery URL will appear in the Library but cannot be downloaded.
