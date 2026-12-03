param(
  [string]$WorkDir = "$PWD\payment-gateway-migration-work"
)
$ErrorActionPreference = "Stop"
$RepoUrl = "https://github.com/OmMishra22/payment-gateway.git"
$Branch = "migration/securepaycore-zip-import"
$PackageRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$Source = Join-Path $PackageRoot "securepay-source"
$Legacy = Join-Path $PackageRoot "legacy-payment-gateway"

if (-not (Test-Path $Source)) { throw "securepay-source folder missing beside this script." }
if (-not (Test-Path $WorkDir)) {
  git clone $RepoUrl $WorkDir
}
Set-Location $WorkDir
git fetch origin
git checkout $Branch 2>$null
if ($LASTEXITCODE -ne 0) { git checkout -b $Branch origin/main }
if ((git branch --show-current) -ne $Branch) { throw "Not on expected migration branch." }

# Preserve original target files; do not delete them.
New-Item -ItemType Directory -Force -Path "legacy/payment-gateway/src/main/java/com/example/paymentgateway" | Out-Null
Copy-Item "README.md" "legacy/payment-gateway/README.md" -Force
Copy-Item "pom.xml" "legacy/payment-gateway/pom.xml" -Force
Copy-Item "src/main/java/com/example/paymentgateway/Application.java" `
  "legacy/payment-gateway/src/main/java/com/example/paymentgateway/Application.java" -Force

# Import the uploaded ZIP working-tree snapshot into the repository root.
Get-ChildItem $Source -Force | Copy-Item -Destination . -Recurse -Force

# Preserve the original starter in a separate legacy folder and install the aggregator.
Copy-Item (Join-Path $Legacy "Application.java") `
  "legacy/payment-gateway/src/main/java/com/example/paymentgateway/Application.java" -Force
Copy-Item (Join-Path $Legacy "pom.xml") "legacy/payment-gateway/pom.xml" -Force
Copy-Item (Join-Path $PackageRoot "root-pom.xml") "pom.xml" -Force

# Move the old starter's application source out of the active root source tree.
if (Test-Path "src/main/java/com/example/paymentgateway/Application.java") {
  Remove-Item "src/main/java/com/example/paymentgateway/Application.java" -Force
}

git status --short
Write-Host "`nReview the staged diff before committing. No push or commit is performed by this script."
Write-Host "Suggested next commands:"
Write-Host "  git add -A"
Write-Host "  git diff --cached --stat"
Write-Host "  git diff --cached"
Write-Host "  mvn -f pom.xml test"
Write-Host "  git commit -m `"Migrate SecurePayCore services into payment-gateway`""
Write-Host "  git push -u origin $Branch"
