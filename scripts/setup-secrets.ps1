# Windows PowerShell 5.1, DPAPI CurrentUser. No plaintext files or command arguments.
[CmdletBinding()]
param([ValidateSet('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET','EQ_STRATEGY_TELEGRAM_TOKEN')][string[]]$Name = @('DB_PASSWORD','ANGEL_API_KEY','ANGEL_CLIENT_CODE','ANGEL_PIN','ANGEL_TOTP_SECRET'))
$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'Windows DPAPI is required.' }
$dir = Join-Path $env:LOCALAPPDATA 'Equilytics\secrets'
New-Item -ItemType Directory -Path $dir -Force | Out-Null
foreach ($key in $Name) {
    $secret = Read-Host "Enter $key (database, broker or Telegram credential)" -AsSecureString
    $temp = Join-Path $dir ([Guid]::NewGuid().ToString('N') + '.tmp')
    try {
        if ($secret.Length -eq 0) { throw "$key must not be empty" }
        $encrypted = ConvertFrom-SecureString -SecureString $secret -ErrorAction Stop
        Set-Content -LiteralPath $temp -Value $encrypted -Encoding ASCII -NoNewline -ErrorAction Stop
        $dest = Join-Path $dir "$key.enc"
        if ([IO.File]::Exists($dest)) { [IO.File]::Replace($temp,$dest,[NullString]::Value) }
        else { [IO.File]::Move($temp,$dest) }
        Write-Host "$key : SAVED"
    } finally {
        $secret.Dispose()
        Remove-Variable encrypted -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath $temp -ErrorAction SilentlyContinue
    }
}
