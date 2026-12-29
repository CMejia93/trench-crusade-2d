# APP-55b: turns on the books in GitHub releases. Run once, by Christian, after making a fine-grained token that can read
# the contents of CMejia93/trench-crusade-books only. Puts the PDFs in that PRIVATE repo and stores the token as a secret
# of the public repo, which release.yml uses. To turn it off: gh secret delete BOOKS_TOKEN --repo CMejia93/trench-crusade-2d
#   powershell -ExecutionPolicy Bypass -File tools\setup-release-books.ps1
param([string]$Books = "$env:USERPROFILE\OneDrive\Documentos\TrenchCrusade_Documentos\V1.1")
$ErrorActionPreference = 'Stop'
$repo = 'CMejia93/trench-crusade-books'
$pdfs = @(Get-ChildItem -Path $Books -Filter *.pdf -File)
if ($pdfs.Count -eq 0) { throw "No PDFs in $Books" }

$tmp = Join-Path $env:TEMP "tc-books-$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory $tmp | Out-Null
$pdfs | Copy-Item -Destination $tmp
git -C $tmp init -q -b main
git -C $tmp add .
git -C $tmp commit -qm 'The books a release packs'
gh repo create $repo --private --source $tmp --push
if ($LASTEXITCODE -ne 0) { throw "Could not create $repo" }
Remove-Item -Recurse -Force $tmp
if ((gh repo view $repo --json visibility --jq .visibility) -ne 'PRIVATE') { throw "$repo is not private: fix that before going on" }

Write-Output "Uploaded $($pdfs.Count) PDFs to the private $repo. Now paste the token:"
gh secret set BOOKS_TOKEN --repo CMejia93/trench-crusade-2d
