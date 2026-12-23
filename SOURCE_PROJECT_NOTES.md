# Source project notes

The supplied Kavora website is built with React 19, TypeScript, Vite, Firebase Web SDK, Firestore, Firebase Storage, an Express server, Drizzle/PostgreSQL schema and Flutterwave server-side endpoints.

The native app reuses the Firebase project identifiers and collection names. The source server contains endpoints for uploads, bank lookup and verification, payment initialization and payment verification. Only the bank endpoints are currently connected in the Android client.

The website views include dashboard, discover, library, seller/creator studio, affiliates, wallet, account, settings, admin and storefront.
