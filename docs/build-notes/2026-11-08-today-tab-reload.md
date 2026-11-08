# Today tab reload on return

Reported: returning from Week or Places showed the Today loading skeleton each time.

Root cause: HomeViewModel.init already starts the initial load (and consumes splash prefetch). HomeScreen also called loadEvents from LaunchedEffect(Unit). That effect restarts when the retained Home navigation entry is composed again, explicitly replacing Success with Loading and fetching events/plans again. The navigation code keeps Home on the back stack; the screen effect was the duplicate load owner.

Fix: replace the unconditional screen-entry load with a guarded visibility check. HomeViewModel owns the first load; returning to its retained entry uses its current state. Retry, calendar Sync and the event-sheet close/reload path remain. Also initialize loadJob before init launches it, so its in-flight handle is not overwritten with null after construction.

Scope: first-launch-flow only. No main changes, backend changes or provider calls. User approved a rebuilt signed APK at 18:48 IST; publication will use a separate today-fix URL and preserve prior downloads. No emulator/device tests. Ordinary tab returns do not fetch again; an edit (repository invalidation) or a new local date refreshes in place, without clearing the loaded events to a skeleton. No persistent event cache was added.

Validation: signed release build succeeded in 2m19s with EXIT=0. 251 unit tests passed, 0 failures and 0 errors (including 5 new reload-policy cases). Build source d1cf290, branch first-launch-flow. No device/emulator test or actual tab navigation test. Five unit cases cover unchanged returns, cross-tab edits, day rollover and missing stamps. A local source regression check covers duplicate load removal, sole initial load owner, handle initialization order, retained navigation entry, and preserved Retry/Sync/event-edit reload paths. This source check is not a device navigation test.

APK transfer/public download verification pending. Laptop SHA-256: 230501d8920c6d732e1ed30cfe0a9e4c1575a44f26aef66bf0089738e72db31b, 46,678,494 bytes.
