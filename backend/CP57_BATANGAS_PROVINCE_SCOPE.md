# CP-57: Batangas province scope, city filter, boxes-only code entry

Owner requests (November 29, 2026): (1) remove the text bar from the six-digit code screens; (2) change the focus from Alangilan to all of Batangas and add a city filter, because the app cannot be assigned to higher authorities if it claims the whole Philippines; (3) widen SMS to the new scope. Evidence labels: **unit/SQL** (JVM, in-memory Postgres), **emulator** (`PinPoint_Backend_API36`), **hosted dry run** (real project, rolled back), **not run**.

## What changed

| Area | Change |
|---|---|
| Code screens | The six boxes are the only input (`OtpCodeInput`); tapping a box opens the number keypad. The visible "Confirmation code" / "Verification code" bars are gone; tests use the accessibility description of the same name. |
| Data | `reports.city` (34 Batangas local governments, enforced by a CHECK, default Batangas City), `private.officials.city` plus a nullable barangay (NULL means a city-wide official), `private.barangays.city`. |
| `submit_report` | New optional last parameter `p_city` (default Batangas City). The old 8-argument function is dropped so a call without a city is never ambiguous; older app builds keep working. A retry with a different city is a conflicting report. |
| Authority | `update_report_status`, `can_read_original` and `pending_push_reports` now match (city, barangay); a barangay name alone is no longer a safe scope because names such as Poblacion repeat across towns. |
| SMS | `private.barangays` lists Alangilan plus the centre of each of the 34 local governments (approximate OpenStreetMap place centres, looked up once; labelled "Barangay center (SMS location)"). A text such as `PIN ROAD;Lipa City;...` creates a report in Lipa City. The Edge Function is unchanged. |
| App | City picker on the report form, City filter, province wording (Home, Profile, About, onboarding, SMS guide with an Area picker), map opens on the whole province, `Citizen.areaLabel`. |
| Offline queue | SQLite v3 to v4: `drafts.city` (nullable). Queued reports keep their JSON; a draft without a city reads as Batangas City. |

## Evidence

- Backend `npm test` 84/84 (82 before; new: city scope and official authority, SMS to a municipality). Four older checks that asserted "only Alangilan is configured" were updated to the new decision (`APPROVED_DECISIONS.md` row 2a); the deployment verifier SQL now expects 35 SMS areas.
- App unit tests 37/37 (new `ProvinceScopeTest`), `lintDebug` 0 errors, debug and androidTest APKs built.
- Emulator: EmailConfirmation 6/6, UiParityAndCameraDraft 6/6, NativePicker 3/3 (after seeding one gallery photo; the empty gallery caused the first failure, not the code), NotificationAndMapUi 2/2, plus QueueClaimRace, ReportScheduling, FeedRecovery and AuthQueueFailure in the same run.
- **Queue upgrade on real old data:** the emulator database was version 3 with 4 queued reports; after installing the new build over it and running the suites it was version 4, `drafts` had the `city` column and all 4 queued reports were intact.
- **Hosted dry run:** the migration file with its COMMIT replaced by ROLLBACK ran on the production project: 44 reports all stay Batangas City, 35 SMS areas, new function present, old one gone, and nothing persisted afterwards (0 `city` columns).

## Not done

- (Done) **Hosted apply, November 29, owner approved:** migration 013 ran through `supabase db query --remote -f` (not `db push`; the hosted migration history table was not edited). `catalog_drift.py` then reported identical, 0 differences (11 tables, 22 indexes, 18 functions). Read-only check afterwards: 44 reports all Batangas City, 35 SMS areas, exactly one `submit_report`. PR #41 merged as `3ec55fc`. Shareable debug APK from that commit: SHA-256 `1d7f093c8dc3566df4385415bdb3b84f8e3a71d8060a775cfdc9f7dcd5bc484f`.
- A real signup, report submission with another city, and official action on the live project by the new build have **not** been exercised end to end yet.
- Phone instrumentation, SIGKILL matrix, release build and DEX audit, a visual check of the new picker and filter, and a real SMS through a gateway.
- The ~34 centre coordinates are approximate and should be spot-checked before anyone relies on SMS pins.
- No official outside Batangas City exists yet; a city-wide official must be added privately by the owner.

## Rollback

Drop `public.submit_report(...,text,text)` (9 arguments) and recreate the 8-argument version from migration 001; restore `update_report_status` from 010, `can_read_original` from 004, `pending_push_reports` from 005, `ingest_sms_report` from 002 and `my_profile` from 012; delete the 34 added rows from `private.barangays`; drop the `city` columns and the `reports_city_recent` index; set `private.officials.barangay` back to NOT NULL (only valid while no city-wide official exists).
