param([string]$Stage='ui',[int]$X=0,[int]$Y=0,[string]$Tag='current')
Set-Location D:\Waypoint-bulk-test
$adb="$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
if($Stage -eq 'text') {
 & $adb shell uiautomator dump /data/local/tmp/bulk.xml | Out-Null
 [xml]$tree=(& $adb shell cat /data/local/tmp/bulk.xml) -join ''
 $nodes=@($tree.SelectNodes('//node') | Where-Object { $_.text -eq $Tag -or $_.'content-desc' -eq $Tag })
 if($nodes.Count -ne 1) { throw ('Expected one actual UI target, got '+$nodes.Count) }
 $b=[regex]::Matches($nodes[0].bounds,'\d+') | ForEach-Object { [int]$_.Value }
 & $adb shell input tap ([int](($b[0]+$b[2])/2)) ([int](($b[1]+$b[3])/2))
 Start-Sleep 1
}
if($Stage -eq 'tap') { & $adb shell input tap $X $Y }
if($Stage -eq 'capture') {
 & $adb shell screencap -p /data/local/tmp/bulk.png
 & $adb pull /data/local/tmp/bulk.png "bulk-$Tag.png"
 code "bulk-$Tag.png"
 exit
}
& $adb shell uiautomator dump /data/local/tmp/bulk.xml | Out-Null
[xml]$ui=(& $adb shell cat /data/local/tmp/bulk.xml) -join ''
$ui.SelectNodes('//node') | Where-Object { $_.text -or $_.'content-desc' } | ForEach-Object { $_.text+' | '+$_.'content-desc'+' | '+$_.bounds }

Write-Host ("DONE:"+$Tag)
