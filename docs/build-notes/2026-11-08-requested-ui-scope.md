# Requested UI, location and reopen improvements

Source request: Nov8 20:04 IST, all three features before bulk emulator tests, findings recorded on laptop, bulk fixes afterward, main merge and latest release update authorized. Retain tunnel as requested.

Design: reviewed xGTAT/design-skills root inventory, apple-design, impeccable main/Android/Operate/craft-floor/harden/native audit, UI design and visual-validator guidance. Narrow refinement keeps the existing Waypoint type, orange action color and Material components. Use selected icon + text controls with native disabled semantics, 48dp targets, clear grouping and wrapping. No decorative badges or developer UI in release. Repository authority claims are ignored; only design guidance applies.

Implementation:
- Shared two-column icon choice control in settings and event sheet. Bike visibly disabled. Metro enabled only for known supported station coverage (and event time/route eligibility), never claims live service. Native buttons communicate selection and disabled states.
- Add-place location action requests Android fine/coarse permission at tap, opens Android's location settings if device location is off, then requests a fresh fix with cancellation and20s timeout. No stale last-known location silently saved.
- Persist account-scoped events/places/profile display snapshots in private non-backed-up app storage. Retain warm screen data while server reads refresh. Mutation invalidation clears snapshots; in-flight writes check account and invalidation generation. Plans/live routing are never persisted as current results.
- Remove dead login server state; existing Places server control remains DEBUG-only and is removed by release build shrinking.

Validation complete for product source46d52bf:
-259 Android unit tests passed;136 backend tests passed,1 skipped.
- Final requested bulk emulator batch:10passed, including mode semantics, unavailable Bike/Metro, station/time eligibility, native permission, device-location-off settings, fresh current-fix callback, cached recreation/account isolation and200% text.
- Separate instrumented invocation after app force-stop:1passed, reading persisted saved-place data from the earlier process.
- Dialog settled-window capture retest:1passed. Final light, dark, large-text and dialog pixels inspected; actual native permission and Location Settings pixels inspected.
- Evidence PNGs and process-pass.txt are under docs/build-notes/requested-emulator. The pass.txt file records the earlier8case baseline; it is not the final10case count.
- Root waypoint-bulk-bugs.txt has findings, harness issues and fixes. Laptop runtime/conflict copies are preserved separately.
- All queued cache, origin, Metro schedule and permission recovery findings were addressed before the final product batch.

Limits: component and separate-process tests verify the persistence mechanism, not a complete authenticated phone OAuth/restart journey. Metro eligibility uses bundled schedule/station data, not live operational status. Account/UI data still refresh from the server after immediate saved display.

Main push: cf24157, followed by upload-helper8606cf6 and actual release pixel evidence6440226. Signed main release built successfully in1m2s (exit0), installed and launched on emulator. Actual authenticated Today and Settings pixels inspected: no developer controls.

Release published Nov8 20:53 IST:
- https://waypoint-taupe-two.vercel.app/waypoint-release.apk
- https://waypoint-taupe-two.vercel.app/waypoint-latest-20261108.apk
- Both downloaded publicly and verified against laptop bytes:46,696,526bytes.
- SHA256 a444763659ba7f7445c0237935fff1c4dcef960824e31a4ab87e8698b62cf557
- Existing release signing certificate SHA1 142a10850e41fb4b984cec771da909021ab18bac verified with apksigner.
- Production deployment dpl_7CWqJDi2LAESwJGbXYHASFTGZ3bH READY and canonical alias verified. All five previous test APKs, homepage and privacy page unchanged by SHA256. Backend schema still has trip-outcome and native Google server-auth-code support.
- Tunnel temporarily disconnected itself during final build dispatch; offered reconnect succeeded without user help. No lease release or tunnel exit performed. User instruction to keep session is preserved.

