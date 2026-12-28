# Play Store release

Package `pk.woodyard` (Play app "Wood Yard", Badar Digital), internal testing.

Every push to `main` touching `app/**` (or a manual run of
`.github/workflows/play-store.yml`) tests, lints, builds a signed AAB with
version code = highest Play bundle + 1, and publishes it to the internal
testing track as `main-<versionCode>`. Version name stays `1.0.5` until changed
in `app/build.gradle.kts`.

Required Actions secrets (values never committed):

- `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`,
  `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD` — upload keystore.
- `GOOGLE_SERVICES_JSON_BASE64` — base64 of `app/google-services.json` from
  Firebase project `woodyard-65bb2` (package `pk.woodyard`). Without it CI
  fails instead of shipping sample data.
- `PLAY_SERVICE_ACCOUNT_JSON` — Play upload service account with access to
  this app.

Firebase: project `woodyard-65bb2`, Email/Password + Google sign-in,
Firestore `asia-south1` with `firestore.rules` / `firestore.indexes.json`
from this repo. Upload-key and Play app-signing SHA fingerprints are
registered on the Firebase Android app for Google sign-in.
