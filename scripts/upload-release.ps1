$ErrorActionPreference='Stop'
$apk='D:\Waypoint-bulk-test\app\app\build\outputs\apk\release\app-release.apk'
$sha=(Get-FileHash $apk -Algorithm SHA1).Hash.ToLower()
$size=(Get-Item $apk).Length
$secret=Read-Host 'Vercel upload token' -AsSecureString
$bstr=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
try {
 $token=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
 $headers=@{Authorization="Bearer $token";'x-vercel-digest'=$sha;'x-vercel-size'="$size";'x-vercel-filename'='waypoint-release.apk'}
 Invoke-RestMethod -Uri 'https://api.vercel.com/v2/files?teamId=team_Pb0qAW6v0n6nn6rgTKyVVX3F' -Method Post -Headers $headers -ContentType 'application/octet-stream' -InFile $apk | ConvertTo-Json -Depth 4 | Out-File D:\requested-upload-result.json
 Write-Output 'UPLOAD_FINISHED'
 Get-FileHash $apk -Algorithm SHA1
 Get-FileHash $apk -Algorithm SHA256
 Write-Output "APK_SIZE=$size"
} finally {
 [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
 Remove-Variable token,secret,bstr -ErrorAction SilentlyContinue
}
