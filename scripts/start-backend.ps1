# Run with Windows PowerShell 5.1. ReadOnly is the safe default. No market-wide mode.
[CmdletBinding()]
param(
    [ValidateSet('ReadOnly','History','InstrumentRefresh')][string]$Mode = 'ReadOnly',
    [string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'),
    [string]$Psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe',
    [ValidateRange(1,100)][int]$HistoryBudget = 100,
    [switch]$CheckOnly
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI is required.' }
$root = Split-Path -Parent $PSScriptRoot
$dir = Join-Path $env:LOCALAPPDATA 'Equilytics\secrets'
$allSecrets = @('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET')
$required = @('DB_PASSWORD')
if ($Mode -ne 'ReadOnly') { $required = $allSecrets }
# Refuse known Spring overrides rather than silently start with unexpected configuration.
$overrides = @(Get-ChildItem Env: | Where-Object { $_.Name -match '^(SPRING_(DATASOURCE|FLYWAY|PROFILES|CONFIG|APPLICATION_JSON)|SMARTAPI_|EQUILYTICS_ENGINE_|SERVER_)' })
if ($overrides.Count -gt 0) { throw ('Review/remove configuration overrides first: ' + (($overrides | Select-Object -ExpandProperty Name) -join ', ')) }
$names = $allSecrets + @('JAVA_HOME','Path','DB_URL','DB_USERNAME','PGPASSWORD','ANGEL_ENABLED','MARKET_ENGINE_ENABLED','MARKET_DAILY_ENABLED','MARKET_MASTER_ENABLED','MARKET_MASTER_REMOTE_ENABLED','MARKET_EXCHANGES','MARKET_HISTORY_REQUEST_BUDGET')
$old = @{}
foreach ($key in $names) { $old[$key] = [Environment]::GetEnvironmentVariable($key,'Process') }
Push-Location $root
try {
    foreach ($key in $allSecrets) { [Environment]::SetEnvironmentVariable($key,$null,'Process') }
    foreach ($key in $required) {
        $file = Join-Path $dir "$key.enc"
        if (-not (Test-Path -LiteralPath $file -PathType Leaf)) { throw "Missing encrypted credential: $key. Run setup-secrets.ps1." }
        $secret = ConvertTo-SecureString -String ((Get-Content -LiteralPath $file -Raw -ErrorAction Stop).Trim()) -ErrorAction Stop
        try {
            $value = [System.Net.NetworkCredential]::new('', $secret).Password
            if ([string]::IsNullOrWhiteSpace($value)) { throw "Empty credential: $key" }
            [Environment]::SetEnvironmentVariable($key,$value,'Process')
        } finally { $secret.Dispose(); Remove-Variable value -ErrorAction SilentlyContinue }
        Write-Host "$key : CONFIGURED"
    }
    $env:JAVA_HOME = $JavaHome
    $env:Path = "$(Join-Path $JavaHome 'bin');$($old['Path'])"
    $javac = Join-Path $JavaHome 'bin\javac.exe'
    $java = Join-Path $JavaHome 'bin\java.exe'
    if (!(Test-Path -LiteralPath $java -PathType Leaf) -or !(Test-Path -LiteralPath $javac -PathType Leaf)) { throw 'Java 21 JDK not found; supply -JavaHome.' }
    $version = & $javac -version
    if ($LASTEXITCODE -ne 0 -or "$version" -notmatch '^javac 21(\.|\s|$)') { throw 'Java 21 JDK required.' }
    Write-Host $version
    if (!(Test-Path -LiteralPath $Psql -PathType Leaf)) { throw 'psql.exe not found; supply -Psql.' }
    $env:DB_URL = 'jdbc:postgresql://localhost:5432/equilytics'
    $env:DB_USERNAME = 'equilytics_user'
    $env:PGPASSWORD = $env:DB_PASSWORD
    try {
        & $Psql -X -h localhost -p 5432 -U equilytics_user -d equilytics -w -v ON_ERROR_STOP=1 -c 'SELECT current_database(), current_user;'
        if ($LASTEXITCODE -ne 0) { throw 'Database authentication failed. Rotate DB_PASSWORD using setup-secrets.ps1 -Name DB_PASSWORD.' }
    } finally { Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue }
    $env:ANGEL_ENABLED = if ($Mode -eq 'ReadOnly') { 'false' } else { 'true' }
    $env:MARKET_ENGINE_ENABLED = $env:ANGEL_ENABLED
    $env:MARKET_DAILY_ENABLED = 'false'
    $env:MARKET_MASTER_ENABLED = if ($Mode -eq 'InstrumentRefresh') { 'true' } else { 'false' }
    $env:MARKET_MASTER_REMOTE_ENABLED = $env:MARKET_MASTER_ENABLED
    $env:MARKET_EXCHANGES = 'NSE'
    $env:MARKET_HISTORY_REQUEST_BUDGET = "$HistoryBudget"
    Write-Host "Environment validated; mode $Mode; market-wide daily scheduling disabled."
    if (!$CheckOnly) {
        $listeners = @(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue)
        if ($listeners.Count -gt 0) { throw 'Port 8080 is already in use. Stop the identified application before starting Equilytics.' }
        & '.\mvnw.cmd' spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw "Backend exited with code $LASTEXITCODE" }
    }
} finally {
    foreach ($key in $names) { [Environment]::SetEnvironmentVariable($key,$old[$key],'Process') }
    $old.Clear()
    Remove-Variable secret,value -ErrorAction SilentlyContinue
    Pop-Location
}
