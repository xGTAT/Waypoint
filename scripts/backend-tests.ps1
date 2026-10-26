<#
Runs the backend tests with no access to live credentials:
- sensitive environment variables are removed from this process before Python starts,
- the working directory is an empty temp folder, so the backend's relative ".env" is never found,
- tests use the dummy settings from tests\conftest.py.
Read-only with respect to the repo and every real service. Exit code is pytest's.
#>
param([string]$Repo = (Split-Path $PSScriptRoot -Parent), [switch]$SelfCheck)
$pattern = 'SUPABASE|TOMTOM|GOOGLE|ENCRYPTION|TRAFFIC|DATABASE|JWT|SECRET|TOKEN|PASSWORD|API_KEY|_KEY$|SAVED_DATA'
$removed = 0
Get-ChildItem Env: | Where-Object { $_.Name -match $pattern } | ForEach-Object { Remove-Item -LiteralPath ("Env:" + $_.Name); $removed++ }
$tmp = Join-Path ([IO.Path]::GetTempPath()) ('wp-backend-tests-' + [guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $tmp | Out-Null
Set-Location $tmp
$py = Join-Path $Repo 'backend\.venv\Scripts\python.exe'
$be = Join-Path $Repo 'backend'
if ($SelfCheck) {
  "removed_env_vars=$removed"
  & $py -c "import os; print('SUPABASE_URL set:', 'SUPABASE_URL' in os.environ); print('.env visible from cwd:', os.path.exists('.env'))"
  exit 0
}
& $py -m pytest -q -c (Join-Path $be 'pytest.ini') --rootdir $be (Join-Path $be 'tests')
$code = $LASTEXITCODE
Set-Location $Repo
Remove-Item -Recurse -Force $tmp -ErrorAction SilentlyContinue
exit $code
