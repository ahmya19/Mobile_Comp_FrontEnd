# PinPoint

PinPoint is an Android app for reporting community issues (potholes, garbage, broken streetlights, flooding, water interruptions) in the province of Batangas. It is a course project for CS 312 Mobile Computing at Batangas State University, Alangilan Campus.

## Features

- Residents submit a report with a category, description, photo, GPS pin, city or municipality, and barangay.
- Reports are saved on the phone first and sync automatically when a connection returns. Compressed photos (250 KB or less) go over any network; full-resolution originals upload only on unmetered Wi-Fi and resume after an interruption.
- Community map and feed, filterable by city, barangay, category, status, and date.
- Urgency voting: one vote per account; 3 votes raise priority to Medium, 10 to High.
- Officials are assigned to a city and barangay. They see and update only reports in that area, and the reporter gets a push notification when the status changes.
- Owners can correct or withdraw a report until an official or other users act on it.
- SMS reporting through a gateway phone (built and tested up to the gateway; no live gateway yet).

## Technology

- **App:** Kotlin 2.0.21, Jetpack Compose with Material 3, min SDK 24, target SDK 36. WorkManager, SQLite offline queue, OkHttp, MapLibre with OpenStreetMap tiles, Google Play services Location.
- **Backend:** Supabase (Auth, PostgreSQL with row-level security, private Storage, Edge Functions). Firebase Cloud Messaging is used for push notifications only.

## Repository layout

| Path | Contents |
|---|---|
| `app/` | Android app, unit tests (`src/test`) and instrumentation tests (`src/androidTest`) |
| `backend/` | Backend tests, hosted-check scripts, and validation documents |
| `supabase/` | Database migrations, Edge Functions, email templates |
| `CHECKPOINTS.md` | Progress log with a link to the evidence for each checkpoint |
| `BACKEND_DEFECTS.md` | Defect log with fixes and verification |

## Build and run

Requirements: JDK 17 and the Android SDK.

1. Create `local.properties` in the project root with the Supabase project URL and its public (publishable) key:
   ```
   SUPABASE_URL=https://<project-ref>.supabase.co
   SUPABASE_PUBLISHABLE_KEY=<public key>
   ```
2. Optional, for push notifications: place your Firebase `google-services.json` in `app/` (it is not committed).
3. Build the debug APK:
   ```
   ./gradlew assembleDebug
   ```
   The APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Tests

```
./gradlew :app:testDebugUnitTest :app:lintDebug
cd backend && npm install && npm test
```

Instrumentation tests run on a device or emulator with `adb shell am instrument`; see [backend/README.md](backend/README.md) for the commands and the hosted test setup.

## Database changes

Migrations are in `supabase/migrations`, applied in order. The hosted project's migration history uses different timestamps from the file names, so do not run `supabase db push` against it; apply a reviewed migration with `supabase db query --remote -f <file>` and then run `python backend/scripts/catalog_drift.py`, which should report no differences.

## Status

Working and tested: reporting, offline sync, resumable uploads, map and feed, voting, official status updates, push notifications, accounts with email codes. Measured results: report submission averages 0.85 s on Wi-Fi and 1.30 s on cellular; 20 of 20 push notifications arrived within 14.1 s; 12 of 12 offline reports synced within 5.2 s of reconnecting.

Not done yet: live SMS gateway, outdoor GPS accuracy test, usability (SUS) survey, signed release build, web admin dashboard (future work).

More detail: [backend/README.md](backend/README.md) (architecture and database contracts), [CHECKPOINTS.md](CHECKPOINTS.md), and [BACKEND_DEFECTS.md](BACKEND_DEFECTS.md).

## Team (Group 2)

- Buenavista, Christian Paolo M.
- Manalo, Cris Julian V.
- Talagtag, Karl Andrei C.
