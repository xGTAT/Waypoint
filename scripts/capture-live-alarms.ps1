# Observe the actual scheduled Metro test notifications. Never inject broadcasts or alter clocks.
$ErrorActionPreference='Stop'
$root='D:\Waypoint-bulk-test'
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
Set-Location $root
foreach($check in @(@('2026-11-08T05:45:15','ready'),@('2026-11-08T05:55:15','leave'))) {
 $target=[datetime]::Parse($check[0])
 while((Get-Date) -lt $target) { Start-Sleep -Seconds ([math]::Min(60,[math]::Max(1,($target-(Get-Date)).TotalSeconds))) }
 $tag=$check[1]
 Get-Date -Format o | Out-File "alarm-$tag-time.txt"
 & $adb shell dumpsys notification --noredact | Out-File "alarm-$tag-notifications.txt"
 & $adb shell cmd statusbar expand-notifications
 Start-Sleep 2
 & $adb shell screencap -p /data/local/tmp/live-alarm.png
 & $adb pull /data/local/tmp/live-alarm.png "alarm-$tag.png"
 & $adb shell input keyevent 4
}
