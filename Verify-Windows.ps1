$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
if (!(Test-Path 'app\google-services.json')) { throw 'Copy your original app/google-services.json here before building.' }
$jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
if (Test-Path "$jbr\bin\java.exe") { $env:JAVA_HOME=$jbr }
& .\gradlew.bat assembleDebug testDebugUnitTest
if ($LASTEXITCODE -ne 0) { throw 'Build or tests failed. See first error.' }
Write-Host 'APK: app\build\outputs\apk\debug\app-debug.apk'
& .\gradlew.bat lintDebug
if ($LASTEXITCODE -ne 0) { throw 'Review app/build/reports/lint-results-debug.html' }
if (Get-Command py -ErrorAction SilentlyContinue) {
    & py -3.12 checks\check_apk.py
    if ($LASTEXITCODE -ne 0) { throw '16 KB static verification incomplete or failed.' }
} else { Write-Warning 'Run checks/check_apk.py with Python to check 16 KB alignment.' }
