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
    if ($env:EQ_PG_TEST_URL -notmatch '^jdbc:postgresql://(?:localhost|127\.0\.0\.1):[0-9]+/equilytics_test$' -or [string]::IsNullOrWhiteSpace($env:EQ_PG_TEST_USER) -or [string]::IsNullOrWhiteSpace($env:EQ_PG_TEST_PASSWORD)) { throw 'Configure isolated equilytics_test credentials; integration tests must not be skipped.' }
    Write-Host 'Review test configuration first: tests must use isolated storage and fake providers.'
    Invoke-Checked 'git' @('status','--short')
    Invoke-Checked 'git' @('rev-parse','--short','HEAD')
    Invoke-Checked 'java' @('-version')
    Invoke-Checked 'node' @('--version')
    Invoke-Checked 'npm.cmd' @('--version')
    $toolClasses = Join-Path ([System.IO.Path]::GetTempPath()) ('eq-tools-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $toolClasses | Out-Null
    try {
        Invoke-Checked 'javac' @('-d',$toolClasses,'scripts/tools/NseDailyFile.java','scripts/tools/NseDailyFileTest.java','scripts/tools/NseReferencePlan.java','scripts/tools/NseCalendarPlan.java','scripts/tools/NseReferencePlanTest.java')
        Invoke-Checked 'java' @('-cp',$toolClasses,'NseDailyFileTest')
        Invoke-Checked 'java' @('-cp',$toolClasses,'NseReferencePlanTest')
        Invoke-Checked 'javac' @('-d',$toolClasses,'src/main/java/com/equilytics/analysis/strategy/Signal.java','src/main/java/com/equilytics/analysis/service/AnalysisPoint.java','src/main/java/com/equilytics/analysis/service/AdvancedAnalytics.java','src/main/java/com/equilytics/marketdata/live/ObservedBars.java','src/main/java/com/equilytics/smartapi/live/LtpPacket.java','scripts/tools/ResearchCoreTest.java')
        Invoke-Checked 'java' @('-cp',$toolClasses,'ResearchCoreTest')
        Invoke-Checked 'javac' @('-cp',$toolClasses,'-d',$toolClasses,'src/main/java/com/equilytics/analysis/indicator/Atr.java','src/main/java/com/equilytics/analysis/indicator/Ema.java','src/main/java/com/equilytics/analysis/indicator/Rsi.java','src/main/java/com/equilytics/analysis/indicator/Macd.java','src/main/java/com/equilytics/analysis/indicator/MacdResult.java','src/main/java/com/equilytics/analysis/indicator/Supertrend.java','src/main/java/com/equilytics/analysis/indicator/SupertrendResult.java','src/main/java/com/equilytics/strategy/StrategyCore.java','scripts/tools/StrategyCoreTest.java')
        Invoke-Checked 'java' @('-cp',$toolClasses,'StrategyCoreTest')
    } finally { Remove-Item -LiteralPath $toolClasses -Recurse -Force }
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
