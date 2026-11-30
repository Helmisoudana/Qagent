# Auteur : helmi soudana / QAgent
# Cree le depot git cible de la demo legere (panier-app), avec un historique en 2 commits.
# Usage : powershell -ExecutionPolicy Bypass -File demo\init-panier.ps1 [-Destination C:\chemin\panier-demo]
param(
    [string]$Destination = (Join-Path $env:USERPROFILE "Desktop\panier-demo")
)

$ErrorActionPreference = "Stop"
$source = Join-Path $PSScriptRoot "panier-app"

if (Test-Path $Destination) {
    Write-Error "La destination existe deja : $Destination (supprimez-la ou choisissez -Destination)"
}

New-Item -ItemType Directory -Path $Destination | Out-Null
Get-ChildItem $source -Force | Where-Object { $_.Name -ne "target" } |
    Copy-Item -Destination $Destination -Recurse
Set-Content -Path (Join-Path $Destination ".gitignore") -Value "target/" -Encoding ascii

git -C $Destination init --quiet
git -C $Destination config core.autocrlf false
if (-not (git -C $Destination config user.name)) {
    git -C $Destination config user.name "QAgent Demo"
    git -C $Destination config user.email "demo@qagent.local"
}

$base = "src/main/java/com/demo/panier"
$commits = @(
    @{ Message = "init: panier (articles, panier, total)";
       Paths   = @(".gitignore", "pom.xml", "$base/Article.java", "$base/Panier.java") },
    @{ Message = "feat: remise selon le montant et codes promo";
       Paths   = @("$base/CalculateurRemise.java", "$base/ValidateurCodePromo.java") }
)

foreach ($c in $commits) {
    git -C $Destination add -- $c.Paths
    git -C $Destination commit --quiet -m $c.Message
}

Write-Host "Depot de demo cree : $Destination"
git -C $Destination log --oneline
