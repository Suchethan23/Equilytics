# Local offline recovery. Run only after check-baseline.ps1 has passed.
[CmdletBinding()]
param([string]$JavaHome = (Join-Path $HOME '.jdks\openjdk-21.0.2'))
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI is required.' }
$root = Split-Path -Parent $PSScriptRoot
$java = Join-Path $JavaHome 'bin\java.exe'
$jarTool = Join-Path $JavaHome 'bin\jar.exe'
$jar = Join-Path $root 'target\equilytics-0.0.1-SNAPSHOT.jar'
$logConfig = Join-Path $PSScriptRoot 'tools\recovery-logback.xml'
if (!(Test-Path -LiteralPath $java -PathType Leaf) -or !(Test-Path -LiteralPath $jarTool -PathType Leaf)) { throw 'Java 21 JDK not found.' }
if (!(Test-Path -LiteralPath $jar -PathType Leaf)) { throw 'Run check-baseline.ps1 successfully to build the updated application first.' }
if (!(Test-Path -LiteralPath $logConfig -PathType Leaf)) { throw 'Recovery logging configuration missing.' }
if (@(Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue).Count -gt 0) { throw 'Stop the backend before recovery.' }
$overrides = @(Get-ChildItem Env: | Where-Object { $_.Name -match '^(JAVA_TOOL_OPTIONS|JDK_JAVA_OPTIONS|_JAVA_OPTIONS|LOADER_|EQ_BOOTSTRAP_)' })
if ($overrides.Count -gt 0) { throw 'Remove Java launcher or bootstrap environment overrides before recovery.' }
$entries = @(& $jarTool tf $jar)
if ($LASTEXITCODE -ne 0 -or $entries -notcontains 'BOOT-INF/classes/com/equilytics/account/AdminPasswordRecovery.class' -or $entries -notcontains 'org/springframework/boot/loader/launch/PropertiesLauncher.class') { throw 'Updated executable JAR required. Run check-baseline.ps1 first.' }
$file = Join-Path $env:LOCALAPPDATA 'Equilytics\secrets\DB_PASSWORD.enc'
if (!(Test-Path -LiteralPath $file -PathType Leaf)) { throw 'Missing encrypted database credential.' }
$old = [Environment]::GetEnvironmentVariable('DB_PASSWORD','Process')
$secret = $null
try {
    $secret = ConvertTo-SecureString -String ((Get-Content -LiteralPath $file -Raw).Trim()) -ErrorAction Stop
    $env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
    if ([string]::IsNullOrWhiteSpace($env:DB_PASSWORD)) { throw 'Empty database credential.' }
    # Launch the offline class from the same packaged application and dependency versions.
    # No server, Maven process, plaintext password argument, or recovery HTTP endpoint.
    & $java '-Dloader.main=com.equilytics.account.AdminPasswordRecovery' "-Dlogback.configurationFile=$logConfig" '-cp' $jar 'org.springframework.boot.loader.launch.PropertiesLauncher'
    if ($LASTEXITCODE -ne 0) { throw "Recovery exited with code $LASTEXITCODE. No success confirmed." }
} finally {
    if ($null -ne $secret) { $secret.Dispose() }
    [Environment]::SetEnvironmentVariable('DB_PASSWORD',$old,'Process')
    Remove-Variable old,secret -ErrorAction SilentlyContinue
}
