# Firebase setup

The app runs on sample data until `app/google-services.json` exists. Add it and the same
build uses Firebase Auth + Cloud Firestore (see `AppServices` in `MainActivity.kt`).

## 1. Create the project (free Spark plan is enough)

1. Firebase console → Add project.
2. Build → Authentication → Sign-in method: turn on **Email/Password** and **Google**.
   Nothing is ever sent: phone numbers become private emails (`923001234567@phone.woodyard.app`),
   and there is no confirmation step.
3. Build → Firestore Database → Create (production mode, region close to Pakistan, e.g. `asia-south1`).
4. Project settings → Add app → Android, package `pk.woodyard`. Add your debug and release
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
Publishing to Google Play does not deploy them: run the command again after the rules change.
They are tested on the Firestore emulator by the "Database rules" workflow (`qa/rules`).

## Staff permissions and cities (same names on the phone and the web)

- `businesses/{bid}/staff/{uid}`: `role` (Owner, Manager, Assistant), `permissions` (list of names),
  `warehouseIds`, `cities` (city names whose people and workshops they see; empty = all).
- Permission names: SeeProfit, SeeBuyerBalances, SeeAdvance, SeeMoneyTotals, SeeRates, ManageStaff,
  AddStockIn, SendTrucks, AddMoney, AddExpenses, EditPeople, AddCities, EditOld, MoveStock, Export.
  Assistant preset = AddStockIn, SendTrucks, AddMoney, AddExpenses. Manager preset = all but ManageStaff.
- `businesses/{bid}/workshops|people/{id}/rates/{auto}`: every change of the person's `rate`: `from`, `to` (Rs per munn,
  null for none), `day`, `by`, `entryId` (the stock in it was changed on, else null), `createdAt`. Written in the same batch as the change (person form, Usual rates, Stock in).
- `businesses/{bid}/cities/{id}`: `name`, `nameLower`, `hidden`. People, workshops and warehouses
  keep the city name; renaming a city updates them in one batch.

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

- **Photos** stay free without Cloud Storage: each one is shrunk on the phone (longest side
  1280 px, about 150 KB) and saved as bytes in `businesses/{bid}/photos/{id}`. Entries keep only
  the ids, so lists never download pictures; a picture is read once per phone and then kept in
  the app's files. The free plan's 1 GB holds roughly 6,000 photos.
- **Forgot password**: email accounts get Firebase's free reset link. By default it opens
  Firebase's own page; if the phone opens it with the app, the New password screen handles it
  (intent filter on `<project>.firebaseapp.com/__/auth/action`). Phone accounts reset by adding
  an email or connecting Google in Account (the email change finishes when its free link is
  opened; `logins/{phone}` then points the phone to that email).
- **Owner resets a staff password**: needs a small Cloud Function (Blaze). Today the owner can
  remove the staff member and add them again with a new password.
