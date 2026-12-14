# Startar Jobtracker och öppnar webbläsaren när appen är redo.
# Stoppa appen med Ctrl+C i det här fönstret.

Set-Location $PSScriptRoot
$Url = 'http://localhost:8080'

function Stop-WithMessage($text) {
    Write-Host ''
    Write-Host "  $text" -ForegroundColor Red
    Write-Host ''
    Read-Host '  Tryck Enter för att stänga'
    exit 1
}

try {
    Write-Host ''
    Write-Host '  Jobtracker' -ForegroundColor Cyan
    Write-Host ''

    # 1. Docker måste vara installerat och igång (databasen körs i en container)
    if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
        Stop-WithMessage 'Hittar inte kommandot "docker". Är Docker Desktop installerat?'
    }
    # Dockers utskrifter fångas upp så att de inte tolkas som fel av PowerShell
    $null = & docker info 2>&1
    if ($LASTEXITCODE -ne 0) {
        Stop-WithMessage 'Docker Desktop är inte igång. Starta det, vänta på "Engine running" och kör start.cmd igen.'
    }

    # 2. Körs appen redan? Öppna bara webbläsaren i så fall
    if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
        Write-Host '  Något kör redan på port 8080 - öppnar webbläsaren.' -ForegroundColor Yellow
        Start-Process $Url
        Start-Sleep -Seconds 2
        exit 0
    }

    # 3. En lokal JWT-nyckel som sparas mellan omstarter, så att man förblir inloggad.
    #    Filen .jwt-secret checkas aldrig in i Git.
    $secretFile = Join-Path $PSScriptRoot '.jwt-secret'
    if (-not (Test-Path $secretFile)) {
        $bytes = New-Object byte[] 32
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        Set-Content -Path $secretFile -Value ([Convert]::ToBase64String($bytes))
        Write-Host '  Skapade en lokal JWT-nyckel (.jwt-secret).'
    }
    $env:JWT_SECRET = (Get-Content $secretFile -Raw).Trim()

    # 4. Öppna webbläsaren automatiskt när appen svarar (körs i bakgrunden)
    $null = Start-Job -ArgumentList $Url -ScriptBlock {
        param($Url)
        for ($i = 0; $i -lt 150; $i++) {
            try {
                $health = Invoke-RestMethod "$Url/actuator/health" -TimeoutSec 2
                if ($health.status -eq 'UP') { Start-Process $Url; return }
            } catch { }
            Start-Sleep -Seconds 2
        }
    }

    Write-Host '  Startar appen... webbläsaren öppnas automatiskt när den är klar.'
    Write-Host '  Första gången tar det någon minut. Stoppa med Ctrl+C.'
    Write-Host ''

    # 5. Starta appen. Databasen startas automatiskt via compose.yaml.
    & .\mvnw.cmd spring-boot:run
    if ($LASTEXITCODE -ne 0) {
        Stop-WithMessage 'Appen avslutades med ett fel. Läs meddelandena ovanför (sök efter ERROR).'
    }
}
catch {
    Stop-WithMessage "Oväntat fel: $($_.Exception.Message)"
}
