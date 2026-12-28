# Exécuter dans deux terminaux, une fois sans option et une fois avec -Serveur.
param([switch]$Serveur, [string]$Stripe = 'stripe')
$ErrorActionPreference = 'Stop'
$ancienMode = $env:PAYMENT_MODE
$ancienneCle = $env:STRIPE_API_KEY
$ancienSecret = $env:STRIPE_WEBHOOK_SECRET
Push-Location $PSScriptRoot
try {
    if ($Stripe -eq 'stripe' -and !(Get-Command stripe -ErrorAction SilentlyContinue)) {
        $Stripe = Join-Path $env:LOCALAPPDATA 'TSH/stripe-cli/stripe.exe'
    }
    if (!(Get-Command $Stripe -ErrorAction SilentlyContinue)) { throw 'Indiquer Stripe CLI avec -Stripe.' }
    $cle = $env:STRIPE_SECRET_KEY
    if (!$cle -and (Test-Path -LiteralPath './stripe.local')) {
        $cle = Get-Content -LiteralPath './stripe.local' |
            Where-Object { $_ -match '^STRIPE_SECRET_KEY=' } |
            Select-Object -Last 1
        $cle = ("$cle" -replace '^STRIPE_SECRET_KEY=', '').Trim()
    }
    if ($cle -notmatch '^sk_test_') { throw 'Stripe exige une cle de test dans stripe.local.' }
    $env:STRIPE_API_KEY = $cle
    if ($Serveur) {
        $secret = & $Stripe listen --print-secret 2>$null |
            Where-Object { $_ -match '^whsec_\w+$' } | Select-Object -First 1
        if (!$secret) { throw 'Relais Stripe inaccessible.' }
        $env:STRIPE_WEBHOOK_SECRET = $secret
        $env:PAYMENT_MODE = 'STRIPE'
        $maven = Get-Command mvn.cmd -ErrorAction SilentlyContinue
        if (!$maven) {
            $maven = Get-ChildItem "$HOME/.m2/wrapper/dists/apache-maven-3.*/**/*/bin/mvn.cmd" -ErrorAction SilentlyContinue |
                Sort-Object LastWriteTime -Descending | Select-Object -First 1
        }
        if (!$maven) { throw 'Installer Maven 3 dans le PATH.' }
        $commande = if ($maven.Source) { $maven.Source } else { $maven.FullName }
        & $commande spring-boot:run
    } else {
        & $Stripe listen --events checkout.session.completed,checkout.session.expired `
            --forward-to http://localhost:8083/api/paiements/stripe/webhook 2>&1 |
            ForEach-Object { $_.ToString() -replace '(whsec_|sk_test_)\S+', '[masque]' }
    }
    if ($LASTEXITCODE -ne 0) { throw 'Le processus de test a echoue.' }
} finally {
    Pop-Location
    $env:PAYMENT_MODE = $ancienMode
    $env:STRIPE_API_KEY = $ancienneCle
    $env:STRIPE_WEBHOOK_SECRET = $ancienSecret
}
