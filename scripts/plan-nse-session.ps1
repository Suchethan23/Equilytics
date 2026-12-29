# Windows PowerShell 5.1. Read-only database export and offline candidate matching.
[CmdletBinding()]
param(
    [Parameter(Mandatory=$true)][string]$File,
    [Parameter(Mandatory=$true)][string]$Master,
    [Parameter(Mandatory=$true)][ValidatePattern('^\d{4}-\d{2}-\d{2}$')][string]$SessionDate,
    [string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'),
    [string]$Psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe'
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI required.' }
$raw = (Resolve-Path -LiteralPath $File).ProviderPath
$ref = (Resolve-Path -LiteralPath $Master).ProviderPath
$java = Join-Path $JavaHome 'bin\java.exe'
$javac = Join-Path $JavaHome 'bin\javac.exe'
foreach ($exe in @($java,$javac,$Psql)) { if (!(Test-Path -LiteralPath $exe -PathType Leaf)) { throw 'Java 21 or psql missing.' } }
if (@(Get-ChildItem Env: | Where-Object { $_.Name -match '^PG' }).Count -gt 0) { throw 'Remove PG* overrides first.' }
$workRoot = Join-Path $env:LOCALAPPDATA 'Equilytics\reference-plans'
New-Item -ItemType Directory -Path $workRoot -Force | Out-Null
$out = Join-Path $workRoot ($SessionDate + '-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $out | Out-Null
$secret = ConvertTo-SecureString -String ((Get-Content -LiteralPath (Join-Path $env:LOCALAPPDATA 'Equilytics\secrets\DB_PASSWORD.enc') -Raw).Trim()) -ErrorAction Stop
try {
    $env:PGPASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    if ([string]::IsNullOrWhiteSpace($env:PGPASSWORD)) { throw 'Empty database credential.' }
    $env:PGCLIENTENCODING = 'UTF8'
    $env:PGOPTIONS = '-c search_path=pg_temp,public -c default_transaction_read_only=on'
    Push-Location -LiteralPath $out
    try {
        & $Psql -X -h localhost -p 5432 -U equilytics_user -d equilytics -w -v ON_ERROR_STOP=1 -f (Join-Path $PSScriptRoot 'export-nse-reference-candidates.sql')
        if ($LASTEXITCODE -ne 0) { throw 'Read-only export failed.' }
    } finally { Pop-Location }
} finally {
    $secret.Dispose()
    Remove-Item Env:PGPASSWORD,Env:PGCLIENTENCODING,Env:PGOPTIONS -ErrorAction SilentlyContinue
    Remove-Variable secret -ErrorAction SilentlyContinue
}
$classes = Join-Path ([IO.Path]::GetTempPath()) ('eq-ref-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $classes | Out-Null
try {
    & $javac --release 21 -d $classes (Join-Path $PSScriptRoot 'tools\NseDailyFile.java') (Join-Path $PSScriptRoot 'tools\NseReferencePlan.java') (Join-Path $PSScriptRoot 'tools\NseCalendarPlan.java')
    if ($LASTEXITCODE -ne 0) { throw 'Reference planner compilation failed.' }
    & $java -cp $classes NseReferencePlan plan $raw $SessionDate $ref (Join-Path $out 'db-candidates.csv') (Join-Path $out 'plan')
    if ($LASTEXITCODE -ne 0) { throw 'Reference planning failed.' }
    & $java -cp $classes NseCalendarPlan draft (Join-Path $out 'plan\calendar-draft.csv')
    if ($LASTEXITCODE -ne 0) { throw 'Calendar draft failed.' }
} finally { Remove-Item -LiteralPath $classes -Recurse -Force }
Write-Host "Review files: $(Join-Path $out 'plan')"
Write-Host 'No database writes. Do not treat candidate matches as approved identity evidence.'
