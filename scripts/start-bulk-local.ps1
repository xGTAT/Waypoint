param([string]$Stage='backend')
$repo='D:\Waypoint-bulk-test'
if($Stage -eq 'backend') {
 if(!(Test-Path "$repo\backend\.env")) { Copy-Item D:\Waypoint\backend\.env "$repo\backend\.env" }
 Set-Location "$repo\backend"
 $env:TOMTOM_MONTHLY_LIMIT='18000'
 & .\.venv\Scripts\python.exe -m uvicorn main:app --host 0.0.0.0 --port 8000 *> D:\bulk-server.log
}
if($Stage -eq 'signedbuild') {
 $source='D:\Waypoint\app'
 if(!(Test-Path "$source\keystore.properties")) { 'SIGNING_PROPERTIES_MISSING'; exit 1 }
 $lines=Get-Content "$source\keystore.properties"
 $target=@()
 foreach($line in $lines) {
  if($line -match '^storeFile\s*=\s*(.+)$') {
   $keypath=$Matches[1].Replace('\\','\')
   if(![IO.Path]::IsPathRooted($keypath)) { $keypath=Join-Path $source $keypath }
   if(!(Test-Path $keypath)) { 'SIGNING_KEY_MISSING'; exit 1 }
   $target+=('storeFile='+$keypath.Replace('\','/'))
  } else { $target+=$line }
 }
 $target | Set-Content "$repo\app\keystore.properties"
 Set-Location "$repo\app"
 & .\gradlew.bat :app:assembleDebug :app:testDebugUnitTest -PwaypointSignedDebug=true --no-daemon --console=plain *> D:\bulk-signed.log
 "EXIT=$LASTEXITCODE" | Add-Content D:\bulk-signed.log
}
