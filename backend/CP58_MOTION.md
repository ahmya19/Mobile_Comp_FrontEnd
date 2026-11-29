# CP-58: motion polish

Owner request (November 29, 2026): add smooth animation with the assets available (none). Everything is drawn in code with Jetpack Compose animation APIs: no new dependency, image, font or animation file, so the APK size and the $0 budget are unchanged. Mode: task app (Material motion), so motion explains feedback, state and continuity and never makes a person wait.

## Motion language (`screens/Motion.kt`)

Standard, emphasized-decelerate (arrivals) and emphasized-accelerate (exits) easing; durations 120 ms (press), 200 ms (state change), 320 ms (layout/overlay), 560 ms (the one authored moment). Only transform, opacity and colour are animated. No bounce. System "Remove animations" is honoured: Compose ends every animation instantly, and decorative extras also check `rememberReduceMotion()`.

## What moves and why

| Where | Motion | Job |
|---|---|---|
| Report submitted | Core settles, the two halo rings follow outward, one ripple fades past them, then the check draws itself (about 0.7 s); the report-number card eases in after it. End state is the PDF Board 3.8 graphic unchanged. | The one authored moment: acknowledges the action |
| Cards and rows (reports, Home, notifications, profile rows) | Settle to 97% while pressed (120 ms) | Immediate feedback |
| Report, notification, saved and urgent lists | Items slide to their new place and fade in or out | Continuity when a filter or status reorders them |
| Filter panel, error banner | Expand and collapse instead of popping | Layout change made legible |
| Photo viewer | Opens with a short scale and fade | Continuity from the card |
| Vote button | Small pop and colour ease when the vote flips | Confirms the action |
| Status timeline | Fills left to right when a report opens and eases on status change | Shows progress and relationship |
| Profile stats | Count to a changed value (no animation on first show) | State change |
| Code boxes | Active box and entered digits respond | Feedback while typing |
| First load of a report list | Report-shaped skeleton cards with a calm pulse instead of a bare line | Loading state; the only infinite animation, only while shown |

Not animated on purpose: first-load list choreography (people should not wait), map pins (MapLibre), and the existing screen transitions and bottom bar (kept).

## Shipped

PR #43 merged as `44f7f8f` on November 29, 2026. Shareable debug APK built from that commit: SHA-256 `0423b65ec159b0dce25395ad05119d62775e5d52cab96ccb4d9d0216cd6d5902`.

## Evidence

- Emulator `PinPoint_Backend_API36`: 34 UI tests (OnboardingAndMotion, UiParityAndCameraDraft, EmailConfirmation, NativePicker, NotificationAndMapUi, FeedRecovery, ReportScheduling, LocationPermission, QueueClaimRace) pass with animations ON and again with animations OFF (the emulator's original setting, restored afterwards).
- Success sequence reviewed frame by frame (0, 100, 200, 300, 450, 600, 900 ms) from a throwaway test that stepped the animation clock; the skeleton and code-box frames were reviewed the same way. That test is not part of the repo.
- `:app:testDebugUnitTest` passes; `lintDebug` 0 errors (37 warnings, unchanged).
- **Not run:** the owner's phone, frame-rate or jank measurement on hardware, the SIGKILL matrix, the release build. Gesture feel (press scale, list reordering) is unreviewed on a real finger.
