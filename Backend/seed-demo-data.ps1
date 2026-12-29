<#
.SYNOPSIS
  Seeds realistic demo data into TSH (Keycloak users, Housing, Colocation, Marketplace, Transport, Contract, Messages).
.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\Backend\seed-demo-data.ps1 -BaseUrl "https://thing-lindsay-commissioners-pharmacies.trycloudflare.com"
#>
param(
    [string]$BaseUrl = "http://192.168.1.105",
    [string]$KeycloakAdminUser = "admin",
    [string]$KeycloakAdminPass = "admin"
)

$ErrorActionPreference = "Stop"
$BaseUrl = $BaseUrl.TrimEnd("/")
Write-Host "Seeding TSH demo data against: $BaseUrl" -ForegroundColor Cyan

# 1. Helper: get Keycloak token
function Get-Token([string]$username, [string]$password) {
    $resp = Invoke-RestMethod -Uri "$BaseUrl/realms/tsh/protocol/openid-connect/token" -Method POST -Body @{
        grant_type = "password"
        client_id  = "tsh-web"
        username   = $username
        password   = $password
    }
    return $resp.access_token
}

# 2. Helper: ensure demo user exists via Keycloak admin API or /register
$tinyPng = Join-Path $env:TEMP "tsh-seed-avatar.png"
[IO.File]::WriteAllBytes($tinyPng, [Convert]::FromBase64String("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="))

$demoUsers = @(
    @{ nom = "Amel Ben Salah";    email = "amel.owner@tsh.tn";     tel = "22111222"; pass = "Amel1234!";     role = "owner" },
    @{ nom = "Yasmine Chaabane";  email = "yasmine@tsh.tn";        tel = "22333444"; pass = "Yasmine1234!";  role = "student" },
    @{ nom = "Karim Transport";   email = "karim.move@tsh.tn";     tel = "22555666"; pass = "Karim1234!";    role = "transporter" },
    @{ nom = "Sami Gharbi";       email = "sami.coloc@tsh.tn";     tel = "22777888"; pass = "Sami1234!";     role = "student" }
)

foreach ($u in $demoUsers) {
    try {
        $null = curl.exe -s -o NUL -w "%{http_code}" -X POST "$BaseUrl/api/utilisateurs/register" `
            -F "nom=$($u.nom)" `
            -F "email=$($u.email)" `
            -F "telephone=$($u.tel)" `
            -F "password=$($u.pass)" `
            -F "role=$($u.role)" `
            -F "file=@$tinyPng;type=image/png"
        Write-Host "User ready: $($u.email) ($($u.role))" -ForegroundColor Green
    } catch {
        Write-Host "User skipped (already exists?): $($u.email)" -ForegroundColor Yellow
    }
}
Remove-Item $tinyPng -Force -ErrorAction SilentlyContinue

# 3. Acquire tokens
$ownerTok   = Get-Token "amel.owner@tsh.tn" "Amel1234!"
$studentTok = Get-Token "yasmine@tsh.tn" "Yasmine1234!"
$transTok   = Get-Token "karim.move@tsh.tn" "Karim1234!"

$ownerHeaders   = @{ Authorization = "Bearer $ownerTok";   "Content-Type" = "application/json" }
$studentHeaders = @{ Authorization = "Bearer $studentTok"; "Content-Type" = "application/json" }
$transHeaders   = @{ Authorization = "Bearer $transTok";   "Content-Type" = "application/json" }

# 4. Seed Housing listings (owner)
$logementIds = @()
$housingItems = @(
    @{
        title = "Studio moderne près d'ESPRIT"
        description = "Studio lumineux, meublé, fibre optique, proche campus et métro."
        type = "STUDIO"; city = "Ariana"; district = "Ghazela"
        address = "Rue des Jasmins, Ariana"; rent = 580; deposit = 580
        surface = 32; rooms = 1; available = $true
    },
    @{
        title = "Appartement S+2 à la Marsa"
        description = "Appartement calme pour 2 ou 3 étudiants, climatisation et balcon."
        type = "APARTMENT"; city = "La Marsa"; district = "Corniche"
        address = "Avenue Habib Bourguiba, La Marsa"; rent = 950; deposit = 950
        surface = 78; rooms = 3; available = $true
    }
)
foreach ($h in $housingItems) {
    try {
        $res = Invoke-RestMethod -Uri "$BaseUrl/api/logements" -Method POST -Headers $ownerHeaders -Body ($h | ConvertTo-Json)
        if ($res.id) { $logementIds += $res.id }
        Write-Host "Housing created: $($h.title)" -ForegroundColor Green
    } catch {
        Write-Host "Housing skipped: $($h.title) ($($_.Exception.Message))" -ForegroundColor Yellow
    }
}

# 5. Seed Marketplace furniture items (student & owner)
$furnitureItems = @(
    @{ titre = "Bureau étudiant bois massif"; description = "Très bon état, 120x60cm."; prix = 140; categorie = "BUREAU"; etat = "BON_ETAT"; typeOffre = "VENTE"; ville = "Ariana" },
    @{ titre = "Chaise ergonomique noire";    description = "Idéale pour les longues séances de code."; prix = 95; categorie = "BUREAU"; etat = "COMME_NEUF"; typeOffre = "VENTE"; ville = "Tunis" },
    @{ titre = "Mini-frigo 90L";              description = "Parfait pour studio étudiant."; prix = 280; categorie = "ELECTROMENAGER"; etat = "BON_ETAT"; typeOffre = "VENTE"; ville = "La Marsa" }
)
foreach ($m in $furnitureItems) {
    try {
        $null = Invoke-RestMethod -Uri "$BaseUrl/api/meubles/annonces" -Method POST -Headers $studentHeaders -Body ($m | ConvertTo-Json)
        Write-Host "Marketplace item created: $($m.titre)" -ForegroundColor Green
    } catch {
        Write-Host "Marketplace skipped: $($m.titre)" -ForegroundColor Yellow
    }
}

# 6. Seed Transport profile (transporter)
try {
    $tp = @{
        nom = "Karim Transport"
        ville = "Ariana"
        zones = "Ariana, Tunis, La Marsa"
        vehicule = "Fourgonnette Renault Kangoo"
        tarifHoraire = 45
        aidePortage = $true
        actif = $true
    }
    $null = Invoke-RestMethod -Uri "$BaseUrl/api/transports/profils" -Method POST -Headers $transHeaders -Body ($tp | ConvertTo-Json)
    Write-Host "Transport profile created: Karim Transport" -ForegroundColor Green
} catch {
    Write-Host "Transport profile skipped ($($_.Exception.Message))" -ForegroundColor Yellow
}

# 7. Seed Colocation announcement (student)
try {
    $coloc = @{
        titre = "Chambre dispo en S+2 à Ghazela"
        description = "Ambiance studieuse et conviviale, fibre optique incluse."
        ville = "Ariana"
        quartier = "Ghazela"
        loyerMensuel = 420
        placesDisponibles = 1
        type = "OFFRE"
    }
    $null = Invoke-RestMethod -Uri "$BaseUrl/api/colocations/annonces" -Method POST -Headers $studentHeaders -Body ($coloc | ConvertTo-Json)
    Write-Host "Colocation listing created: $($coloc.titre)" -ForegroundColor Green
} catch {
    Write-Host "Colocation skipped ($($_.Exception.Message))" -ForegroundColor Yellow
}

# 8. Summary of test accounts
Write-Host "`n=== SEED COMPLETE — TEST ACCOUNTS ===" -ForegroundColor Cyan
Write-Host "Admin       : admin@tsh.tn       / admin123"
Write-Host "Student     : etudiant@tsh.tn    / etudiant123"
Write-Host "Owner       : amel.owner@tsh.tn  / Amel1234!"
Write-Host "Student 2   : yasmine@tsh.tn     / Yasmine1234!"
Write-Host "Transporter : karim.move@tsh.tn  / Karim1234!"
Write-Host "Student 3   : sami.coloc@tsh.tn  / Sami1234!"
