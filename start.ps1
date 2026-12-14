# Startar Jobtracker och öppnar webbläsaren när appen är redo.
# Stoppa appen med Ctrl+C i det här fönstret.

$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$Url = 'http://localhost:8080'

Write-Host ''
Write-Host '  Jobtracker' -ForegroundColor Cyan
Write-Host ''

# 1. Docker måste vara igång (databasen körs i en container)
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host '  Docker Desktop är inte igång. Starta Docker Desktop, vänta tills det står' -ForegroundColor Red
    Write-Host '  "Engine running", och kör sedan start.cmd igen.' -ForegroundColor Red
    Read-Host '  Tryck Enter för att stänga'
    exit 1
}

# 2. Körs appen redan? Öppna bara webbläsaren i så fall
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    Write-Host '  Något kör redan på port 8080 - öppnar webbläsaren.' -ForegroundColor Yellow
    Start-Process $Url
    exit 0
}

# 3. En lokal JWT-nyckel som sparas mellan omstarter, så att man förblir inloggad.
#    Filen .jwt-secret checkas aldrig in i Git.
$secretFile = Join-Path $PSScriptRoot '.jwt-secret'
if (-not (Test-Path $secretFile)) {
    $bytes = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    Set-Content -Path $secretFile -Value ([Convert]::ToBase64String($bytes)) -NoNewline
    Write-Host '  Skapade en lokal JWT-nyckel (.jwt-secret).'
}
$env:JWT_SECRET = (Get-Content $secretFile -Raw).Trim()

# 4. Öppna webbläsaren automatiskt när appen svarar (körs i bakgrunden)
Start-Job -ArgumentList $Url -ScriptBlock {
    param($Url)
    for ($i = 0; $i -lt 150; $i++) {
        try {
            $health = Invoke-RestMethod "$Url/actuator/health" -TimeoutSec 2
            if ($health.status -eq 'UP') { Start-Process $Url; return }
        } catch { }
        Start-Sleep -Seconds 2
    }
} | Out-Null

Write-Host '  Startar appen... webbläsaren öppnas automatiskt när den är klar.'
Write-Host '  Stoppa med Ctrl+C.'
Write-Host ''

# 5. Starta appen. Databasen startas automatiskt via compose.yaml.
& .\mvnw.cmd spring-boot:run
