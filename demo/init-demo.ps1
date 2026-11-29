# Cree le depot git cible de la demo QAgent, avec un historique en 4 commits.
# Usage : powershell -ExecutionPolicy Bypass -File demo\init-demo.ps1 [-Destination C:\chemin\banque-demo]
param(
    [string]$Destination = (Join-Path $env:USERPROFILE "Desktop\banque-demo")
)

$ErrorActionPreference = "Stop"
$source = Join-Path $PSScriptRoot "banque-app"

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

$base = "src/main/java/com/demo/banque"
$commits = @(
    @{ Message = "init: projet banque (entites, repositories, configuration)";
       Paths   = @(".gitignore", "pom.xml", "src/main/resources", "$base/BanqueApplication.java",
                   "$base/domain", "$base/repository", "$base/config") },
    @{ Message = "feat: calcul des frais, des interets et validation IBAN";
       Paths   = @("$base/service/CalculateurFrais.java", "$base/service/CalculateurInterets.java",
                   "$base/service/ValidateurIban.java") },
    @{ Message = "feat: service des comptes (depot, retrait, virement, mouvements)";
       Paths   = @("$base/exception", "$base/service/CompteService.java") },
    @{ Message = "feat: API REST des comptes";
       Paths   = @("$base/web") }
)

foreach ($c in $commits) {
    git -C $Destination add -- $c.Paths
    git -C $Destination commit --quiet -m $c.Message
}

Write-Host "Depot de demo cree : $Destination"
git -C $Destination log --oneline
