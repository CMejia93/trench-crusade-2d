# APP-55b: makes a PUBLIC GitHub release that carries the books, from this PC. Run by Christian; the signing password is asked for.
# It is needed only once: release.yml then takes the books out of the newest release that has them, so no git repo ever holds a PDF.
#   powershell -ExecutionPolicy Bypass -File tools\release-with-books.ps1
param([string]$Keystore = "$env:USERPROFILE\tc-stable.jks")
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
function Assert-Ok([string]$what) { if ($LASTEXITCODE -ne 0) { throw "$what failed" } }

if (-not (Select-String -Path local.properties -Pattern '^tc\.booksDir=' -Quiet)) { throw 'local.properties has no tc.booksDir line' }
git pull -q --ff-only; Assert-Ok 'git pull'
if (git status --porcelain) { throw 'Uncommitted changes here: a release must be what main holds' }
$sha = git rev-parse HEAD

.\gradlew.bat -q :androidApp:assembleDebug; Assert-Ok 'The build'
$dir = 'androidApp\build\outputs\apk\debug'
$version = (Get-Content "$dir\output-metadata.json" -Raw | ConvertFrom-Json).elements[0].versionName
$tag = "v$version"
$apk = Join-Path $env:TEMP "trench-crusade-sim-$version.apk"

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path "$dir\androidApp-debug.apk"))
$books = @($zip.Entries | Where-Object { $_.FullName -like 'assets/library/*.pdf' }).Count
$zip.Dispose()
if ($books -eq 0) { throw 'The build holds no books: check tc.booksDir' }
Write-Output "$books books packed. Signing $version, then publishing it for anyone to download."

$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$signer = Get-ChildItem "$sdk\build-tools\*\apksigner.bat" | Sort-Object FullName | Select-Object -Last 1
& $signer.FullName sign --ks $Keystore --v4-signing-enabled false --out $apk "$dir\androidApp-debug.apk"; Assert-Ok 'Signing'

$notes = "Books included.`n`nTrench Crusade and its books belong to Factory Fortress Inc. This is an unofficial fan app, not affiliated with or endorsed by them."
$exists = @(gh release list --limit 20 --json tagName --jq '.[].tagName') -contains $tag
if ($exists) {
    gh release upload $tag $apk --clobber; Assert-Ok 'Upload'
    gh release edit $tag --notes $notes; Assert-Ok 'Notes'
} else {
    gh release create $tag $apk --target $sha --title "Trench Crusade 2D $version" --notes $notes; Assert-Ok 'Release'
}
Remove-Item $apk
Write-Output "Published $tag with the books."
