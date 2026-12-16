# BUILD-8: copy the debug APK from the latest green CI run on GitHub into build/apk/ (the same file `gradlew buildApk` writes).
#   powershell -ExecutionPolicy Bypass -File tools\get-apk.ps1            # latest successful CI run on main
#   powershell -ExecutionPolicy Bypass -File tools\get-apk.ps1 123456789  # a given run id
# Needs the GitHub CLI signed in (gh auth login). Hands the APK to tools\publish-apk.ps1 (BUILD-9), which replaces
# build/apk/trench-crusade-sim-debug.apk, writes the commit and run to build/apk/trench-crusade-sim-debug.txt and keeps
# the last 5 builds in build/apk/history/. Drive for desktop mirrors build/apk/ to Google Drive: never delete or rename
# that folder itself.
param([string]$RunId)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
Set-Location $repo

$gh = (Get-Command gh -ErrorAction SilentlyContinue).Source
if (-not $gh) { $gh = 'C:\Program Files\GitHub CLI\gh.exe' }
if (-not (Test-Path $gh)) { throw 'GitHub CLI not found: winget install --id GitHub.cli -e, then gh auth login' }

if (-not $RunId) {
    $RunId = & $gh run list --workflow CI --branch main --status success --limit 1 --json databaseId --jq '.[0].databaseId'
    if (-not $RunId) { throw 'No successful CI run on main yet.' }
}
$info = & $gh run view $RunId --json headSha,createdAt,url | ConvertFrom-Json

$tmp = Join-Path ([IO.Path]::GetTempPath()) "tc-apk-$RunId"
if (Test-Path $tmp) { Remove-Item -Recurse -Force $tmp }
& $gh run download $RunId --pattern 'trench-crusade-sim-debug-*' --dir $tmp
if ($LASTEXITCODE -ne 0) { throw "No APK artifact in run $RunId (tests failed, or the artifact expired after 30 days)." }
$apk = Get-ChildItem -Path $tmp -Recurse -Filter *.apk | Select-Object -First 1
if (-not $apk) { throw "No APK artifact in run $RunId." }

# BUILD-13: the CI artifact is named trench-crusade-sim-debug-<version>-<sha7>.apk; pass that version on (older runs: publish-apk.ps1 computes it).
$ver = @{}
if ($apk.Name -match '^trench-crusade-sim-debug-(.+)-[0-9a-f]{7}\.apk$') { $ver.Version = $Matches[1] }
& (Join-Path $PSScriptRoot 'publish-apk.ps1') -Apk $apk.FullName -Commit $info.headSha -Source "ci $($info.url)" -Built $info.createdAt @ver
Remove-Item -Recurse -Force $tmp
Write-Output "Commit: $($info.headSha.Substring(0,7))  Run: $($info.url)"
