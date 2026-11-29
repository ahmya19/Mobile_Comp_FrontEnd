# CP-59 official-side retest (emulator + hosted, fixture identities only)

Build under test: `main` at PR #45 (official controls follow city+barangay authority; status menu offers only legal moves).

| Check | Where | Result |
|---|---|---|
| Whole workflow: citizen submits, official changes Pending -> Under Review, history row, citizen sees the notification (`workflow_hosted_regression.py`, 3 phases) | emulator + hosted | passed after the fixes below (citizen 16.8 s, official 21.6 s, review 7.8 s) |
| Official controls card, legal choices, what Save sends (`OfficialControlsUiTest`, 4 new tests) | emulator | 4/4 |
| Whole instrumentation suite, unfiltered | emulator | 92 pass, 14 skipped by design (hosted/phone gated), 3 need credentials/phase arguments (run separately above) |
| Official lifecycle through the real RPCs (`official_lifecycle_hosted.py`, new): illegal move refused, 5 legal changes each notify once, priority-only silent, history = 5, citizen cannot change status, official refused in another city, official cannot read the citizen's notifications | hosted | 15/15, cleaned to baseline |
| Ordinary-client authorization probe (`hosted_authz_probe.py`) | hosted | 49/49 |
| Backend tests / Edge type check / host-tool tests | local | 84/84, clean, 31/31 |
| Real UI as official: header "Alangilan, Batangas City"; Kayumanggi report shows no controls; Alangilan report shows controls with Pending / Under Review / Rejected only (nothing saved on others' reports) | emulator, screenshots reviewed | as expected |

## Defects found and fixed
1. **Test drift (WorkflowRehearsalTest, PushRecipientSetupTest):** tapped "Sign out" without scrolling; the Profile page is now longer, so the tap missed and the official phase could not start. Fixed with `performScrollTo()`.
2. **Tool guard too strict (`workflow_hosted_regression.py`):** a background original upload that completed (unmetered Wi-Fi) set `original_path`, so the cleanup guard refused to delete the trial report and left a report, photo and original behind. The guard now accepts a null `original_path` or exactly `<owner>/<report>/original`; object cleanup removes that exact original through the trusted Storage API and verifies byte absence. Covered by a new host-tool test.

## Not run / observations
- `HostedOfficialMapTest` needs a bespoke host-built oracle for the older 36-report data; not run (skipped by design).
- No phone run in this round; emulator and hosted only.
- Cosmetic, not changed: community report details still say "Back to My Reports" (existing tests select on it); the status dropdown opens above-left of its button.
- Baseline drift is other people's live testing (47 -> 48 reports, one more photo and original); no fixture residue: 0 fixture device registrations, `catalog_drift` 0 differences.
