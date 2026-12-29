# Local operator only. Dry-run by default. Explicit evidence and reviewed file hash required.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][ValidateSet('Reference','Calendar')][string]$Kind,
    [Parameter(Mandatory=$true)][string]$File,
    [Parameter(Mandatory=$true)][ValidatePattern('^[a-fA-F0-9]{64}$')][string]$ReviewedSha256,
    [string]$IdentityEvidence,
    [string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'),
    [string]$Psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe',
    [switch]$Apply
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI required.' }
if ($Kind -eq 'Reference' -and [string]::IsNullOrWhiteSpace($IdentityEvidence)) { throw 'Actual dated listing and provider identity evidence required.' }
foreach ($port in @(8080,5173)) {
    if (@(Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue).Count -gt 0) { throw "Stop applications on port $port first." }
}
if (@(Get-ChildItem Env: | Where-Object { $_.Name -match '^PG' }).Count -gt 0) { throw 'Remove PG* overrides first.' }
$inputFile = (Resolve-Path -LiteralPath $File).ProviderPath
$java = Join-Path $JavaHome 'bin\java.exe'; $javac = Join-Path $JavaHome 'bin\javac.exe'
foreach ($exe in @($java,$javac,$Psql)) { if (!(Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'Java 21 or psql missing.' } }
$workRoot = Join-Path $env:LOCALAPPDATA 'Equilytics\reviewed-imports'
New-Item -ItemType Directory -Path $workRoot -Force | Out-Null
$out = Join-Path $workRoot ([Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $out | Out-Null
$classes = Join-Path ([IO.Path]::GetTempPath()) ('eq-reviewed-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
try {
    & $javac --release 21 -d $classes (Join-Path $PSScriptRoot 'tools\NseDailyFile.java') (Join-Path $PSScriptRoot 'tools\NseReferencePlan.java') (Join-Path $PSScriptRoot 'tools\NseCalendarPlan.java')
    if ($LASTEXITCODE -ne 0) { throw 'Tool compilation failed.' }
    $name = if ($Kind -eq 'Reference') { 'candidates.csv' } else { 'reviewed-calendar.csv' }
    $copy = Join-Path $out $name
    Copy-Item -LiteralPath $inputFile -Destination $copy
    if ((Get-FileHash -LiteralPath $copy -Algorithm SHA256).Hash -ne $ReviewedSha256) { throw 'Reviewed file hash mismatch.' }
    if ($Kind -eq 'Reference') {
        & $java -cp $classes NseReferencePlan approve $copy $ReviewedSha256 $IdentityEvidence (Join-Path $out 'reviewed-mapping.csv')
        $sql = 'enrich-reviewed-nse.sql'
    } else {
        & $java -cp $classes NseCalendarPlan validate $copy
        $sql = 'import-reviewed-calendar-file.sql'
    }
    if ($LASTEXITCODE -ne 0) { throw 'Review validation failed.' }
} finally { Remove-Item -LiteralPath $classes -Recurse -Force }
$hashes = @{}
foreach ($f in (Get-ChildItem -LiteralPath $out -File)) { $hashes[$f.Name] = (Get-FileHash -LiteralPath $f.FullName -Algorithm SHA256).Hash }
if ($Apply) {
    if ((Read-Host 'Type APPLY only after verifying all source evidence, permissions, backup and successful dry run') -cne 'APPLY') { throw 'Cancelled.' }
}
foreach ($n in $hashes.Keys) { if ((Get-FileHash -LiteralPath (Join-Path $out $n) -Algorithm SHA256).Hash -ne $hashes[$n]) { throw 'Prepared file changed.' } }
$secret = ConvertTo-SecureString -String ((Get-Content -LiteralPath (Join-Path $env:LOCALAPPDATA 'Equilytics\secrets\DB_PASSWORD.enc') -Raw).Trim()) -ErrorAction Stop
try {
    $env:PGPASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    if ([string]::IsNullOrWhiteSpace($env:PGPASSWORD)) { throw 'Empty database credential.' }
    $env:PGCLIENTENCODING = 'UTF8'; $env:PGOPTIONS = '-c search_path=pg_temp,public'
    $applyValue = if ($Apply) { 'true' } else { 'false' }
    Push-Location -LiteralPath $out
    try {
        & $Psql -X -h localhost -p 5432 -U equilytics_user -d equilytics -w -v ON_ERROR_STOP=1 -v "apply=$applyValue" -f (Join-Path $PSScriptRoot $sql)
        if ($LASTEXITCODE -ne 0) { throw 'Reviewed import rejected; inspect database if commit outcome is uncertain.' }
    } finally { Pop-Location }
} finally {
    $secret.Dispose(); Remove-Item Env:PGPASSWORD,Env:PGCLIENTENCODING,Env:PGOPTIONS -ErrorAction SilentlyContinue
    Remove-Variable secret -ErrorAction SilentlyContinue
}
Write-Host "Reviewed input files: $out"
Write-Host 'If reference enrichment was committed, regenerate the read-only plan before any later enrichment.'
