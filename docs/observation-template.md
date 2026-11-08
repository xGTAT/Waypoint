# Observation report

Batch folder: (path printed by run-test-batch.ps1)
Commit: (full SHA from the batch report)
APK sha256: (from the batch report)
Device / API level:
Backend: (local, TRAFFIC_ENABLED value, deployed revision if any)
Date:

One row per scenario. Record what happened before deciding what to fix.

| # | Scenario | Expected | Actual | Result (pass / fail / blocked) | Severity | Repro steps | Evidence (screenshot or log path) | Blocked because |
|---|---|---|---|---|---|---|---|---|

Rules
- Unit-test passes, render checks and device behavior are different kinds of proof. Label each row.
- A blocked row names the earlier failure it depends on. It is not a pass and not a fail.
- Finish every independent scenario before debugging. Group the fixes afterward and add a regression test for each.
