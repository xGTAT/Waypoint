# Waypoint development workflow

Status: agreed with the owner on 2026-10-27. The runner script and templates are in this repo; nothing here has been run yet on a real batch, so no timing or success claim is made.

## Where work runs

- Coding, plus basic Gradle build and unit-test pass/fail checks, run on the development side (not the laptop).
- Actual app workflows on the emulator run on the owner's laptop.
- Reason: running the whole workflow on one machine crashed the build box too often, so the heavy build work and the emulator are kept apart.
- Status: whether the Android toolchain works on the development side is being checked and is not recorded as working here yet. Until it passes, `run-test-batch.ps1` still builds on the laptop so a batch is never left without a build.

## The cycle

1. Implement a complete batch of changes in one pass.
2. Run the checks that actually work where the code is written (compile and unit tests). Do not claim a check that has not run.
3. Sync through GitHub (fast-forward only) to the laptop that has the Android SDK, emulator and local backend.
4. On the laptop, commit or stash first, then run one batch command: `powershell -NoProfile -File scripts\run-test-batch.ps1 -ExpectCommit <sha>`. Use `-DryRun` to check the gate without running anything.
5. Run the fixed emulator checklist and record every observation in one report (docs\observation-template.md), tied to the commit SHA and APK hash from the batch report.
6. Finish all independent scenarios first. Scenarios that depend on a failed step are marked blocked, not retried against an old APK.
7. Fix the collected issues together, add a regression test for each, then repeat from step 1.

## What the batch command does

- Gate first: it stops before running anything unless HEAD matches `-ExpectCommit` and the working tree is clean (`-AllowDirty` overrides and the report says so). It changes nothing in the repo.
- Runs backend tests in a child process with `TRAFFIC_ENABLED` cleared for that child only. The live backend and its settings are never touched.
- Builds the debug APK, then runs the Android unit tests, in their own child processes.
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

- Backend tests that call `Settings()` without `_env_file=None` can still read `backend\.env` from disk. The runner clears the credential variables in the child, but it does not hide that file, so treat backend test isolation from live credentials as partial until those tests are checked.
- Unit failures and build failures are both collected; only the install is blocked by a failed build.
- The runner has had a syntax check and a dry run only (see the status line below once recorded), not a full batch.

- Gradle checks on the development side: not yet verified (see Where work runs). Emulator tests run only on the laptop.
- The first batch should record time per stage. Build caching and parallelism are tuned only after those numbers exist.
- Notification posting and the Maps action are covered by unit tests and are not device-verified yet.
