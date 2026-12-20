# Firebase setup

The app runs on sample data until `app/google-services.json` exists. Add it and the same
build uses Firebase Auth + Cloud Firestore (see `AppServices` in `MainActivity.kt`).

## 1. Create the project (free Spark plan is enough)

1. Firebase console → Add project.
2. Build → Authentication → Sign-in method: turn on **Email/Password** and **Google**.
   Nothing is ever sent: phone numbers become private emails (`923001234567@phone.woodyard.app`),
   and there is no confirmation step.
3. Build → Firestore Database → Create (production mode, region close to Pakistan, e.g. `asia-south1`).
4. Project settings → Add app → Android, package `app.woodyard`. Add your debug and release
   **SHA-1** (needed for Google sign-in): `./gradlew signingReport`.
5. Download `google-services.json` into `app/`. It is in `.gitignore`.

## 2. Rules and indexes

```
npm i -g firebase-tools
firebase login
firebase use --add            # pick the project
firebase deploy --only firestore
```

This deploys `firestore.rules` (each business is a private workspace; staff permissions are
checked on the server) and `firestore.indexes.json` (one index: warehouse movements).

## How reads are kept low

| Screen | Reads |
| --- | --- |
| Home | 1 business doc + people + warehouses (shared listeners, cached on the phone) |
| Day book | the recent-entries listener (already open) + a few `days/` counter docs |
| Reports | 1 `months/{yyyy-MM}` doc |
| Warehouse | 1 `warehouseMonths/` doc + its movements |
| Search | 0 (searches what is already on the phone) |

- One listener per list, shared by every component (`shared()` in `FirestoreBusinessRepository`).
- Totals are counters updated with `FieldValue.increment` in the same batch as the entry.
- Writes are batches (work offline); the app never waits for the server to save.
- Persistent cache (200 MB) with index auto-creation, so the app works fully offline.

## Business rules

All money and stock rules are in `data/Postings.kt` (no Firebase code, unit tested in
`app/src/test`). Each entry stores its effects, so cancelling writes the exact opposite.

## Not done yet

- **Photos** are kept on the phone (their address is saved with the entry). Uploading them needs
  Cloud Storage, which now requires the Blaze plan (it has a free quota but needs a card).
- **Forgot password**: email accounts get Firebase's free reset link. By default it opens
  Firebase's own page; if the phone opens it with the app, the New password screen handles it
  (intent filter on `<project>.firebaseapp.com/__/auth/action`). Phone accounts reset by adding
  an email or connecting Google in Account (the email change finishes when its free link is
  opened; `logins/{phone}` then points the phone to that email).
- **Owner resets a staff password**: needs a small Cloud Function (Blaze). Today the owner can
  remove the staff member and add them again with a new password.
