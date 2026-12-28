# Run from any directory. Does not install npm packages, push, or edit source.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$oldAngel = [Environment]::GetEnvironmentVariable('ANGEL_ENABLED', 'Process')
$oldProfile = [Environment]::GetEnvironmentVariable('SPRING_PROFILES_ACTIVE', 'Process')
$oldSmart = [Environment]::GetEnvironmentVariable('SMARTAPI_ENABLED', 'Process')
function Invoke-Checked {
    param([string]$Command, [string[]]$Arguments)
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command failed with exit code $LASTEXITCODE" }
}
Push-Location $root
try {
    $env:ANGEL_ENABLED = 'false'
    $env:SMARTAPI_ENABLED = 'false'
    $env:SPRING_PROFILES_ACTIVE = 'test'
    Write-Host 'Review test configuration first: tests must use isolated storage and fake providers.'
    Invoke-Checked 'git' @('status','--short')
    Invoke-Checked 'git' @('rev-parse','--short','HEAD')
    Invoke-Checked 'java' @('-version')
    Invoke-Checked 'node' @('--version')
    Invoke-Checked 'npm.cmd' @('--version')
    Invoke-Checked '.\mvnw.cmd' @('clean','package')
    Push-Location (Join-Path $root 'frontend')
    try {
        if (!(Test-Path 'node_modules')) { throw 'Frontend dependencies missing; install separately after reviewing package.json.' }
        Invoke-Checked 'npm.cmd' @('test')
        Invoke-Checked 'npm.cmd' @('run','build')
    } finally { Pop-Location }
    Write-Host 'Baseline build/test commands passed. This is not a production readiness certification.'
} finally {
    [Environment]::SetEnvironmentVariable('ANGEL_ENABLED', $oldAngel, 'Process')
    [Environment]::SetEnvironmentVariable('SPRING_PROFILES_ACTIVE', $oldProfile, 'Process')
    [Environment]::SetEnvironmentVariable('SMARTAPI_ENABLED', $oldSmart, 'Process')
    Pop-Location
}
