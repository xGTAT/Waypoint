$ErrorActionPreference='Continue'
Set-Location D:\Waypoint-bulk-test
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
$log='D:\requested-bulk-build.log'
'=== BULK requested changes '+(Get-Date) | Out-File waypoint-bulk-bugs.txt -Append
& $adb devices -l | Out-File waypoint-bulk-bugs.txt -Append
Set-Location app
& .\gradlew.bat --no-daemon --continue --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease -PwaypointSignedDebug=true -PwaypointDebugUrl=https://waypoint-taupe-two.vercel.app -PwaypointReleaseUrl=https://waypoint-taupe-two.vercel.app *> $log
"COMPILE_EXIT=$LASTEXITCODE" | Add-Content $log
Set-Location ..
Get-Content $log -Tail 12
if(Select-String $log -Pattern '^COMPILE_EXIT=0$' -Quiet) {
 & $adb -s emulator-5554 install -r app\app\build\outputs\apk\debug\app-debug.apk 2>&1 | Tee-Object -FilePath waypoint-bulk-bugs.txt -Append
 & $adb -s emulator-5554 install -r app\app\build\outputs\apk\androidTest\debug\app-debug-androidTest.apk 2>&1 | Tee-Object -FilePath waypoint-bulk-bugs.txt -Append
 & $adb -s emulator-5554 shell pm revoke com.waypoint.app android.permission.ACCESS_FINE_LOCATION 2>&1 | Out-Null
 & $adb -s emulator-5554 shell pm revoke com.waypoint.app android.permission.ACCESS_COARSE_LOCATION 2>&1 | Out-Null
 & $adb -s emulator-5554 shell pm clear-permission-flags com.waypoint.app android.permission.ACCESS_FINE_LOCATION user-set user-fixed | Out-Null
 & $adb -s emulator-5554 shell pm clear-permission-flags com.waypoint.app android.permission.ACCESS_COARSE_LOCATION user-set user-fixed | Out-Null
 & $adb -s emulator-5554 shell am instrument -w -e class com.waypoint.app.RequestedChangesTest com.waypoint.app.test/androidx.test.runner.AndroidJUnitRunner 2>&1 | Tee-Object -FilePath D:\requested-emulator-pass.log
 Get-Content D:\requested-emulator-pass.log | Add-Content waypoint-bulk-bugs.txt
 & $adb -s emulator-5554 logcat -d -t 3000 AndroidRuntime:E '*:S' 2>&1 | Out-File D:\requested-crashes.log
}
'BULK_PASS_COMPLETE '+(Get-Date) | Add-Content waypoint-bulk-bugs.txt
