# Windows PowerShell 5.1. No network calls. Dry run by default. Never place data in Git.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$File,
    [Parameter(Mandatory=$true)][ValidatePattern('^\d{4}-\d{2}-\d{2}$')][string]$SessionDate,
    [Parameter(Mandatory=$true)][string]$Mapping,
    [Parameter(Mandatory=$true)][string]$SourceReference,
    [Parameter(Mandatory=$true)][string]$AuthorizationReference,
    [Parameter(Mandatory=$true)][string]$FinalityReference,
    [Parameter(Mandatory=$true)][string]$ReviewerReference,
    [string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'),
    [string]$Psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe',
    [switch]$AllowPartial,
    [switch]$Apply
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI is required.' }
$root = Split-Path -Parent $PSScriptRoot
$java = Join-Path $JavaHome 'bin\java.exe'
if (!(Test-Path -LiteralPath $java -PathType Leaf) -or !(Test-Path -LiteralPath $Psql -PathType Leaf)) { throw 'Java 21 or psql not found.' }
$raw = (Resolve-Path -LiteralPath $File).ProviderPath
$mappingPath = (Resolve-Path -LiteralPath $Mapping).ProviderPath
# Prevent accidental import during live application use. This is not distributed coordination.
foreach ($port in @(8080,5173)) {
    if (@(Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue).Count -gt 0) { throw "Stop applications listening on port $port first." }
}
$workRoot = Join-Path $env:LOCALAPPDATA 'Equilytics\daily-batches'
New-Item -ItemType Directory -Path $workRoot -Force | Out-Null
$out = Join-Path $workRoot ($SessionDate + '-' + [Guid]::NewGuid().ToString('N'))
$javaArgs = @((Join-Path $PSScriptRoot 'tools\NseDailyFile.java'),'prepare',$raw,$SessionDate,$mappingPath,$out,$SourceReference,$AuthorizationReference,$FinalityReference,$ReviewerReference)
if ($AllowPartial) { $javaArgs += '--allow-partial' }
& $java @javaArgs
if ($LASTEXITCODE -ne 0) { throw 'Daily file preparation failed; no database writes performed.' }
Write-Host "Prepared batch: $out"
$preparedHashes = @{}
foreach ($name in @('manifest.csv','normalized.csv','mapping.csv','approval.csv','excluded.csv')) {
    $preparedHashes[$name] = (Get-FileHash -Algorithm SHA256 -LiteralPath (Join-Path $out $name)).Hash
}
# Only local trusted operators with independent source/rights/identity/calendar/finality evidence.
# The script cannot verify a license or the truth of an attestation.
if ($Apply) {
    $answer = Read-Host 'Type APPLY after verifying evidence, exclusions and database backup'
    if ($answer -cne 'APPLY') { throw 'Apply cancelled; no database writes performed.' }
}
foreach ($name in $preparedHashes.Keys) {
    if ((Get-FileHash -Algorithm SHA256 -LiteralPath (Join-Path $out $name)).Hash -ne $preparedHashes[$name]) { throw 'Prepared batch changed; start again.' }
}
# Refuse libpq overrides (service files, alternate connection, search path etc.).
$pgOverrides = @(Get-ChildItem Env: | Where-Object { $_.Name -match '^PG' })
if ($pgOverrides.Count -gt 0) { throw 'Remove existing PG* environment overrides before running this script.' }
$secretPath = Join-Path $env:LOCALAPPDATA 'Equilytics\secrets\DB_PASSWORD.enc'
$secret = ConvertTo-SecureString -String ((Get-Content -LiteralPath $secretPath -Raw).Trim()) -ErrorAction Stop
try {
    $env:PGPASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    if ([string]::IsNullOrWhiteSpace($env:PGPASSWORD)) { throw 'Empty database credential.' }
    $env:PGCLIENTENCODING = 'UTF8'
    $env:PGOPTIONS = '-c search_path=pg_temp,public'
    $applyValue = if ($Apply) { 'true' } else { 'false' }
    Push-Location -LiteralPath $out
    try {
        # -X ignores local psql startup scripts; -w never prompts for an alternative password.
        & $Psql -X -h localhost -p 5432 -U equilytics_user -d equilytics -w -v ON_ERROR_STOP=1 -v "apply=$applyValue" -f (Join-Path $PSScriptRoot 'ingest-prepared-daily-feed.sql')
        if ($LASTEXITCODE -ne 0) { throw 'Daily batch rejected. Inspect existing receipts if commit outcome is uncertain; never bypass a conflict.' }
    } finally { Pop-Location }
} finally {
    $secret.Dispose()
    Remove-Item Env:PGPASSWORD, Env:PGCLIENTENCODING, Env:PGOPTIONS -ErrorAction SilentlyContinue
    Remove-Variable secret -ErrorAction SilentlyContinue
}
