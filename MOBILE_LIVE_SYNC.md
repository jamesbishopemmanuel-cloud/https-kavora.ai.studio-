# Kavora Android live sync

The native Android app connects directly to the live Kavora domain and the same Firebase project/database used by the website. It does not load the website in a WebView.

## What updates automatically

- Published products are watched with Firestore snapshot listeners. Website changes to product title, price, category, cover URL, seller and affiliate eligibility appear in the app without an APK update.
- The seller's product list is also realtime.
- App name, tagline, announcement banner, maintenance notice and navigation visibility are remotely controlled by one Firestore document.
- Orders, purchases, affiliate links and wallet records use the shared Firebase data collections already used by the app.

## Required shared Firestore document

In the Firebase project configured for Kavora, create:

- Collection: `appConfig`
- Document: `mobile`

Example fields:

```json
{
  "appName": "Kavora",
  "tagline": "Sell your digital products",
  "announcement": "New creator tools are now available.",
  "showMarket": true,
  "showStudio": true,
  "showWallet": true,
  "showAffiliates": true,
  "showLibrary": true,
  "maintenanceMode": false,
  "websiteUrl": "https://kavora.ai.studio",
  "supportUrl": "https://kavora.ai.studio"
}
```

The Android app listens to this document in realtime. Update it from the website's authenticated admin settings or Firebase Console. Do not allow unauthenticated clients to write this document. Restrict writes to trusted administrators using Firestore Security Rules/custom claims.

## Website integration

The website and Android app must use the same Firebase project and the same Firestore database ID. When an administrator changes app settings on the website, the website backend should write the fields above to `appConfig/mobile`. Product publishing/editing should update the existing `products` documents, rather than creating a separate mobile catalogue.

## Important limitation

This live-sync mechanism updates shared data, app announcements, feature visibility and supported remote settings. It does not translate arbitrary new React website pages or CSS layouts into native Compose screens. New interactive screen designs still need a native Compose implementation (or a separately designed, tightly validated server-driven UI schema) and an app release. The native app remains independent of WebView.

## Backend URL

The app's authenticated API requests use `https://kavora.ai.studio` for payment initialization/verification and bank endpoints. Keep Flutterwave secret keys on the server only; never place them in the Android app or public Firestore configuration.
