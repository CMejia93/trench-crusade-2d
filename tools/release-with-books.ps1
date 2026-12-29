# APP-55b: starts the first PUBLIC GitHub release that carries the books. Run by Christian; no signing password is needed.
# This PC builds the app with the books and leaves it in a DRAFT release (seen only by the repo's owner); release.yml takes the
# books out of it, signs with the stable key GitHub holds and publishes. Later releases take the books from the last one that
# has them, so no git repo ever holds a PDF.
#   powershell -ExecutionPolicy Bypass -File tools\release-with-books.ps1
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $PSScriptRoot)
function Assert-Ok([string]$what) { if ($LASTEXITCODE -ne 0) { throw "$what failed" } }

if (-not (Select-String -Path local.properties -Pattern '^tc\.booksDir=' -Quiet)) { throw 'local.properties has no tc.booksDir line' }
git pull -q --ff-only; Assert-Ok 'git pull'

.\gradlew.bat -q :androidApp:assembleDebug; Assert-Ok 'The build'
$apk = 'androidApp\build\outputs\apk\debug\androidApp-debug.apk'
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead((Resolve-Path $apk))
$books = @($zip.Entries | Where-Object { $_.FullName -like 'assets/library/*.pdf' }).Count
$zip.Dispose()
if ($books -eq 0) { throw 'The build holds no books: check tc.booksDir' }
Write-Output "$books books packed. Uploading them in a private draft, then asking GitHub for a public release."

if (@(gh release list --limit 50 --json tagName --jq '.[].tagName') -contains 'books-seed') { gh release delete books-seed --yes; Assert-Ok 'Removing the old draft' }
gh release create books-seed $apk --draft --latest=false --title 'Books for the next release (not for installing)' --notes 'Books included.'; Assert-Ok 'The draft'
gh workflow run release.yml --ref main; Assert-Ok 'Starting the release'
Write-Output 'Started. In about 10 minutes the new release is on the Releases page, with the books.'
