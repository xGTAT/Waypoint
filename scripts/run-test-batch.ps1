<#
Waypoint test batch runner (laptop). Builds, runs automated suites, installs only after a
successful build, and records results. It never debugs, never uninstalls or clears app data,
never calls delete routes, never touches the live backend or its settings.

Usage (from the repo root):  powershell -NoProfile -File scripts\run-test-batch.ps1
Optional: -Device emulator-5554  -OutRoot D:\waypoint-batches  -SkipInstall
#>
param(
  [string]$Device = 'emulator-5554',
  [string]$OutRoot = (Join-Path (Split-Path (Get-Location).Path -Parent) 'waypoint-batches'),
  [switch]$SkipInstall,
  [string]$ExpectCommit = '',   # required unless -DryRun: full or short SHA the batch must run on
  [switch]$AllowDirty,          # default: a dirty tree stops the batch before anything runs
  [switch]$DryRun               # gate checks and the stage plan only; runs nothing
)
$ErrorActionPreference = 'Continue'
$repo = (Get-Location).Path
if (-not (Test-Path (Join-Path $repo 'app\gradlew.bat'))) { throw "Run from the repo root (app\gradlew.bat not found)." }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$out = Join-Path $OutRoot $stamp
New-Item -ItemType Directory -Force -Path $out | Out-Null
$stages = @()

function Run-Stage([string]$name, [string]$workdir, [string]$cmdline) {
  $log = Join-Path $out ($name + '.log')
  $sw = [Diagnostics.Stopwatch]::StartNew()
  Push-Location $workdir
  # Each stage runs in its own cmd.exe child, so env changes below never leak to the live shell or backend.
  cmd /c "$cmdline > `"$log`" 2>&1"
  $code = $LASTEXITCODE
  Pop-Location
  $sw.Stop()
  $script:stages += [pscustomobject]@{ stage = $name; exit = $code; seconds = [math]::Round($sw.Elapsed.TotalSeconds, 1); log = $log }
  "{0,-18} exit={1} {2}s" -f $name, $code, [math]::Round($sw.Elapsed.TotalSeconds, 1)
  return $code
}

# 1. Source state (recorded, not changed)
$branch = (git -C $repo branch --show-current)
$commit = (git -C $repo rev-parse HEAD)
$dirty = @(git -C $repo status --short).Count
"branch=$branch commit=$commit dirty_files=$dirty"

# Gate: the batch must run on the commit the observations will be tied to, on a clean tree.
$gateErrors = @()
if (-not $ExpectCommit) { if (-not $DryRun) { $gateErrors += 'ExpectCommit is required (the commit these observations belong to)' } }
elseif (-not $commit.StartsWith($ExpectCommit, [StringComparison]::OrdinalIgnoreCase)) { $gateErrors += "HEAD $commit does not match ExpectCommit $ExpectCommit" }
if ($dirty -gt 0 -and -not $AllowDirty) { $gateErrors += "working tree has $dirty uncommitted change(s); commit them or pass -AllowDirty (then the report says dirty)" }
if ($gateErrors.Count -gt 0) { $gateErrors | ForEach-Object { "GATE: $_" }; if (-not $DryRun) { "Batch not started."; exit 2 } }
if ($DryRun) { "DRY RUN: would run backend-pytest, android-build, android-unit, then adb-install only if android-build exits 0. Nothing executed."; exit 0 }

# 2. Backend tests. Traffic flag and service credentials are cleared for this child only (the test setup
#    then supplies dummy values), so the default-flag test is honest and no test uses live credentials.
$py = Join-Path $repo 'backend\.venv\Scripts\python.exe'
$be = Run-Stage 'backend-pytest' (Join-Path $repo 'backend') "set TRAFFIC_ENABLED=&& set SUPABASE_URL=&& set SUPABASE_ANON_KEY=&& set SUPABASE_SERVICE_ROLE_KEY=&& set TOMTOM_API_KEY=&& `"$py`" -m pytest -q"

# 3. Android build, then unit tests (tests run even if an earlier suite failed)
$gw = Join-Path $repo 'app\gradlew.bat'
$build = Run-Stage 'android-build' (Join-Path $repo 'app') "`"$gw`" :app:assembleDebug --console=plain"
$null = Run-Stage 'android-unit' (Join-Path $repo 'app') "`"$gw`" :app:testDebugUnitTest --console=plain"

# 4. Install only when the build succeeded. Data is kept (-r). No uninstall, no pm clear.
$apk = Join-Path $repo 'app\app\build\outputs\apk\debug\app-debug.apk'
$apkHash = $null
$installNote = 'not attempted'
if ($build -ne 0) {
  $installNote = 'blocked: build failed (old APK not installed)'
} elseif ($SkipInstall) {
  $installNote = 'skipped by flag'
} elseif (-not (Test-Path $apk)) {
  $installNote = 'blocked: APK missing'
} else {
  $apkHash = (Get-FileHash $apk -Algorithm SHA256).Hash
  $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
  $state = (& $adb -s $Device get-state 2>&1)
  if ("$state" -ne 'device') { $installNote = "blocked: device $Device state '$state'" }
  else {
    $null = Run-Stage 'adb-install' $repo "`"$adb`" -s $Device install -r `"$apk`""
    $installNote = 'installed with data retained'
  }
}

# 5. Summary. Contains no environment variables and no secrets.
$summary = [pscustomobject]@{
  when = (Get-Date).ToString('s'); branch = $branch; commit = $commit; dirty_files = $dirty
  apk_sha256 = $apkHash; install = $installNote; device = $Device; stages = $stages
}
$summary | ConvertTo-Json -Depth 4 | Set-Content (Join-Path $out 'summary.json') -Encoding UTF8
$md = @("# Batch $stamp", "", "Branch: $branch", "Commit: $commit", "Dirty files: $dirty", "APK sha256: $apkHash", "Install: $installNote", "", "| Stage | Exit | Seconds | Log |", "|---|---|---|---|")
foreach ($s in $stages) { $md += "| $($s.stage) | $($s.exit) | $($s.seconds) | $($s.log) |" }
$md += ""; $md += "Next: run the fixed emulator checklist in docs\WORKFLOW.md, record each result in an observation file (docs\observation-template.md). Do not fix anything until the whole batch is recorded."
$md | Set-Content (Join-Path $out 'batch-report.md') -Encoding UTF8
"Report: $out"
