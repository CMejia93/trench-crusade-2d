# BUILD-9: put a debug APK into build/apk/, which Drive for desktop mirrors to Christian's Google Drive folder.
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools\publish-apk.ps1 -Apk <file.apk> -Commit <sha>[-dirty] -Source "ci <run url>"|local [-Version 0.2] [-Built <time>]
# Called by tools\get-apk.ps1 (CI builds) and by `gradlew buildApk` on Windows (local builds); rarely by hand.
# build/apk/ then holds:
#   trench-crusade-sim-debug.apk   the newest build under a fixed name (phone installs and the docs use it)
#   trench-crusade-sim-debug.txt   where it came from: commit, CI run or local, time, version
#   history/trench-crusade-sim-<version>-debug-<commit7>[-dirty].apk   the last 5 builds, newest included;
#                                  the same commit again replaces its own file; older ones are deleted
# Every file is written to build/apk-staging/ first and then moved in (a rename on the same disk), so Drive never
# uploads a half-written file. Never delete or rename build/apk itself: Drive for desktop then stops syncing it.
param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [Parameter(Mandatory = $true)][string]$Commit,
    [Parameter(Mandatory = $true)][string]$Source,
    [string]$Version,
    [string]$Built,
    [int]$Keep = 5,
    [string]$DriveProcess = 'GoogleDriveFS'   # only for checking the warning without quitting Drive
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path -Parent $PSScriptRoot
if (-not (Test-Path $Apk)) { throw "APK not found: $Apk" }

$dirty = $Commit.EndsWith('-dirty')
$sha = $Commit -replace '-dirty$', ''
$short = $sha.Substring(0, [Math]::Min(7, $sha.Length)) + $(if ($dirty) { '-dirty' } else { '' })

if (-not $Version) {
    # Same formula as ci.yml "Name the APK": 0.<appVersionMinor at the commit, default 2>.<commit count>.
    $Version = 'unknown'
    try {
        $props = & git -C $repo show "${sha}:gradle.properties" 2>$null
        $minor = 2
        if ($LASTEXITCODE -eq 0) {
            $m = [regex]::Match(($props -join "`n"), '(?m)^appVersionMinor=(\d+)')
            if ($m.Success) { $minor = $m.Groups[1].Value }
        }
        $count = & git -C $repo rev-list --count $sha 2>$null
        if ($LASTEXITCODE -eq 0 -and $count) { $Version = "0.$minor.$count" }
    } catch { }
}
if (-not $Built) { $Built = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ") }

$out = Join-Path $repo 'build\apk'
$history = Join-Path $out 'history'
$staging = Join-Path $repo 'build\apk-staging'
New-Item -ItemType Directory -Force $out, $history, $staging | Out-Null

# Move a staged file into place: File.Replace when the target exists (keeps Drive's single file with versions).
function Move-Staged([string]$from, [string]$to) {
    if (Test-Path $to) { [IO.File]::Replace($from, $to, [NullString]::Value) } else { [IO.File]::Move($from, $to) }
    (Get-Item $to).LastWriteTime = Get-Date
}

$name = 'trench-crusade-sim-debug'
$histName = "trench-crusade-sim-$Version-debug-$short.apk"
if ($Source -like 'ci *') {
    $from = "run $($Source.Substring(3))`nbuilt $Built (CI, signed with GitHub's debug key)"
} else {
    $from = "local build$(if ($dirty) { ' with uncommitted changes' })`nbuilt $Built (PC, signed with this PC's debug key)"
}
$text = "commit $sha$(if ($dirty) { ' (dirty)' })`n$from`nversion $Version`nhistory history\$histName`n"

Copy-Item $Apk (Join-Path $staging "$name.apk") -Force
Copy-Item $Apk (Join-Path $staging $histName) -Force
[IO.File]::WriteAllText((Join-Path $staging "$name.txt"), $text, (New-Object Text.UTF8Encoding $false))

Move-Staged (Join-Path $staging "$name.apk") (Join-Path $out "$name.apk")
Move-Staged (Join-Path $staging "$name.txt") (Join-Path $out "$name.txt")
Move-Staged (Join-Path $staging $histName) (Join-Path $history $histName)

$old = Get-ChildItem -Path $history -Filter '*.apk' | Sort-Object LastWriteTime -Descending | Select-Object -Skip $Keep
foreach ($f in $old) { Remove-Item -Force $f.FullName }

Write-Output "APK:     $(Join-Path $out "$name.apk")"
Write-Output "Info:    $(Join-Path $out "$name.txt")"
Write-Output "History: $(Join-Path $history $histName)$(if ($old) { " ($(@($old).Count) older removed)" })"
Get-ChildItem -Path $history -Filter '*.apk' | Sort-Object LastWriteTime -Descending | ForEach-Object { Write-Output "         $($_.Name)" }
if (-not (Get-Process -Name $DriveProcess -ErrorAction SilentlyContinue)) {
    Write-Warning 'Drive for desktop is not running: the APK is in build\apk but will upload only when it starts.'
}
