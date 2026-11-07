# Bulk test pass
Record findings without fixing until all independent scenarios finish.

- Run backend suite + synthetic chronological held-out evaluation, preserving output.
- Build debug APK and run all Android unit tests. Record failures, do not fix yet.
- Install only the new successful APK. Record commit and APK SHA-256.
- Login, no developer server button or badges. No old APK fallback.
- Settings Preferred mode: every option saves and survives reopen, network error visible.
- Event override saves, resets to preferred, re-arms plan and alerts.
- Car/bicycle/walking: one request per compute, departAt shown in captured fake request; ceil, span/allowance, conservative leave-by.
- Get-ready 10 min before main; stale/retimed alarms, repeated refresh, reboot, skip/left, notification denied, exact alarm denied.
- Departure tap queues original timestamp durably; offline/retry; duplicate tap; feedback exactly once after start; each action and missing departure.
- Feedback model: late departure, early/on-time, open-ended, missing; caps, threshold, local bucket, immutable baseline, no numeric claim.
- Metro: same line, transfer, no access, outside city, closed service, scheduled/no-live wording.
- No motorcycle, Google provider, comparison view, door-buffer setting.
- Light/dark, font scale 1.3, back/navigation, app relaunch. Restore original device settings.
- Existing calendar/class timetable/saved data unchanged. Prefix any explicitly authorized test events WP-TEST; no attendees.
- End full pass, then one bulk fix batch and repeat whole pass.
