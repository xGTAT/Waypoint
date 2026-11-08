# Waypoint development workflow

Status: agreed with the owner on 2026-10-27. The runner script and templates are in this repo; nothing here has been run yet on a real batch, so no timing or success claim is made.

## Where work runs

- Development side: implementation, and fixing the issues a test batch collected. No Gradle builds there.
- GitHub: the sync point between the two sides, fast-forward only on a feature branch.
- Laptop: Gradle build, unit tests and the emulator workflows. All of that runs there.
- Reason: running the whole workflow on one machine crashed the build box too often, so builds and testing stay on the laptop.

## The cycle

1. Implement a batch of changes on the development side.
2. Push the branch to GitHub.
3. On the laptop: pull (fast-forward only), then run `powershell -NoProfile -File scripts\run-test-batch.ps1 -ExpectCommit <sha>`. Use `-DryRun` to check the gate without running anything. The laptop tree must be clean; do not use `-AllowDirty` as a routine bypass.
4. Run the fixed emulator checklist and record every observation in one report (docs\observation-template.md), tied to the commit SHA and APK hash in the batch report.
5. Finish all independent scenarios first. A scenario that depends on a failed step is marked blocked, never retried against an old APK.
6. Back on the development side: fix the collected issues together, add a regression test for each, push, and repeat from step 3.

Full-pass rule (owner instruction, applies to every cycle): test everything in the batch first, then debug. Every cycle is a full-app pass over all implemented features, not only the fixes just made. All findings are collected before any fixing starts. Only a blocker that stops the remaining tests interrupts a pass. Do not add scenarios or fixes one at a time. Navigate inside the running app; restart it only for a startup or recovery test. After a fix batch, check that synthetic test artifacts (stored entry, registry entry, notification, alarm) are gone.

## What the batch command does

- Gate first: it stops before running anything unless HEAD matches `-ExpectCommit` and the working tree is clean (`-AllowDirty` overrides and the report says so). It changes nothing in the repo.
- Runs backend tests through `scripts\backend-tests.ps1`: credential variables are removed from the test process, it runs from an empty temp folder so `backend\.env` is never found, and the tests use dummy settings. The live backend and its settings are never touched.
- Builds the debug APK, then runs the Android unit tests, in their own child processes on the laptop.
- Installs the APK only if the build succeeded, with `adb install -r` (app data kept). It never uninstalls, clears data, or installs an older APK after a failed build.
- Writes `summary.json` and `batch-report.md` (per-stage exit code, duration, log path, APK sha256) to a folder outside the repo (default: `waypoint-batches` next to the repo).
- The report holds no environment variables and no secrets.

## Safety rules for every batch

- No real saved-data deletion, no calls to the delete route against real data, no live traffic calls, no manual changes to real alarms or calendar events.
- Test content is clearly synthetic (prefix `[WP-TEST]`).
- Secrets, `.env`, keystores and `keystore.properties` stay out of Git. Release builds fail closed without an HTTPS backend URL and a keystore file.
- Sync is fast-forward only on a feature branch. No force push, no destructive checkout, no discarding of local changes.
- No deploy, no paid hosting, no store publishing without an explicit go-ahead from the owner.

## Proof types (label every claim)

- Source: the code says it.
- Unit: an automated test passed (checks a decision or function, not platform behavior).
- Render: a screenshot of the UI state.
- Device: observed on the emulator or phone.

## Known limits (current)

- Unit failures and build failures are both collected; only the install is blocked by a failed build.
- The runner has had a syntax check, a dry run and a backend isolation self-check only. A full batch has not been run, so build timing and install behavior are unmeasured.
- Emulator tests run only on the laptop. Notification posting and the Maps action are covered by unit tests and are not device-verified yet.
- The first batch should record time per stage. Build caching and parallelism are tuned only after those numbers exist.
