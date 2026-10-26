<#
Waypoint test batch runner (runs on the laptop). Builds, runs automated suites, installs only after a
successful build, and records results. It never debugs, never uninstalls or clears app data, never calls
delete routes, never touches the live backend or its settings, and the backend tests run without
live credentials (see scripts\backend-tests.ps1).

Usage (from the repo root, clean tree):
  powershell -NoProfile -File scripts\run-test-batch.ps1 -ExpectCommit <sha>
  powershell -NoProfile -File scripts\run-test-batch.ps1 -DryRun        # gate + plan only, runs nothing
Optional: -Device emulator-5554  -OutRoot <folder outside the repo>  -SkipInstall
-AllowDirty exists for investigation only; the report records the tree as dirty.
#>
param(
  [string]$Device = 'emulator-5554',
  [string]$OutRoot = (Join-Path (Split-Path (Get-Location).Path -Parent) 'waypoint-batches'),
  [switch]$SkipInstall,
  [string]$ExpectCommit = '',
  [switch]$AllowDirty,
  [switch]$DryRun
)
$ErrorActionPreference = 'Continue'
$repo = (Get-Location).Path
if (-not (Test-Path (Join-Path $repo 'app\gradlew.bat'))) { throw "Run from the repo root (app\gradlew.bat not found)." }

# 1. Source state (recorded, never changed)
$branch = (git -C $repo branch --show-current)
$commit = (git -C $repo rev-parse HEAD)
$dirty = @(git -C $repo status --short).Count
"branch=$branch commit=$commit dirty_files=$dirty"

# Gate: the batch must run on the commit the observations will be tied to, on a clean tree.
$gateErrors = @()
if (-not $ExpectCommit) { if (-not $DryRun) { $gateErrors += 'ExpectCommit is required (the commit these observations belong to)' } }
elseif (-not $commit.StartsWith($ExpectCommit, [StringComparison]::OrdinalIgnoreCase)) { $gateErrors += "HEAD $commit does not match ExpectCommit $ExpectCommit" }
if ($dirty -gt 0 -and -not $AllowDirty) { $gateErrors += "working tree has $dirty uncommitted change(s); commit or stash them first" }
if ($gateErrors.Count -gt 0) { $gateErrors | ForEach-Object { "GATE: $_" }; if (-not $DryRun) { "Batch not started."; exit 2 } }
if ($DryRun) { "DRY RUN: would run backend-pytest, android-build, android-unit, then adb-install only if android-build exits 0. Nothing executed."; exit 0 }

$stamp = Get-Date -Format 'yyyyMMdd-HHmmss'
$out = Join-Path $OutRoot $stamp
New-Item -ItemType Directory -Force -Path $out | Out-Null
$stages = @()

# Runs one stage as a child process with its own stdout/stderr logs; returns the exit code.
function Run-Stage([string]$name, [string]$file, [string[]]$arguments, [string]$workdir) {
  $log = Join-Path $out ($name + '.log')
  $sw = [Diagnostics.Stopwatch]::StartNew()
  $p = Start-Process -FilePath $file -ArgumentList $arguments -WorkingDirectory $workdir -NoNewWindow -Wait -PassThru `
        -RedirectStandardOutput $log -RedirectStandardError ($log + '.err')
  $sw.Stop()
  $code = $p.ExitCode
  $script:stages += [pscustomobject]@{ stage = $name; exit = $code; seconds = [math]::Round($sw.Elapsed.TotalSeconds, 1); log = $log }
  ("{0,-16} exit={1} {2}s" -f $name, $code, [math]::Round($sw.Elapsed.TotalSeconds, 1)) | Out-Host
  return $code
}

# 2. Backend tests: credential variables removed, temp working directory (backend\.env never read), dummy settings.
$ps = (Get-Command powershell).Source
$null = Run-Stage 'backend-pytest' $ps @('-NoProfile', '-File', (Join-Path $repo 'scripts\backend-tests.ps1'), '-Repo', $repo) $repo

# 3. Gradle build and unit tests (laptop). Each suite runs even if an earlier one failed.
$gw = Join-Path $repo 'app\gradlew.bat'
$build = Run-Stage 'android-build' $gw @(':app:assembleDebug', '--console=plain') (Join-Path $repo 'app')
$null = Run-Stage 'android-unit' $gw @(':app:cleanTestDebugUnitTest', ':app:testDebugUnitTest', '--console=plain') (Join-Path $repo 'app')

# 4. Install only when the build succeeded. Data is kept (-r). No uninstall, no pm clear.
$apk = Join-Path $repo 'app\app\build\outputs\apk\debug\app-debug.apk'
$apkHash = $null
$installNote = 'not attempted'
if ($build -ne 0) { $installNote = 'blocked: build failed (old APK not installed)' }
elseif ($SkipInstall) { $installNote = 'skipped by flag' }
elseif (-not (Test-Path $apk)) { $installNote = 'blocked: APK missing' }
else {
  $apkHash = (Get-FileHash $apk -Algorithm SHA256).Hash
  $adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
  $state = (& $adb -s $Device get-state 2>&1)
  if ("$state" -ne 'device') { $installNote = "blocked: device $Device state '$state'" }
  else {
    $code = Run-Stage 'adb-install' $adb @('-s', $Device, 'install', '-r', $apk) $repo
    $installNote = if ($code -eq 0) { 'installed with data retained' } else { "install failed (exit $code)" }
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
$md += ""; $md += "Next: run the fixed emulator checklist in docs\WORKFLOW.md and record each result in an observation file (docs\observation-template.md). Do not fix anything until the whole batch is recorded."
$md | Set-Content (Join-Path $out 'batch-report.md') -Encoding UTF8
"Report: $out"
