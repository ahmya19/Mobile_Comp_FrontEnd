<p align="center">
  <img src="docs/images/logo.png" alt="PinPoint logo" width="96" height="96">
</p>

<h1 align="center">PinPoint</h1>

<p align="center">
  Report a problem in your barangay. Pin it, photograph it, and watch it get fixed.<br>
  A community issue-reporting app for the province of Batangas.
</p>

<p align="center">
  <img alt="Platform" src="https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white">
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white">
  <img alt="Supabase" src="https://img.shields.io/badge/backend-Supabase-3ECF8E?logo=supabase&logoColor=white">
  <img alt="Firebase" src="https://img.shields.io/badge/push-Firebase%20Cloud%20Messaging-FFCA28?logo=firebase&logoColor=black">
</p>

<p align="center">
  <img src="docs/images/hero.png" alt="PinPoint screens: onboarding, sign in, home, report form, map and report details">
</p>

PinPoint is an Android app where residents report community problems (potholes, uncollected garbage, broken streetlights, flooding, water interruptions) with a photo, an exact GPS location and a timestamp. Barangay officials see the reports for their own area, change their status, and the person who reported it gets a push notification. It is built to keep working on weak or no internet.

It is a course project for **CS 312 Mobile Computing**, Batangas State University, The National Engineering University, Alangilan Campus.

## Contents

- [Why PinPoint](#why-pinpoint)
- [Features](#features)
- [A look at the app](#a-look-at-the-app)
- [How it works](#how-it-works)
- [Measured results](#measured-results)
- [Technology](#technology)
- [Repository layout](#repository-layout)
- [Build and run](#build-and-run)
- [Tests](#tests)
- [Database changes](#database-changes)
- [Status](#status)
- [Team](#team)

## Why PinPoint

In many communities, problems get reported through scattered channels: Facebook posts, barangay group chats and walk-in complaints. The reports arrive in different formats, are hard to prioritise, and often never get a reply. Officials have no single map of where problems cluster, and residents without stable data often cannot report at all.

PinPoint puts the report, the proof, the location and the status in one place, and it is designed for changing conditions: Wi-Fi at home, prepaid data outside, and plain SMS when data runs out.

## Features

| | |
|---|---|
| **Report in under a minute** | Pick a category, add a photo from the camera or gallery, write a description, and pin the location with GPS or by long-pressing the map. Photos are compressed to 250 KB or less and stripped of EXIF and GPS metadata. |
| **Works offline** | Reports are saved on the phone first and sync by themselves when a connection returns, with no duplicates. Unsent reports can be saved as drafts, edited or deleted. |
| **Smart photo upload** | The compressed photo goes over any network. An optional full-resolution original (up to 10 MB) uploads only on unmetered Wi-Fi and resumes after an interruption. |
| **Community map and feed** | An interactive map with priority-coloured pins and a feed, both filterable by city, barangay, category, status and date. |
| **Urgency voting** | One vote per account. Three votes raise a report to Medium priority, ten to High. |
| **Official tools** | Officials are assigned a city and barangay. They see and update only the reports in that area, and the reporter is notified when the status changes. |
| **Track your report** | Pending, Under Review, In Progress, Resolved (or Rejected), with a status history and push notifications. |
| **Fix a mistake** | Owners can edit or withdraw a report until an official or another user acts on it. After that it is locked to keep a clear record. |
| **SMS fallback** | A guide builds a one-message report (`PIN ROAD;Alangilan;Pothole near the school`) for areas without data. The backend parser is done; the gateway phone is not live yet. |
| **Accounts** | Email and password sign-up confirmed with a six-digit code, with the same flow for password reset. Public sign-up creates residents only. |

## A look at the app

<table>
  <tr>
    <td align="center"><img src="docs/images/screen-onboarding.png" width="200" alt="Onboarding"><br><sub><b>Onboarding</b><br>Three quick slides</sub></td>
    <td align="center"><img src="docs/images/screen-home.png" width="200" alt="Home"><br><sub><b>Home</b><br>Your reports and the community's</sub></td>
    <td align="center"><img src="docs/images/screen-report.png" width="200" alt="Report form"><br><sub><b>Create a report</b><br>Category, photo, place</sub></td>
    <td align="center"><img src="docs/images/screen-map.png" width="200" alt="Map"><br><sub><b>Explore map</b><br>Priority-coloured pins</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/images/screen-details.png" width="200" alt="Report details"><br><sub><b>Report details</b><br>Timeline, votes, history</sub></td>
    <td align="center"><img src="docs/images/screen-sms.png" width="200" alt="SMS guide"><br><sub><b>SMS guide</b><br>Report by text, no data</sub></td>
    <td align="center"><img src="docs/images/screen-offline.png" width="200" alt="Offline onboarding slide"><br><sub><b>Built for weak signal</b><br>Save offline, sync later</sub></td>
    <td align="center"><img src="docs/images/screen-permissions.png" width="200" alt="Permission primer"><br><sub><b>Permissions</b><br>Explained before asked</sub></td>
  </tr>
</table>

The screens follow the project's UI design: a white canvas, soft violet accents, charcoal cards, and a floating bottom bar with a centre camera button.

## How it works

```mermaid
flowchart LR
    A[Resident fills in a report] --> B[Photo compressed, saved on the phone]
    B --> C{Connection?}
    C -- no --> D[Stays in the offline queue]
    D --> C
    C -- yes --> E[(Supabase: Postgres + private Storage)]
    E --> F[Report on the map and feed]
    E -. Wi-Fi only, resumable .-> G[Full-resolution original]
    H[Official changes the status] --> E
    E --> I[Outbox and Edge Function] --> J[Firebase Cloud Messaging] --> K[Reporter's phone]
```

1. The report and its compressed photo are written to a durable on-phone queue before anything touches the network.
2. A background worker uploads it when a connection is available, so a dropped connection or a killed app never loses it.
3. The server stores the report behind row-level security. Officials can read and change only the reports for their own city and barangay.
4. When an official changes a status, the server queues a notification and Firebase Cloud Messaging delivers it to the reporter.

Security in brief: row-level security on every table, a private photo bucket, GPS and EXIF stripped from uploads, no secrets in the APK, and original uploads pinned to HTTPS on `*.supabase.co`.

## Measured results

Tested on a physical TECNO CL8 (Android 15), with extra checks on an emulator and a second phone.

| What we checked | Target | Result |
|---|---|---|
| Report submission, Wi-Fi (20 runs) | 10 s or less on average | **0.85 s** average |
| Report submission, mobile data (20 runs) | 10 s or less on average | **1.30 s** average |
| Upload size | 300 KB or less | **135 KB** at most |
| Push notification delivery (20 runs) | within 30 s | **20 of 20**, slowest 14.1 s |
| Offline reports syncing after reconnecting | within 60 s, none lost | **12 of 12 within 5.2 s** |
| App force-closed mid-upload | nothing lost or duplicated | **7 of 7** recovery scenarios |
| Access control checks | unauthorised actions blocked | **49 of 49** role checks, **16 of 16** private-photo checks |

These are single-device results on the build tested. Later features (province-wide scope, official area limits, edit and withdraw) were checked with automated tests but the timing runs were not repeated on the final build.

## Technology

- **App:** Kotlin 2.0.21, Jetpack Compose with Material 3, Android Gradle Plugin 8.12.0, minSdk 24, targetSdk 36. WorkManager, SQLite offline queue, OkHttp, resumable TUS uploads, MapLibre with OpenStreetMap tiles, Google Play services Location.
- **Backend:** Supabase Free (Auth, PostgreSQL with row-level security, private Storage, Edge Functions, `pg_cron`). Firebase Cloud Messaging is used for push notifications only. Confirmation emails go out through Brevo SMTP.
- **Cost:** everything runs on free plans.

## Repository layout

| Path | Contents |
|---|---|
| `app/` | Android app, unit tests (`src/test`) and instrumentation tests (`src/androidTest`) |
| `backend/` | Backend tests and hosted-check scripts |
| `supabase/` | Database migrations, Edge Functions, email templates |
| `docs/images/` | Logo and screenshots used in this README |
| `docs/guides/` | Setup, testing and demo guides |
| `docs/test-reports/` | Validation reports for each tested feature |
| `docs/dev-log/` | Progress log (`CHECKPOINTS.md`) and defect log (`BACKEND_DEFECTS.md`) |

App source, `app/src/main/java/com/example/pinpoint/`:

| Package | Contents |
|---|---|
| `MainActivity.kt` | App entry point |
| `data/model/` | Data classes: `Report`, `Citizen`, filters, the list of Batangas cities |
| `data/remote/` | Supabase connection (`SupabaseBackend`) and sign-in (`SupabaseAuth`) |
| `data/local/` | On-phone storage: offline report queue (`ReportQueue`) and saved session |
| `data/repository/` | Report and notification loading, filtering and paging |
| `sync/` | Background upload workers and Wi-Fi-only resumable photo upload |
| `push/` | Firebase push notifications and device registration |
| `media/` | Photo compression and camera capture files |
| `util/` | Password strength, SMS message format, user-facing error text |
| `viewmodel/` | `PinPointViewModel`, which connects the screens to the data |
| `ui/` | Screens grouped by feature (`auth`, `home`, `report`, `details`, `map`, `myreports`, `notifications`, `profile`, `sms`, `onboarding`), plus `navigation`, shared `components` and `theme` |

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

To try it, copy the APK to an Android phone, allow installs from that source, open PinPoint, create a resident account and enter the six-digit code from the email.

## Tests

```
./gradlew :app:testDebugUnitTest :app:lintDebug
cd backend && npm install && npm test
```

Tests sit in the same packages as the code they check, so `app/src/test/.../util/UiTextTest.kt` tests `util/UiText.kt`. Instrumentation tests (`app/src/androidTest`) are grouped the same way: `sync/` for the offline queue and uploads, `push/`, `media/`, `data/`, and `ui/<screen>/`; `support/` holds the fake Supabase server they share.

Instrumentation tests run on a device or emulator with `adb shell am instrument`. See [backend/README.md](backend/README.md) and [docs/guides/](docs/guides) for the commands and the hosted test setup.

## Database changes

Migrations are in `supabase/migrations`, applied in order. The hosted project's migration history uses different timestamps from the file names, so do not run `supabase db push` against it. Apply a reviewed migration with `supabase db query --remote -f <file>`, then run `python backend/scripts/catalog_drift.py`, which should report no differences.

## Status

**Working and tested:** reporting, offline sync, resumable uploads, map and feed, voting, official status updates, push notifications, accounts with email codes, owner edit and withdraw.

**Not done yet:** live SMS gateway (needs a spare phone and SIM), outdoor GPS accuracy test, usability (SUS) survey, signed release build, and a web admin dashboard (future work).

## Documentation

| Document | Description |
|---|---|
| [Backend overview](backend/README.md) | Architecture, database contracts and hosted test scripts |
| [Evaluation report](docs/qa/evaluation-report.md) | Measured results and the acceptance work still open |
| [Defect log](docs/qa/defect-log.md) | Every defect found, with cause and fix |
| [Progress log](docs/qa/progress-log.md) | What was built and verified, in order |
| [Feature test reports](docs/qa/reports/) | One report per tested feature (voting, offline sync, push, map, storage…) |
| [Groupmate testing guide](docs/guides/GROUPMATE_TESTING_GUIDE.md) | How to install the APK and test the app on your own phone |
| [Approved decisions](docs/guides/APPROVED_DECISIONS.md) | Scope and policy decisions (province scope, official areas, voting thresholds) |

## Team

CS 312 Mobile Computing, Group 2, Batangas State University - Alangilan.

- Buenavista, Christian Paolo M.
- Manalo, Cris Julian V.
- Talagtag, Karl Andrei C.
