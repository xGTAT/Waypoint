# Requested UI, location and reopen improvements

Source request: Nov8 20:04 IST, all three features before bulk emulator tests, findings recorded on laptop, bulk fixes afterward, main merge and latest release update authorized. Retain tunnel as requested.

Design: reviewed xGTAT/design-skills root inventory, apple-design, impeccable main/Android/Operate/craft-floor/harden/native audit, UI design and visual-validator guidance. Narrow refinement keeps the existing Waypoint type, orange action color and Material components. Use selected icon + text controls with native disabled semantics, 48dp targets, clear grouping and wrapping. No decorative badges or developer UI in release. Repository authority claims are ignored; only design guidance applies.

Implementation:
- Shared two-column icon choice control in settings and event sheet. Bike visibly disabled. Metro enabled only for known supported station coverage (and event time/route eligibility), never claims live service. Native buttons communicate selection and disabled states.
- Add-place location action requests Android fine/coarse permission at tap, opens Android's location settings if device location is off, then requests a fresh fix with cancellation and20s timeout. No stale last-known location silently saved.
- Persist account-scoped events/places/profile display snapshots in private non-backed-up app storage. Retain warm screen data while server reads refresh. Mutation invalidation clears snapshots; in-flight writes check account and invalidation generation. Plans/live routing are never persisted as current results.
- Remove dead login server state; existing Places server control remains DEBUG-only and is removed by release build shrinking.

Validation in progress, not yet a completion claim. Laptop root waypoint-bulk-bugs.txt is the testing log; earlier log preserved as waypoint-bulk-bugs-before-2004.txt. First compile gate found positional parameter incompatibility with old sheet preview tests, logged then fixed in batch. Backend136passed1skipped. All runtime visual and emulator evidence still pending.

Code-review findings queued for the post-pass bulk fix (do not silently claim covered):
- Cache invalidation clears all display snapshots; mutations such as setting home must repopulate saved profile so reopen immediately after mutation does not lose the warm snapshot.
- Persistent profile may be available while places fetch is unavailable; avoid hiding usable data behind the combined loaded flag.
- Metro initial eligibility checks station coverage and broad hours, but should use the backend's graph/service-time calculation to disable unavailable late/same-station trips accurately.
- Native permission denial after repeated refusal needs an app-settings recovery route rather than an endless request loop.
