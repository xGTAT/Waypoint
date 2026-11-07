# Emulator only: actual AlarmManager delivery with a reversible wall-clock shift.
$ErrorActionPreference='Stop'
Set-Location D:\Waypoint-bulk-test
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$serial='emulator-5554'
$auto=(& $adb -s $serial shell settings get global auto_time).Trim()
$zone=(& $adb -s $serial shell getprop persist.sys.timezone).Trim()
$autoZone=(& $adb -s $serial shell settings get global auto_time_zone).Trim()
@("auto_time=$auto","auto_time_zone=$autoZone","timezone=$zone",("host="+[DateTimeOffset]::Now.ToString('o'))) | Set-Content clock-baseline.txt
function Capture($tag) {
 & $adb -s $serial shell cmd statusbar expand-notifications
 Start-Sleep 2
 & $adb -s $serial shell screencap -p /data/local/tmp/clock-alarm.png
 & $adb -s $serial pull /data/local/tmp/clock-alarm.png "clock-$tag.png"
 & $adb -s $serial shell dumpsys notification --noredact | Out-File "clock-$tag-notifications.txt"
 & $adb -s $serial shell input keyevent 4
}
try {
 & $adb -s $serial shell settings put global auto_time 0
 foreach($step in @(@('2026-11-08T05:44:45+05:30','ready'),@('2026-11-08T05:54:45+05:30','leave'))) {
  $epoch=[DateTimeOffset]::Parse($step[0]).ToUnixTimeSeconds()
  & $adb -s $serial shell su 0 date -s "@$epoch"
  if($LASTEXITCODE -ne 0) { throw 'Emulator clock shift failed' }
  Start-Sleep 35
  Capture $step[1]
 }
} finally {
 $epoch=[DateTimeOffset]::Now.ToUnixTimeSeconds()
 & $adb -s $serial shell su 0 date -s "@$epoch"
 & $adb -s $serial shell settings put global auto_time $auto
 & $adb -s $serial shell settings put global auto_time_zone $autoZone
 & $adb -s $serial shell date | Set-Content clock-restored.txt
 & $adb -s $serial shell settings get global auto_time | Add-Content clock-restored.txt
 & $adb -s $serial shell settings get global auto_time_zone | Add-Content clock-restored.txt
 & $adb -s $serial shell getprop persist.sys.timezone | Add-Content clock-restored.txt
}
code clock-ready.png clock-leave.png
Get-Content clock-restored.txt
