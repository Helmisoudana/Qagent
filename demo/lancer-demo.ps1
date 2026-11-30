# Auteur : helmi soudana / QAgent
# Demonstration en direct : demarre QAgent (profil groq par defaut), analyse panier-demo, ouvre les resultats.
# Usage (depuis le dossier QAgent) :
#   powershell -ExecutionPolicy Bypass -File demo\lancer-demo.ps1
#   powershell -ExecutionPolicy Bypass -File demo\lancer-demo.ps1 -Profil gemini
#   powershell -ExecutionPolicy Bypass -File demo\lancer-demo.ps1 -Profil dev        (Ollama local)
param(
    [string]$Profil = "groq",
    [string]$Projet = (Join-Path $env:USERPROFILE "Desktop\panier-demo"),
    [switch]$SansOuvrir
)

$ErrorActionPreference = "Stop"
$racine = Split-Path $PSScriptRoot -Parent
Set-Location $racine
$url = "http://localhost:8080"

function Etape($texte) { Write-Host ""; Write-Host "==> $texte" -ForegroundColor Cyan }

# Un serveur ecoute-t-il deja sur le port 8080 (meme s'il finit de demarrer) ?
function PortOuvert {
    $client = New-Object System.Net.Sockets.TcpClient
    try { $client.Connect("localhost", 8080); return $true } catch { return $false } finally { $client.Close() }
}
function ServeurPret {
    try { Invoke-RestMethod "$url/v3/api-docs" -TimeoutSec 3 | Out-Null; return $true } catch { return $false }
}

# 1. Projet cible
if (-not (Test-Path $Projet)) {
    Etape "Creation du projet de demonstration $Projet"
    & (Join-Path $PSScriptRoot "init-panier.ps1") -Destination $Projet
}

# 2. Construction de QAgent si besoin
$jar = Join-Path $racine "target\qagent-1.0.0.jar"
if (-not (Test-Path $jar)) {
    Etape "Construction de QAgent (mvn package)"
    mvn -q package -DskipTests
}

# 3. Demarrage du serveur (dans une fenetre a part, pour voir les journaux en direct)
if (-not (PortOuvert)) {
    Etape "Demarrage de QAgent (profil $Profil) dans une nouvelle fenetre"
    Start-Process powershell -ArgumentList "-NoExit", "-Command",
        "Set-Location '$racine'; java -jar target\qagent-1.0.0.jar --spring.profiles.active=$Profil"
} else {
    Etape "QAgent est deja lance sur le port 8080"
}
Write-Host -NoNewline "Attente du serveur"
$pret = $false
for ($i = 0; $i -lt 90; $i++) {
    if (ServeurPret) { $pret = $true; break }
    Start-Sleep -Seconds 2
    Write-Host -NoNewline "."
}
Write-Host ""
if (-not $pret) { throw "QAgent ne repond pas : regarder la fenetre du serveur." }

# 4. Analyse du projet
Etape "QAgent analyse $Projet (ecrit, execute et juge les tests)..."
$corps = @{ repositoryPath = $Projet; mode = "SINGLE"; generateUnit = $true; generateIntegration = $false } | ConvertTo-Json
$debut = Get-Date
$res = Invoke-RestMethod -Method Post -Uri "$url/api/v1/qagent/generate" -ContentType "application/json" -Body $corps -TimeoutSec 3600
$duree = [int]((Get-Date) - $debut).TotalSeconds

# 5. Resume et ouverture des resultats
Etape "Resultat ($duree s)"
foreach ($t in $res.tests) {
    $couleur = switch ($t.status) { "PASSED" { "Green" } "SUSPECTED_BUG" { "Red" } default { "Yellow" } }
    Write-Host ("  {0,-28} {1}" -f $t.testClass, $t.status) -ForegroundColor $couleur
    foreach ($b in $t.suspectedBugs) { Write-Host ("      bug : {0}" -f $b.testMethod) -ForegroundColor DarkRed }
}

$sortie = $res.outputDirectory
$bugs = Join-Path $sortie "suspected-bugs"
if (-not $SansOuvrir) {
    if (Test-Path $bugs) { Invoke-Item $bugs }
    Invoke-Item (Join-Path $sortie "report\qagent-report.md")
}
Write-Host ""
Write-Host "Dossier complet : $sortie" -ForegroundColor Cyan
