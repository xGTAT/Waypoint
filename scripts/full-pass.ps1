# full-pass.ps1 - one full Waypoint verification loop (real data, real prod, real emulator).
# Records PASS/FAIL per check in full_pass_results.txt; the agent reads it and files bugs in Notion.
param([switch]$SkipGradle)
$ErrorActionPreference = 'Continue'
$repo = 'D:\Waypoint'
$adb = 'C:\Users\Shravan\AppData\Local\Android\Sdk\platform-tools\adb.exe'
$dev = 'emulator-5554'
$logFile = Join-Path $repo 'full_pass_results.txt'
$results = New-Object System.Collections.Generic.List[string]
function Rec($name, $ok, $detail) {
    $line = ('{0} | {1} | {2}' -f ($(if ($ok) {'PASS'} else {'FAIL'}), $name, $detail))
    $script:results.Add($line); Write-Host $line
}
$hdr = '=== full-pass ' + (Get-Date -Format 'yyyy-MM-dd HH:mm:ss') + ' ==='
Write-Host $hdr
$hdr | Out-File -Encoding utf8 $logFile

# 1. Backend unit tests
Push-Location (Join-Path $repo 'backend')
$py = 'python'
if (Test-Path '.venv\Scripts\python.exe') { $py = '.venv\Scripts\python.exe' } elseif (Test-Path 'venv\Scripts\python.exe') { $py = 'venv\Scripts\python.exe' }
$out = & $py -m pytest -q 2>&1 | Select-Object -Last 3
Pop-Location
$summary = ($out | Select-String -Pattern 'passed|failed|error' | Select-Object -Last 1).ToString()
Rec 'backend pytest' ($summary -match 'passed' -and $summary -notmatch 'failed|error') $summary

# 2. Live prod checks (health, sync 200, plan call, next-event facts) - real account
$vout = & python (Join-Path $repo 'scripts\verify_prod_sync.py') 2>&1
$vout | ForEach-Object { Write-Host $_ }
$v = @{}
foreach ($l in $vout) { if ($l -match '^(\S+)\s+(\S+)(?:\s+(\S+)\s+(\S+))?') { $v[$Matches[1]] = $l } }
Rec 'prod health' ($vout -match 'HEALTH_STATUS 200') (($vout | Select-String 'HEALTH_STATUS').ToString())
Rec 'prod sync 200' ($vout -match 'SYNC_STATUS 200') (($vout | Select-String 'SYNC_STATUS').ToString())
$nextMin = [int]([regex]::Match(($vout -join ' '), 'NEXT_START_MIN (-?\d+)').Groups[1].Value)
$nextLoc = [int]([regex]::Match(($vout -join ' '), 'NEXT_LOCATED (\d+)').Groups[1].Value)
$planLine = ($vout | Select-String 'PLAN_STATUS').ToString()
if ($nextLoc -eq 1 -and $nextMin -ge 0) { Rec 'prod plan call' ($planLine -match 'PLAN_STATUS 200') $planLine } else { Rec 'prod plan call' $true "skipped: $planLine" }

# 3. Gradle build + unit tests + release APK
if (-not $SkipGradle) {
    Push-Location (Join-Path $repo 'app')
    $g = & .\gradlew.bat testDebugUnitTest assembleRelease -PwaypointReleaseUrl=https://waypoint-taupe-two.vercel.app --console=plain 2>&1 | Select-Object -Last 4
    Pop-Location
    Rec 'gradle tests+release' (($g -join ' ') -match 'BUILD SUCCESSFUL') (($g | Select-Object -First 2) -join ' ')
}

# 4. Install + launch on emulator
$inst = & $adb -s $dev install -r (Join-Path $repo 'app\app\build\outputs\apk\release\app-release.apk') 2>&1 | Select-Object -Last 1
Rec 'apk install' ("$inst" -match 'Success') "$inst"
& $adb -s $dev shell monkey -p com.waypoint.app -c android.intent.category.LAUNCHER 1 | Out-Null
Start-Sleep 14

function Dump-Ui($tag) {
    & $adb -s $dev shell uiautomator dump "/sdcard/fp_$tag.xml" | Out-Null
    $raw = (& $adb -s $dev shell cat "/sdcard/fp_$tag.xml") -join ''
    return $raw
}
function Tap-Node($raw, $desc) {
    $m = [regex]::Match($raw, 'content-desc="' + [regex]::Escape($desc) + '"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
    if (-not $m.Success) { $m = [regex]::Match($raw, 'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*content-desc="' + [regex]::Escape($desc) + '"') }
    if ($m.Success) {
        $x = [int](([int]$m.Groups[1].Value + [int]$m.Groups[3].Value) / 2)
        $y = [int](([int]$m.Groups[2].Value + [int]$m.Groups[4].Value) / 2)
        & $adb -s $dev shell input tap $x $y
        return $true
    }
    return $false
}
function ErrCount($raw) {
    $n = 0
    foreach ($p in @('Calendar sync failed','Sync failed','Reconnect Google','Couldn''t load','couldn''t load')) { $n += [regex]::Matches($raw, [regex]::Escape($p)).Count }
    return $n
}

# 5. Today: error scan + pill vs traffic-window expectation + sync button
$ui = Dump-Ui 'today1'
Rec 'today no errors' ((ErrCount $ui) -eq 0) ('errors=' + (ErrCount $ui))
$pill = $raw = $ui
$pillPresent = ($ui.Contains('Leave at') -or $ui.Contains('Was '))
if ($nextMin -ge 0) {
    $expectPill = ($nextLoc -eq 1 -and $nextMin -le 180)
    Rec 'traffic tweak window' ($pillPresent -eq $expectPill) ("nextStartMin=$nextMin located=$nextLoc pill=$pillPresent expect=$expectPill")
} else {
    Rec 'traffic tweak window' (-not $pillPresent) "no upcoming events; pill=$pillPresent"
}
$tapped = Tap-Node $ui 'Sync calendar'
if ($tapped) {
    Start-Sleep 20
    $ui = Dump-Ui 'today2'
    Rec 'today sync button' ((ErrCount $ui) -eq 0) ('errors=' + (ErrCount $ui))
} else { Rec 'today sync button' $false 'Sync calendar node not found on Today' }

# 6. Week: sync button
$navTapped = Tap-Node $ui 'Week'
if (-not $navTapped) { & $adb -s $dev shell input tap 540 2274 }
Start-Sleep 6
$ui = Dump-Ui 'week1'
$tapped = Tap-Node $ui 'Sync calendar'
if ($tapped) {
    Start-Sleep 20
    $ui = Dump-Ui 'week2'
    Rec 'week sync button' ((ErrCount $ui) -eq 0) ('errors=' + (ErrCount $ui))
} else { Rec 'week sync button' $false 'Sync calendar node not found on Week' }

# 7. ANR scan
$anr = & $adb -s $dev logcat -d | Select-String -Pattern 'ANR in com.waypoint.app|Application Not Responding'
Rec 'ANR scan' ($anr.Count -eq 0) ('anr_lines=' + $anr.Count)

# 8. Missed-alert signal: alarms scheduled for the package
$alarms = & $adb -s $dev shell dumpsys alarm | Select-String -Pattern 'com.waypoint.app'
Rec 'alarms scheduled' ($alarms.Count -gt 0) ('alarm_lines=' + $alarms.Count)

$results | Out-File -Append -Encoding utf8 $logFile
$fails = ($results | Select-String '^\bFAIL\b').Count
Write-Host ("=== LOOP RESULT: {0} checks, {1} failed ===" -f $results.Count, $fails)
("=== LOOP RESULT: {0} checks, {1} failed ===" -f $results.Count, $fails) | Out-File -Append -Encoding utf8 $logFile
