# Va Banque

Wieloosobowa gra quizowa w stylu teleturnieju Va Banque: backend Spring Boot (WebSocket/STOMP) + frontend React.

## Wymagania

| Narzędzie | Wersja | Instalacja (PowerShell) |
|---|---|---|
| JDK | 21+ | `winget install EclipseAdoptium.Temurin.21.JDK` |
| Node.js | 22 LTS | `winget install OpenJS.NodeJS.LTS` |
| Docker Desktop | aktualny | `winget install Docker.DockerDesktop` (baza danych PostgreSQL działa w kontenerze) |

Maven nie jest potrzebny: backend ma Maven Wrapper (`backend/mvnw.cmd`), który sam pobiera właściwą wersję.

Po instalacji zamknij i otwórz terminal na nowo, żeby widział nowe programy.

## Uruchomienie

**Najprościej:** kliknij dwukrotnie `start-dev.cmd` w katalogu projektu.
Skrypt w razie potrzeby uruchomi Docker Desktop i bazę danych, potem otworzy dwa okna (backend i frontend),
a po chwili przeglądarkę z http://localhost:5173.
Pierwsze uruchomienie trwa dłużej, bo pobierane są zależności i obraz bazy.

**Ręcznie** (polecenia z katalogu projektu):

```powershell
# Baza danych
docker compose up -d

# Terminal 1 – backend, port 8080 (gotowy, gdy pojawi się "Started VaBanqueApplication")
cd backend
.\mvnw.cmd spring-boot:run

# Terminal 2 – frontend, port 5173
cd frontend
npm install      # tylko za pierwszym razem
npm run dev
```

Zatrzymanie: `Ctrl+C` w oknie serwera albo zamknięcie okna.

Jeśli backend zgłasza błąd wersji Javy (np. `release version 21 not supported` albo `UnsupportedClassVersionError`),
terminal używa starszej Javy. Wskaż JDK 21 przed uruchomieniem (`start-dev.cmd` robi to sam):

```powershell
$env:JAVA_HOME = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Filter 'jdk-21*' | Select-Object -First 1).FullName
```
