#Requires -Version 7.2
<#
  Test run with invented data.
    pwsh infrastructure/demo.ps1          create the test settings and start
    pwsh infrastructure/demo.ps1 -Apagar  remove the test stack, its data and its settings
  Uses only its own files (infrastructure/.env, secrets/demo-jwt.pem) and the compose project
  "pitscc-demo": the root .env and the real database are never touched.
#>
param([switch]$Apagar)
$ErrorActionPreference = 'Stop'

$envFile = Join-Path $PSScriptRoot '.env'
$keyFile = Join-Path $PSScriptRoot 'secrets/demo-jwt.pem'
$compose = @('compose', '--env-file', $envFile,
    '-f', (Join-Path $PSScriptRoot 'docker-compose.yml'),
    '-f', (Join-Path $PSScriptRoot 'docker-compose.demo.yml'))

function New-Random { [Convert]::ToBase64String([Security.Cryptography.RandomNumberGenerator]::GetBytes(24)) }

if ($Apagar) {
    if (-not (Test-Path $envFile)) { Write-Host 'Nada para apagar.'; return }
    docker @compose down -v
    if ($LASTEXITCODE -ne 0) { throw 'O Docker falhou: nada foi apagado.' }
    Remove-Item -LiteralPath $envFile, $keyFile
    Write-Host 'Teste apagado.'
    return
}

if (-not (Test-Path $envFile)) {
    Set-Content $envFile @(
        'POSTGRES_DB=pitscc'
        'POSTGRES_USER=pitscc_app'
        "POSTGRES_PASSWORD=$(New-Random)"
        'APP_BOOTSTRAP_OWNER_USERNAME=demo-owner'
        "APP_BOOTSTRAP_OWNER_PASSWORD=$(New-Random)"
        'APP_JWT_KEY_FILE=./secrets/demo-jwt.pem'
    )
}
if (-not (Test-Path $keyFile)) {
    New-Item -ItemType Directory -Force (Split-Path $keyFile) | Out-Null
    $curve = [Security.Cryptography.ECCurve+NamedCurves]::nistP256
    [Security.Cryptography.ECDsa]::Create($curve).ExportPkcs8PrivateKeyPem() |
        Set-Content -Encoding ascii $keyFile
}

docker @compose up -d --build
if ($LASTEXITCODE -ne 0) { throw 'O Docker falhou: copia o erro acima.' }

$initial = (Get-Content $envFile | Where-Object { $_ -like 'APP_BOOTSTRAP_OWNER_PASSWORD=*' }) -replace '^[^=]+=', ''
Write-Host ''
Write-Host 'Abre:        http://localhost:8080'
Write-Host 'Utilizador:  demo-owner'
Write-Host "Password:    $initial   (a do primeiro login; a aplicacao pede uma nova)"
