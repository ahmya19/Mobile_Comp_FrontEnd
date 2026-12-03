# CP-61: an official account is limited to its own place

Owner request (November 30, 2026): the demo official must work with Alangilan reports only and must not receive reports from other places; residents stay the same. One official account is enough for the demo.

## Before and after

| | Before | After |
|---|---|---|
| Official CHANGES reports | only in its (city, barangay) (CP-57) | same |
| Official SEES reports | every community report in the province | only reports in its (city, barangay); a city-wide official (no barangay) sees every barangay of one city |
| Residents | see every community report | unchanged |
| Status history, original photos, push queue | open to every signed-in user (history, report photos) or already scoped | follow the report's visibility and scope |
| Barangay match | exact on the server, case-insensitive in the app | case- and space-insensitive everywhere |

## How

Migration `202611300015_official_scope.sql`: two narrow SECURITY DEFINER helpers (`report_in_my_scope`, `report_id_in_my_scope`; read-only, executable by signed-in users only) used by the `reports_community` and `history_community` RLS policies; `update_report_status`, `can_read_original` and `pending_push_reports` re-created with the case-insensitive match. No table or column changes.

## Evidence

- Backend `npm test` 95/95 (new `official-scope.test.mjs`: visibility by city and barangay including a same-named barangay in another city, city-wide official, case and spaces, history scope, push queue, helper grants). One older assertion changed on purpose: an official of another barangay can no longer see a committed report photo (security-failure-paths), because the photo follows the report.
- **Hosted dry run** (rolled back) passed and persisted nothing; **applied** 2026-11-30 with `supabase db query --remote -f` (not `db push`). `catalog_drift.py`: identical, 0 differences (23 functions).
- **Live check with the dedicated fixture accounts** (sessions signed out afterwards): the official saw 36 reports, all Alangilan / Batangas City; the citizen saw all 55. The live totals matched (55 total, 36 Alangilan / Batangas City).
- No app change, so the APK already in the share folder behaves correctly: an official simply sees fewer reports.

## Known effects and not done

- Hosted instrumentation suites and scripts that assumed an official sees every report (for example official map or feed counts) now see only Alangilan; update their expected counts before the next hosted run. Not run in this checkpoint.
- The city filter in the app still lists all 34 cities for an official; selecting another city simply shows nothing. A UI polish (hide the filter for officials) is optional.
- Two official rows exist (both Alangilan, Batangas City); one is a test fixture and must not be deleted.
- Phone not used.

## Rollback

Restore `reports_community` as `using (withdrawn_at is null)` and `history_community` as `using (true)`; drop the two helpers; re-create `update_report_status`, `can_read_original` and `pending_push_reports` from migrations 014 and 013.
