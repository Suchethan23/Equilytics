# Separate terminal; no broker or DB credentials inherited by npm/Vite.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$names = @('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET','PGPASSWORD','EQ_PG_TEST_PASSWORD')
$old = @{}
foreach ($key in $names) { $old[$key] = [Environment]::GetEnvironmentVariable($key,'Process') }
Push-Location (Join-Path $root 'frontend')
try {
    foreach ($key in $names) { [Environment]::SetEnvironmentVariable($key,$null,'Process') }
    if (!(Test-Path 'node_modules')) { throw 'Frontend dependencies missing; run npm ci after reviewing the lockfile.' }
    & npm.cmd run dev -- --host 127.0.0.1
    if ($LASTEXITCODE -ne 0) { throw "Frontend exited with code $LASTEXITCODE" }
} finally {
    foreach ($key in $names) { [Environment]::SetEnvironmentVariable($key,$old[$key],'Process') }
    $old.Clear()
    Pop-Location
}
