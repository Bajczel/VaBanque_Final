# Uruchamia Va Banque lokalnie: backend (Spring Boot, :8080) i frontend (Vite, :5173)
# w dwóch osobnych oknach, a potem otwiera przeglądarkę. Zamknięcie okna = zatrzymanie serwera.
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot

function Get-JavaMajor {
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java' }
    $line = cmd /c "`"$java`" -version 2>&1" | Select-Object -First 1
    if ($line -match 'version "(\d+)(?:\.(\d+))?') {
        # Java 8 reports "1.8.0_x", newer versions "21.0.x".
        if ($Matches[1] -eq '1') { return [int]$Matches[2] }
        return [int]$Matches[1]
    }
    return 0
}

# Java 8 from Oracle often comes first in PATH, so look for an installed JDK 21+ if needed.
if ((Get-JavaMajor) -lt 21) {
    $jdk = Get-ChildItem 'C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java', 'C:\Program Files\Microsoft' `
            -Directory -Filter 'jdk-2*' -ErrorAction SilentlyContinue |
        Sort-Object Name -Descending | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName }
}
if ((Get-JavaMajor) -lt 21) {
    Write-Host 'Brak JDK 21 lub nowszego. Zainstaluj: winget install EclipseAdoptium.Temurin.21.JDK' -ForegroundColor Red
    exit 1
}
if (-not (Get-Command npm.cmd -ErrorAction SilentlyContinue)) {
    Write-Host 'Brak Node.js. Zainstaluj: winget install OpenJS.NodeJS.LTS (potem otwórz terminal na nowo)' -ForegroundColor Red
    exit 1
}

if (-not (Test-Path (Join-Path $root 'frontend\node_modules'))) {
    Write-Host 'Pierwsze uruchomienie: instaluję zależności frontendu...'
    Push-Location (Join-Path $root 'frontend')
    npm install
    Pop-Location
}

# PostgreSQL (boards) runs in Docker, see docker-compose.yml.
if (-not (Get-Command docker -ErrorAction SilentlyContinue)) {
    Write-Host 'Brak Dockera (potrzebny do bazy danych). Zainstaluj: winget install Docker.DockerDesktop' -ForegroundColor Red
    exit 1
}
cmd /c 'docker info >nul 2>&1'
if ($LASTEXITCODE -ne 0) {
    $dockerDesktop = Join-Path $env:ProgramFiles 'Docker\Docker\Docker Desktop.exe'
    if (Test-Path $dockerDesktop) {
        Write-Host 'Uruchamiam Docker Desktop (pierwszy start może potrwać do minuty)...'
        Start-Process $dockerDesktop
    }
    $deadline = (Get-Date).AddSeconds(120)
    do {
        Start-Sleep -Seconds 3
        cmd /c 'docker info >nul 2>&1'
    } while ($LASTEXITCODE -ne 0 -and (Get-Date) -lt $deadline)
    if ($LASTEXITCODE -ne 0) {
        Write-Host 'Docker nie wystartował. Uruchom Docker Desktop ręcznie i spróbuj ponownie.' -ForegroundColor Red
        exit 1
    }
}
Write-Host 'Uruchamiam bazę danych (PostgreSQL w Dockerze)...'
cmd /c "docker compose -f `"$root\docker-compose.yml`" up -d --wait"
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Nie udało się uruchomić bazy danych (docker compose up).' -ForegroundColor Red
    exit 1
}

Write-Host "Java: $env:JAVA_HOME"
# Child windows inherit JAVA_HOME from this process.
Start-Process powershell -ArgumentList '-NoExit', '-Command',
    "`$host.UI.RawUI.WindowTitle = 'Va Banque - backend'; Set-Location '$root\backend'; .\mvnw.cmd spring-boot:run"
Start-Process powershell -ArgumentList '-NoExit', '-Command',
    "`$host.UI.RawUI.WindowTitle = 'Va Banque - frontend'; Set-Location '$root\frontend'; npm run dev"

Write-Host 'Uruchamiam serwery... przeglądarka otworzy się za chwilę (strona sama połączy się z backendem, gdy ten wstanie).'
Start-Sleep -Seconds 6
Start-Process 'http://localhost:5173'
