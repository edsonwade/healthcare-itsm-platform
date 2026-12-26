#Requires -Version 7.2
<#
  Faz tudo do redesign, por ordem, e para no primeiro erro:
    dependencias -> formatar -> validar -> testar -> compilar -> reiniciar a aplicacao.
  Uso, na raiz do projeto:  pwsh redesign.ps1
  Tudo o que aparece no ecra fica tambem em redesign.log.
#>
$ErrorActionPreference = 'Stop'
$frontend = Join-Path $PSScriptRoot 'frontend'
$log = Join-Path $PSScriptRoot 'redesign.log'
Set-Content $log "Inicio: $(Get-Date -Format s)"

function Invoke-Step([string]$Nome, [string[]]$NpmArgs) {
    Write-Host "`n=== $Nome ===" -ForegroundColor Cyan
    Add-Content $log "`n=== $Nome ==="
    npm --prefix $frontend @NpmArgs 2>&1 | Tee-Object -FilePath $log -Append
    if ($LASTEXITCODE -ne 0) {
        Write-Host "`nFALHOU: $Nome. O erro esta em $log" -ForegroundColor Red
        exit 1
    }
}

Invoke-Step 'Instalar dependencias' @('install')
Invoke-Step 'Formatar o codigo' @('run', 'format')
Invoke-Step 'Verificar formato' @('run', 'format:check')
Invoke-Step 'Lint' @('run', 'lint')
Invoke-Step 'Tipos' @('run', 'typecheck')
Invoke-Step 'Testes' @('run', 'test', '--', '--silent')
Invoke-Step 'Compilar' @('run', 'build')

# O servidor tambem mudou (a lista passa a enviar as colunas do EasyVista). Precisa do Docker ligado.
Write-Host "`n=== Testar o servidor (demora) ===" -ForegroundColor Cyan
Add-Content $log "`n=== Testar o servidor ==="
& (Join-Path $PSScriptRoot 'backend/mvnw.cmd') -f (Join-Path $PSScriptRoot 'backend/pom.xml') -B -U verify 2>&1 |
    Tee-Object -FilePath $log -Append
if ($LASTEXITCODE -ne 0) {
    Write-Host "`nFALHOU: Testar o servidor. O erro esta em $log" -ForegroundColor Red
    exit 1
}

Write-Host "`n=== Reiniciar a aplicacao ===" -ForegroundColor Cyan
# Sem Tee-Object: este passo mostra a password inicial, que nao deve ir para o ficheiro.
& (Join-Path $PSScriptRoot 'infrastructure/demo.ps1')

Add-Content $log "`nTUDO OK: $(Get-Date -Format s)"
Write-Host "`nTUDO OK. Abre http://localhost:8080 e carrega em Ctrl+F5." -ForegroundColor Green
