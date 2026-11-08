# Today tab reload on return

Reported: returning from Week or Places showed the Today loading skeleton each time.

Root cause: HomeViewModel.init already starts the initial load (and consumes splash prefetch). HomeScreen also called loadEvents from LaunchedEffect(Unit). That effect restarts when the retained Home navigation entry is composed again, explicitly replacing Success with Loading and fetching events/plans again. The navigation code keeps Home on the back stack; the screen effect was the duplicate load owner.

Fix: replace the unconditional screen-entry load with a guarded visibility check. HomeViewModel owns the first load; returning to its retained entry uses its current state. Retry, calendar Sync and the event-sheet close/reload path remain. Also initialize loadJob before init launches it, so its in-flight handle is not overwritten with null after construction.

Scope: first-launch-flow only. No main changes, backend changes, provider calls, deployment, or new APK publication. A rebuilt APK is required for the phone to get this client-side fix. No emulator/device tests. Ordinary tab returns do not fetch again; an edit (repository invalidation) or a new local date refreshes in place, without clearing the loaded events to a skeleton. No persistent event cache was added.

Validation: pending compile and existing unit suite. Five unit cases cover unchanged returns, cross-tab edits, day rollover and missing stamps. A local source regression check covers duplicate load removal, sole initial load owner, handle initialization order, retained navigation entry, and preserved Retry/Sync/event-edit reload paths. This source check is not a device navigation test.
