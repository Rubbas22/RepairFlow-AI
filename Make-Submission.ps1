param([string]$Report = (Join-Path $env:USERPROFILE 'Downloads\RepairFlow_AI_Report_Rubbas_Amjad.pdf'))
$ErrorActionPreference = 'Stop'
$updatedReport = Join-Path $env:USERPROFILE 'Downloads\RepairFlow_AI_Report_Rubbas_Amjad_Final.pdf'
if (-not $PSBoundParameters.ContainsKey('Report') -and (Test-Path -LiteralPath $updatedReport -PathType Leaf)) {
    $Report = $updatedReport
}
Set-Location -LiteralPath $PSScriptRoot
if (!(Test-Path -LiteralPath $Report -PathType Leaf)) {
    throw 'Download RepairFlow_AI_Report_Rubbas_Amjad.pdf to Downloads or provide -Report with its path.'
}
$changes = git status --porcelain --untracked-files=normal -- app gradle checks PickupDesk ai-training firestore.rules
if ($LASTEXITCODE -ne 0 -or $changes) { throw "Review uncommitted project files before packaging: $changes" }
$sha = git rev-parse --verify HEAD
if ($LASTEXITCODE -ne 0) { throw 'No Git commit found.' }
$files = git ls-files -- app gradle checks PickupDesk ai-training/v3-practice ai-training/student ai-training/conversation-tests README.md gradlew gradlew.bat settings.gradle build.gradle gradle.properties firebase.json firestore.rules .gitignore Verify-Windows.ps1 Make-Submission.ps1
if ($LASTEXITCODE -ne 0) { throw 'Cannot read Git file list.' }
$private = $files | Where-Object { $_ -match '(^|/)(google-services\.json|\.env.*|local\.properties|keystore\.properties|secrets\.properties|RF1-.*\.png|.*service.account.*\.json|.*adminsdk.*\.json)$|\.(jks|keystore|pem|p12|key)$' }
if ($private) { throw "Private files found. Review before packaging: $private" }
if (!(Get-Command py -ErrorAction SilentlyContinue)) { throw 'Python launcher and Python 3.12 required for APK verification.' }
& "$PSScriptRoot\Verify-Windows.ps1"
$out = Join-Path $env:USERPROFILE ('RepairFlow-Submission-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
New-Item -Path $out -ItemType Directory | Out-Null
$source = Join-Path $out 'RepairFlowAI-Source.zip'
git archive --format=zip "--output=$source" --prefix=RepairFlowAI/ $sha -- app gradle checks PickupDesk ai-training/v3-practice ai-training/student ai-training/conversation-tests README.md gradlew gradlew.bat settings.gradle build.gradle gradle.properties firebase.json firestore.rules .gitignore Verify-Windows.ps1 Make-Submission.ps1
if ($LASTEXITCODE -ne 0) { throw 'Source export failed.' }
Copy-Item -LiteralPath 'app\build\outputs\apk\debug\app-debug.apk' -Destination "$out\RepairFlowAI-debug.apk"
Copy-Item -LiteralPath $Report -Destination "$out\RepairFlow_AI_Report_Rubbas_Amjad.pdf"
Copy-Item -LiteralPath 'app\build\reports\lint-results-debug.html' -Destination $out
@("Source commit $sha","Debug APK. Source requires a local app/google-services.json.","Gradle debug build, unit test task, lint and static APK alignment check completed.","Verify the installed app and production Firebase configuration separately.") | Set-Content -Encoding UTF8 "$out\BUILD.txt"
& py -3.12 "$PSScriptRoot\checks\package_submission.py" "$out"
if ($LASTEXITCODE -ne 0) { throw "Packaging failed. Keep this folder for retry: $out" }
