param([string]$Stage='status')
$repo='D:\Waypoint-bulk-test'
if($Stage -eq 'status') {
 Get-Content 'D:\bulk-build.log' -Tail 10 -ErrorAction SilentlyContinue
 Get-Content 'D:\bulk-unit.log' -Tail 10 -ErrorAction SilentlyContinue
 Get-Content 'D:\bulk-backend.log' -Tail 10 -ErrorAction SilentlyContinue
 exit
}
Copy-Item "$repo\docs\build-notes\bugs.txt" "$repo\waypoint-bulk-bugs.txt" -Force
Set-Location "$repo\app"
if($Stage -eq 'build') {
 & .\gradlew.bat :app:assembleDebug --no-daemon --console=plain *> D:\bulk-build.log
 "BUILD_EXIT=$LASTEXITCODE" | Add-Content D:\bulk-build.log
 & .\gradlew.bat :app:testDebugUnitTest --no-daemon --console=plain *> D:\bulk-unit.log
 "UNIT_EXIT=$LASTEXITCODE" | Add-Content D:\bulk-unit.log
}
if($Stage -eq 'backend') {
 & "$repo\backend\.venv\Scripts\python.exe" -m pip install tzdata *> D:\bulk-tzdata.log
 Set-Location $repo
 & powershell -NoProfile -File scripts\backend-tests.ps1 -Repo $repo *> D:\bulk-backend.log
 "BACKEND_EXIT=$LASTEXITCODE" | Add-Content D:\bulk-backend.log
}
