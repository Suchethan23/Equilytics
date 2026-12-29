# Run with Windows PowerShell 5.1. ReadOnly is the safe default. No market-wide mode.
[CmdletBinding()]
param(
    [ValidateSet('ReadOnly','History','InstrumentRefresh')][string]$Mode = 'ReadOnly',
    [string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'),
    [string]$Psql = 'C:\Program Files\PostgreSQL\18\bin\psql.exe',
    [ValidateRange(1,100)][int]$HistoryBudget = 100,
    [switch]$CheckOnly,
    [switch]$BootstrapAdmin,
    [switch]$SharedMarketData,
    [switch]$EnableRegistration,
    [long]$LivePilotStockId = 0,
    [string]$LivePilotSessionDate = '',
    [switch]$EnableStrategyMonitor,
    [long]$TelegramAdminId = 0,
    [string]$TelegramPrivateChatId = ''
)
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI is required.' }
if ($BootstrapAdmin -and ($Mode -ne 'ReadOnly' -or $CheckOnly -or $SharedMarketData -or $EnableRegistration)) { throw 'Bootstrap requires ReadOnly mode without CheckOnly, SharedMarketData or EnableRegistration.' }
if ($LivePilotStockId -ne 0 -or $LivePilotSessionDate -ne '') {
    if ($Mode -ne 'History' -or $BootstrapAdmin -or $CheckOnly -or $LivePilotStockId -le 0 -or $LivePilotSessionDate -notmatch '^\d{4}-\d{2}-\d{2}$') { throw 'Live pilot requires History mode, positive stock ID and an explicit verified session date.' }
    $null = [datetime]::ParseExact($LivePilotSessionDate,'yyyy-MM-dd',[Globalization.CultureInfo]::InvariantCulture)
}
if ($EnableStrategyMonitor -and ($BootstrapAdmin -or $CheckOnly)) { throw 'Strategy monitoring requires normal startup.' }
if ($TelegramAdminId -ne 0 -or $TelegramPrivateChatId -ne '') {
    if (!$EnableStrategyMonitor -or $TelegramAdminId -le 0 -or $TelegramPrivateChatId -notmatch '^[1-9][0-9]{0,18}$') { throw 'Telegram requires monitoring, an explicit admin ID and a positive private chat ID.' }
}
$root = Split-Path -Parent $PSScriptRoot
$dir = Join-Path $env:LOCALAPPDATA 'Equilytics\secrets'
$allSecrets = @('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET','EQ_STRATEGY_TELEGRAM_TOKEN')
$required = @('DB_PASSWORD')
if ($Mode -ne 'ReadOnly') { $required = @('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET') }
if ($TelegramAdminId -gt 0) { $required += 'EQ_STRATEGY_TELEGRAM_TOKEN' }
# Refuse known Spring overrides rather than silently start with unexpected configuration.
$overrides = @(Get-ChildItem Env: | Where-Object { $_.Name -match '^(SPRING_(DATASOURCE|FLYWAY|PROFILES|CONFIG|APPLICATION_JSON)|SMARTAPI_|EQUILYTICS_ENGINE_|EQUILYTICS_ACCOUNTS_|EQUILYTICS_LIVE_|EQ_LIVE_|EQUILYTICS_STRATEGY_|EQ_STRATEGY_|SERVER_|EQ_BOOTSTRAP_|EQ_SHARED_MARKET_DATA_|EQ_REGISTRATION_)' })
if ($overrides.Count -gt 0) { throw ('Review/remove configuration overrides first: ' + (($overrides | Select-Object -ExpandProperty Name) -join ', ')) }
$names = $allSecrets + @('JAVA_HOME','Path','DB_URL','DB_USERNAME','PGPASSWORD','ANGEL_ENABLED','MARKET_ENGINE_ENABLED','MARKET_DAILY_ENABLED','MARKET_MASTER_ENABLED','MARKET_MASTER_REMOTE_ENABLED','MARKET_EXCHANGES','MARKET_HISTORY_REQUEST_BUDGET','EQ_BOOTSTRAP_EMAIL','EQ_BOOTSTRAP_NAME','EQ_BOOTSTRAP_PASSWORD','EQ_SHARED_MARKET_DATA_ENABLED','EQ_REGISTRATION_ENABLED','EQ_LIVE_ENABLED','EQ_LIVE_STOCK_ID','EQ_LIVE_SESSION_DATE','EQ_STRATEGY_MONITOR_ENABLED','EQ_STRATEGY_TELEGRAM_ENABLED','EQ_STRATEGY_TELEGRAM_ADMIN_ID','EQ_STRATEGY_TELEGRAM_CHAT')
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
    $env:EQ_LIVE_ENABLED = if ($LivePilotStockId -gt 0) { 'true' } else { 'false' }
    $env:EQ_LIVE_STOCK_ID = "$LivePilotStockId"
    $env:EQ_LIVE_SESSION_DATE = $LivePilotSessionDate
    $env:EQ_STRATEGY_MONITOR_ENABLED = if ($EnableStrategyMonitor) { 'true' } else { 'false' }
    $env:EQ_STRATEGY_TELEGRAM_ENABLED = if ($TelegramAdminId -gt 0) { 'true' } else { 'false' }
    $env:EQ_STRATEGY_TELEGRAM_ADMIN_ID = "$TelegramAdminId"
    $env:EQ_STRATEGY_TELEGRAM_CHAT = $TelegramPrivateChatId
    Write-Host "Environment validated; mode $Mode; market-wide daily scheduling disabled."
    if (!$CheckOnly) {
        $listeners = @(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue)
        if ($listeners.Count -gt 0) { throw 'Port 8080 is already in use. Stop the identified application before starting Equilytics.' }
        $env:EQ_SHARED_MARKET_DATA_ENABLED = if ($SharedMarketData) { 'true' } else { 'false' }
        $env:EQ_REGISTRATION_ENABLED = if ($EnableRegistration) { 'true' } else { 'false' }
        if ($BootstrapAdmin) {
            $env:EQ_BOOTSTRAP_EMAIL = Read-Host 'First administrator email'
            $env:EQ_BOOTSTRAP_NAME = Read-Host 'Administrator display name'
            $adminSecret = $null
            $adminConfirm = $null
            try {
                $adminSecret = Read-Host 'Administrator password (12 characters minimum, 72 UTF-8 bytes maximum)' -AsSecureString
                $adminConfirm = Read-Host 'Confirm administrator password' -AsSecureString
                $first = [System.Net.NetworkCredential]::new('', $adminSecret).Password
                $second = [System.Net.NetworkCredential]::new('', $adminConfirm).Password
                if (![string]::Equals($first, $second, [StringComparison]::Ordinal)) { throw 'Password confirmation did not match.' }
                $env:EQ_BOOTSTRAP_PASSWORD = $first
            } finally {
                if ($null -ne $adminSecret) { $adminSecret.Dispose() }
                if ($null -ne $adminConfirm) { $adminConfirm.Dispose() }
                Remove-Variable adminSecret,adminConfirm,first,second -ErrorAction SilentlyContinue
            }
            Write-Host 'One-time bootstrap: stop backend after successful startup, then restart without BootstrapAdmin.'
        }
        & '.\mvnw.cmd' spring-boot:run
        if ($LASTEXITCODE -ne 0) { throw "Backend exited with code $LASTEXITCODE" }
    }
} finally {
    foreach ($key in $names) { [Environment]::SetEnvironmentVariable($key,$old[$key],'Process') }
    $old.Clear()
    Remove-Variable secret,value -ErrorAction SilentlyContinue
    Pop-Location
}
