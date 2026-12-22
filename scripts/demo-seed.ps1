<#
.SYNOPSIS
  Prepare un jeu de donnees de demonstration cliquable pour OliveSmart.

.DESCRIPTION
  Cree (ou reutilise) un compte multi-roles, une exploitation, une parcelle
  avec profil agronomique, une sonde et une mesure fraiche, puis demande une
  recommandation d'irrigation. A la fin, la file de validation de l'agronome
  contient une ligne reellement actionnable (boutons Tracabilite / Decider).

  Le script est idempotent : relance-le autant de fois que necessaire, il
  reutilise le compte existant et ajoute seulement ce qui manque.

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1

.EXAMPLE
  powershell -ExecutionPolicy Bypass -File .\scripts\demo-seed.ps1 -BaseUrl http://localhost:8080
#>
[CmdletBinding()]
param(
  [string]$BaseUrl    = 'http://localhost:8080',
  [string]$Email      = 'demo.prof@olivesmart.ma',
  [string]$Password   = 'DemoOLIVE2026!',
  [string]$FullName   = 'Compte Demonstration',
  [string]$FarmName   = 'Exploitation Demo',
  [string]$ParcelName = 'Parcelle Demo'
)

$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)

function Invoke-Api {
  param(
    [Parameter(Mandatory)][string]$Method,
    [Parameter(Mandatory)][string]$Path,
    [object]$Body,
    [string]$Token,
    [switch]$AllowFailure
  )
  $curlArgs = @('-s', '-m', '90', '-X', $Method, "$BaseUrl$Path", '-H', 'Accept: application/json')
  if ($Token) { $curlArgs += @('-H', "Authorization: Bearer $Token") }
  $file = $null
  if ($null -ne $Body) {
    $file = Join-Path $env:TEMP ("olive-body-{0}.json" -f [guid]::NewGuid())
    [System.IO.File]::WriteAllText($file, ($Body | ConvertTo-Json -Depth 6 -Compress), $Utf8)
    $curlArgs += @('-H', 'Content-Type: application/json', '--data-binary', "@$file")
  }
  try {
    $raw  = & curl.exe @curlArgs
    $code = $LASTEXITCODE
  } finally {
    if ($file -and (Test-Path $file)) { Remove-Item $file -Force -ErrorAction SilentlyContinue }
  }
  $parsed = $null
  if ($raw) { try { $parsed = $raw | ConvertFrom-Json } catch { $parsed = $raw } }
  if (-not $AllowFailure -and ($code -ne 0 -or $null -eq $parsed)) {
    throw "Appel $Method $Path a echoue (curl=$code) : $raw"
  }
  return $parsed
}

function Write-Step { param([string]$Message) Write-Host "  -> $Message" -ForegroundColor DarkGray }

Write-Host 'OliveSmart - preparation du jeu de demonstration' -ForegroundColor Cyan
Write-Host "Gateway : $BaseUrl"

# 1. Compte ---------------------------------------------------------------
Write-Host "[1/6] Compte $Email"
$auth = Invoke-Api -Method POST -Path '/api/v1/auth/login' -Body @{ email = $Email; password = $Password } -AllowFailure
if (-not $auth.accessToken) {
  $auth = Invoke-Api -Method POST -Path '/api/v1/auth/register' -Body @{
    email    = $Email
    password = $Password
    fullName = $FullName
    roles    = @('EXPLOITANT', 'AGRONOME', 'PLANIFICATEUR', 'ML_ENGINEER', 'ADMIN')
  }
  Write-Step 'compte cree'
} else {
  Write-Step 'compte existant reutilise'
}
$token  = $auth.accessToken
$userId = $auth.user.id
Write-Step "roles : $($auth.user.roles -join ', ')"

# 2. Exploitation --------------------------------------------------------
Write-Host '[2/6] Exploitation'
$farms = @(Invoke-Api -Method GET -Path '/api/v1/farms' -Token $token)
$farm  = $farms | Where-Object { $_.ownerId -eq $userId -and $_.name -eq $FarmName } | Select-Object -First 1
if (-not $farm) { $farm = $farms | Where-Object { $_.ownerId -eq $userId } | Select-Object -First 1 }
if (-not $farm) {
  $farm = Invoke-Api -Method POST -Path '/api/v1/farms' -Token $token -Body @{
    name    = $FarmName
    region  = 'Meknes'
    ownerId = $userId
  }
  Write-Step "exploitation creee ($($farm.id))"
} else {
  Write-Step "exploitation reutilisee ($($farm.name))"
}
$farmId = $farm.id

# 3. Parcelle ------------------------------------------------------------
Write-Host '[3/6] Parcelle'
$parcels = @(Invoke-Api -Method GET -Path "/api/v1/parcels?farmId=$farmId" -Token $token -AllowFailure)
$parcel  = $parcels | Where-Object { $_.name -eq $ParcelName } | Select-Object -First 1
if (-not $parcel) {
  $parcel = Invoke-Api -Method POST -Path "/api/v1/parcels?farmId=$farmId" -Token $token -Body @{
    name         = $ParcelName
    areaHa       = 1.5
    variety      = 'Picholine marocaine'
    soilTexture  = 'LIMONEUSE'
    tawMm        = 80
    rootDepthMm  = 800
    kc           = 0.65
    plantingYear = 2015
  }
  Write-Step "parcelle creee ($($parcel.id))"
} else {
  Write-Step "parcelle reutilisee ($($parcel.name))"
}
$parcelId = $parcel.id

$profile = Invoke-Api -Method GET -Path "/api/v1/parcels/$parcelId/profile" -Token $token -AllowFailure
if ($profile -and $profile.rawMm) {
  Write-Step "profil agro : RAW=$($profile.rawMm) mm, D*=$($profile.triggerDeficitMm) mm"
}

# 4. Sonde + mesure fraiche ---------------------------------------------
Write-Host '[4/6] Sonde et mesure'
$sensors = @(Invoke-Api -Method GET -Path "/api/v1/sensors?parcelId=$parcelId" -Token $token -AllowFailure)
$sensor  = $sensors | Where-Object { $_.serial -eq 'SEN-DEMO-01' } | Select-Object -First 1
if (-not $sensor) {
  $sensor = Invoke-Api -Method POST -Path '/api/v1/sensors' -Token $token -Body @{
    parcelId = $parcelId
    serial   = 'SEN-DEMO-01'
    type     = 'HUMIDITE_SOL'
    depthCm  = 30
  }
  Write-Step "sonde creee ($($sensor.id))"
} else {
  Write-Step "sonde reutilisee ($($sensor.serial))"
}

$reading = Invoke-Api -Method POST -Path "/api/v1/sensors/$($sensor.id)/readings" -Token $token -Body @{
  measuredAt   = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ssZ')
  humidityPct  = 24.5
  temperatureC = 21.0
}
Write-Step "mesure fraiche : $($reading.humidityPct) % d'humidite"

# 5. Recommandation ------------------------------------------------------
Write-Host '[5/6] Recommandation d''irrigation'
$recos   = @(Invoke-Api -Method GET -Path "/api/v1/irrigation/recommendations?parcelId=$parcelId" -Token $token -AllowFailure)
$pending = $recos | Where-Object { $_.status -eq 'EN_ATTENTE_VALIDATION' } | Select-Object -First 1
if ($pending) {
  $reco = $pending
  Write-Step "recommandation deja en attente ($($reco.doseMm) mm)"
} else {
  $reco = Invoke-Api -Method POST -Path '/api/v1/irrigation/recommendations' -Token $token -Body @{
    parcelId    = $parcelId
    horizonDays = 7
  }
  Write-Step "recommandation generee : $($reco.doseMm) mm ($($reco.status))"
}

# 6. Resume --------------------------------------------------------------
Write-Host '[6/6] Termine' -ForegroundColor Green
Write-Host ''
Write-Host 'Connexion sur http://localhost:3000/login' -ForegroundColor Cyan
Write-Host ("  e-mail       : {0}" -f $Email)
Write-Host ("  mot de passe : {0}" -f $Password)
Write-Host ''
Write-Host 'Elements disponibles :'
Write-Host ("  exploitation   : {0}" -f $farmId)
Write-Host ("  parcelle       : {0}" -f $parcelId)
Write-Host ("  sonde          : {0}" -f $sensor.id)
Write-Host ("  reco a valider : {0} ({1} mm, statut {2})" -f $reco.id, $reco.doseMm, $reco.status)
Write-Host ''
Write-Host 'Etapes a cliquer dans l''application :' -ForegroundColor Yellow
Write-Host '  /exploitant    -> onglet Parcelle -> "Demander une recommandation"'
Write-Host '  /agronome      -> ligne EN_ATTENTE_VALIDATION -> "Decider" puis "Tracabilite"'
Write-Host '  /exploitant    -> onglet Recommandations -> "Declarer"'
Write-Host '  /planificateur -> planning 3 / 7 / 14 jours'
