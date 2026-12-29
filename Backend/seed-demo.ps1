param(
    [string]$KeycloakAdmin = 'admin',
    [string]$KeycloakAdminPassword = $env:KEYCLOAK_ADMIN_PASSWORD,
    [switch]$SansCatalogues
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
$keycloak = 'http://127.0.0.1:8085'
$realmAdmin = "$keycloak/admin/realms/tsh"
$userApi = 'http://localhost:8762/api/utilisateurs'
$transport = 'http://localhost:8769/api/transports'
$demoPassword = 'TshDemo2026!'

function Send-Json($method, $uri, $headers, $body) {
    $json = ConvertTo-Json -InputObject $body -Depth 6 -Compress
    Invoke-RestMethod -Method $method -Uri $uri -Headers $headers -TimeoutSec 20 `
        -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($json))
}

function Get-Token($realm, $client, $username, $password) {
    $response = Invoke-RestMethod -Method Post -TimeoutSec 20 -DisableKeepAlive `
        -Uri "$keycloak/realms/$realm/protocol/openid-connect/token" `
        -Body @{ grant_type = 'password'; client_id = $client; username = $username; password = $password }
    return @{ Authorization = "Bearer $($response.access_token)" }
}

if ([string]::IsNullOrWhiteSpace($KeycloakAdminPassword)) {
    $KeycloakAdminPassword = 'admin'
}
$adminHeaders = Get-Token 'master' 'admin-cli' $KeycloakAdmin $KeycloakAdminPassword
$roles = @{}
$existingRoles = Invoke-RestMethod -Uri "$realmAdmin/roles" -Headers $adminHeaders -TimeoutSec 20
foreach ($name in 'ROLE_USER', 'ROLE_PROPRIETAIRE', 'ROLE_TRANSPORTEUR') {
    if ($name -notin $existingRoles.name) {
        Send-Json Post "$realmAdmin/roles" $adminHeaders @{ name = $name } | Out-Null
    }
    $roles[$name] = Invoke-RestMethod -Uri "$realmAdmin/roles/$name" -Headers $adminHeaders -TimeoutSec 20
}

function Initialize-Account($email, $firstName, $lastName, $role) {
    $lookup = "$realmAdmin/users?username=$([uri]::EscapeDataString($email))&exact=true"
    $identity = Invoke-RestMethod -Uri $lookup -Headers $adminHeaders -TimeoutSec 20
    if (-not $identity) {
        Send-Json Post "$realmAdmin/users" $adminHeaders @{
            username = $email
            email = $email
            firstName = $firstName
            lastName = $lastName
            enabled = $true
            emailVerified = $true
            credentials = @(@{ type = 'password'; value = $demoPassword; temporary = $false })
        } | Out-Null
        $identity = Invoke-RestMethod -Uri $lookup -Headers $adminHeaders -TimeoutSec 20
    }

    $mapping = "$realmAdmin/users/$($identity.id)/role-mappings/realm"
    $assigned = Invoke-RestMethod -Uri "$mapping/composite" -Headers $adminHeaders -TimeoutSec 20
    if ($role -notin $assigned.name) {
        $roleInfo = $roles[$role]
        Send-Json Post $mapping $adminHeaders @(@{ id = $roleInfo.id; name = $roleInfo.name }) | Out-Null
    }
    $headers = Get-Token 'tsh' 'tsh-web' $email $demoPassword
    $profile = Invoke-RestMethod -Uri "$userApi/me" -Headers $headers -TimeoutSec 20
    if ($profile.email -ne $email -or $profile.role -ne $role) {
        throw "Le compte de demonstration $email ne correspond pas au profil attendu."
    }
    Write-Host "Compte disponible $email ($role)"
    return $headers
}

$students = @(
    (Initialize-Account 'etudiant1@demo.tsh.tn' 'Amira' 'Ben Salem' 'ROLE_USER')
    (Initialize-Account 'etudiant2@demo.tsh.tn' 'Youssef' 'Jaziri' 'ROLE_USER')
    (Initialize-Account 'etudiant3@demo.tsh.tn' 'Ines' 'Bouzid' 'ROLE_USER')
    (Initialize-Account 'etudiant4@demo.tsh.tn' 'Mehdi' 'Ayari' 'ROLE_USER')
    (Initialize-Account 'etudiant5@demo.tsh.tn' 'Sarah' 'Kefi' 'ROLE_USER')
)
Initialize-Account 'proprietaire1@demo.tsh.tn' 'Leila' 'Mansouri' 'ROLE_PROPRIETAIRE' | Out-Null
Initialize-Account 'proprietaire2@demo.tsh.tn' 'Karim' 'Trabelsi' 'ROLE_PROPRIETAIRE' | Out-Null
Initialize-Account 'proprietaire3@demo.tsh.tn' 'Nadia' 'Gharbi' 'ROLE_PROPRIETAIRE' | Out-Null

$carriers = @(
    @{ first = 'Sami'; last = 'Haddad'; city = 'Tunis'; zones = 'Tunis, Ariana, Ben Arous'; vehicle = 'Camionnette'; capacity = 6; rate = 45; helper = $true }
    @{ first = 'Marwa'; last = 'Ben Ali'; city = 'Ariana'; zones = 'Ariana, La Soukra, Raoued'; vehicle = 'Fourgon'; capacity = 11; rate = 65; helper = $true }
    @{ first = 'Walid'; last = 'Guesmi'; city = 'Sousse'; zones = 'Sousse, Monastir, Mahdia'; vehicle = 'Camion'; capacity = 18; rate = 95; helper = $true }
    @{ first = 'Rim'; last = 'Khelifi'; city = 'Sfax'; zones = 'Sfax, Sakiet Ezzit, Chihia'; vehicle = 'Pick-up'; capacity = 3; rate = 35; helper = $false }
)
$firstDay = (Get-Date).AddDays(2).ToString('yyyy-MM-dd')
$secondDay = (Get-Date).AddDays(4).ToString('yyyy-MM-dd')
$profiles = @()
for ($i = 0; $i -lt $carriers.Count; $i++) {
    $carrier = $carriers[$i]
    $number = $i + 1
    $headers = Initialize-Account "transporteur$number@demo.tsh.tn" $carrier.first $carrier.last 'ROLE_TRANSPORTEUR'
    $profile = Invoke-RestMethod -Uri "$transport/mon-profil" -Headers $headers -TimeoutSec 20
    if (-not $profile) {
        $profile = Send-Json Post "$transport/profils" $headers @{
            name = "$($carrier.first) $($carrier.last)"
            phone = "+2160000000$number"
            city = $carrier.city
            zones = $carrier.zones
            vehicle = $carrier.vehicle
            capacity = $carrier.capacity
            baseRate = $carrier.rate
            availability = 'Sur rendez-vous'
            helperIncluded = $carrier.helper
            description = 'Demenagements et transport de mobilier etudiant. Profil de demonstration.'
        }
    }
    $profiles += @{ id = $profile.id; headers = $headers; active = $profile.active }
    if (-not $profile.active) {
        continue
    }
    $planning = Invoke-RestMethod -Uri "$transport/mon-planning?from=$firstDay&to=$secondDay" -Headers $headers -TimeoutSec 20
    foreach ($date in $firstDay, $secondDay) {
        foreach ($time in '09:00', '11:00', '14:00', '16:00') {
            $slot = $planning.slots | Where-Object { $_.date -eq $date -and $_.time -eq $time }
            if (-not $slot) {
                Send-Json Put "$transport/mon-planning/creneaux" $headers @{ date = $date; time = $time; available = $true } | Out-Null
            }
        }
    }
}

$moves = @(
    @{ fromCity = 'Tunis'; toCity = 'Ariana'; volume = 'Trois cartons et un bureau'; budget = 80; carrier = 0; quote = 60 }
    @{ fromCity = 'Sousse'; toCity = 'Monastir'; volume = 'Un lit et deux valises'; budget = 110; carrier = 2; quote = 95 }
    @{ fromCity = 'Sfax'; toCity = 'Sakiet Ezzit'; volume = 'Une chaise et quatre cartons'; budget = 60; carrier = 3 }
    @{ fromCity = 'Ariana'; toCity = 'La Soukra'; volume = 'Une bibliotheque et un matelas'; budget = 90; carrier = 1; quote = 75 }
    @{ fromCity = 'Ben Arous'; toCity = 'Tunis'; volume = 'Deux valises et une commode'; budget = 70; carrier = 0 }
)
for ($i = 0; $i -lt $moves.Count; $i++) {
    $move = $moves[$i]
    $student = $students[$i]
    $carrier = $profiles[$move.carrier]
    if (-not $carrier.active) {
        continue
    }
    $notes = "Demonstration TSH - demande $($i + 1)"
    $requests = Invoke-RestMethod -Uri "$transport/demandes" -Headers $student -TimeoutSec 20
    $request = $requests | Where-Object { $_.own -and $_.notes -eq $notes } | Select-Object -First 1
    if (-not $request) {
        $request = Send-Json Post "$transport/demandes" $student @{
            fromCity = $move.fromCity; toCity = $move.toCity; date = $firstDay
            time = '09:00'; volumeDescription = $move.volume; budget = $move.budget
            notes = $notes; transporterId = $carrier.id
        }
    }
    if ($move.quote -and $request.status -eq 'OPEN' -and $request.date -eq $firstDay) {
        $offers = Invoke-RestMethod -Uri "$transport/offres" -Headers $carrier.headers -TimeoutSec 20
        $offer = $offers | Where-Object { $_.requestId -eq $request.id } | Select-Object -First 1
        if (-not $offer) {
            $offer = Send-Json Post "$transport/demandes/$($request.id)/offres" $carrier.headers @{
                price = $move.quote; requestRevision = $request.revision
                notes = 'Chargement et transport du mobilier.'
            }
        }
        if ($i -eq 1 -and $offer.status -eq 'PENDING') {
            Send-Json Post "$transport/reservations" $student @{ offerId = $offer.id; time = '09:00'; method = 'CASH' } | Out-Null
        }
    }
}
Write-Host 'Profils, disponibilites et demandes de transport charges.'

if (-not $SansCatalogues) {
    $compose = Join-Path $PSScriptRoot 'docker-compose.yml'
    $dbUser = $env:POSTGRES_USER
    if ([string]::IsNullOrWhiteSpace($dbUser)) {
        $dbUser = 'postgres'
    }
    $catalogs = @{
        'Housing' = 'microservices/Housing/demo-data.sql'
        'Colocation' = 'microservices/Colocation/src/main/resources/demo-colocation.sql'
    }
    foreach ($catalog in $catalogs.GetEnumerator()) {
        $schema = Get-Content (Join-Path $PSScriptRoot "microservices/$($catalog.Key)/src/main/resources/schema.sql") -Raw -Encoding UTF8
        $data = Get-Content (Join-Path $PSScriptRoot $catalog.Value) -Raw -Encoding UTF8
        $previousEncoding = $OutputEncoding
        try {
            $OutputEncoding = [Text.UTF8Encoding]::new($false)
            "$schema`n$data" | docker compose -f $compose exec -T postgres-user psql -U $dbUser -d tsh_users -v ON_ERROR_STOP=1
            if ($LASTEXITCODE -ne 0) {
                throw "Echec du chargement PostgreSQL pour $($catalog.Key)."
            }
        } finally {
            $OutputEncoding = $previousEncoding
        }
    }
    Write-Host 'Catalogues logement et colocation charges.'
}
