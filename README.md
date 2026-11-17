# Leveringsplanlægger

SEP3-semesterprojekt, VIA Software Engineering, 3. semester.

Leveringskoordinering for en hvidevareforhandler med flere lagre. Disponenter
opretter ordrer og tildeler chauffører, chauffører flytter status fra telefonen
og registrerer hvem der modtog varen, og hver ændring logges med aktør og
tidsstempel.

## Arkitektur

Tre processer og én database. Alle skrivninger går gennem samme vej.

```
Blazor WebAssembly (C#)
        |  REST (JSON) og SignalR (push til disponenter)
ASP.NET Core app-server (C#)
        |  gRPC
Spring Boot domæneserver (Java)
        |  JPA
PostgreSQL
```

Java ejer databasen inklusive brugere og sessioner, og håndhæver statusmaskine,
ejerskab og lagerregler i samme transaktion som skrivningen. C# ejer
session-cookien, REST-kontrakten, dashboard-tallene og SignalR-hubben.

Begrundelserne står i `docs/projektbeskrivelse.md` afsnit 6.

## Start hele systemet med Docker

Kræver kun Docker.

```bash
docker compose -f docker/docker-compose.yml up --build
```

Åbn http://localhost:5049, når loggen fra `domain` skriver
`gRPC-server lytter på port 9090` (første build tager nogle minutter).

Er port 5432 allerede optaget af en lokal PostgreSQL, så vælg en anden port
til databasen: `DB_PORT=55432 docker compose -f docker/docker-compose.yml up --build`.

Stop og slet data igen med `docker compose -f docker/docker-compose.yml down -v`.

### Demo-brugere

Alle har adgangskoden `demo123`. Brugerne og data er opdigtede og lægges ind
af `domain/src/main/java/dk/via/sep3/delivery/seed/DemoDataSeeder.java`,
første gang domæneserveren starter mod en tom database.

| Brugernavn | Navn | Rolle | Lager |
|---|---|---|---|
| `disponent` | Mette Holm | Disponent | alle |
| `ali` | Ali Hassan | Chauffør | lager-aarhus |
| `jonas` | Jonas Berg | Chauffør | lager-aarhus |
| `omar` | Omar Farah | Chauffør | lager-vejle |
| `sofie` | Sofie Lund | Chauffør | lager-vejle |

## Start uden Docker (udvikling)

| Værktøj | Version |
|---|---|
| Java (JDK) | 21 eller nyere |
| Maven | 3.9 |
| .NET SDK | 10 |
| PostgreSQL | 16 eller nyere |

1. Database: `docker compose -f docker/docker-compose.yml up -d db`, eller lokalt:
   `psql -d postgres -c "CREATE ROLE delivery LOGIN PASSWORD 'delivery'"` og
   `createdb -O delivery delivery`.
2. Domæneserver: `cd domain && mvn spring-boot:run`. Tabellerne oprettes af Hibernate.
3. App-server og klient: `cd bff && dotnet run`. Åbn http://localhost:5049.

Har du en database fra proof of concept, så slet tabellerne først. Skemaet er ændret.

### Porte

| Proces | Port | Protokol |
|---|---|---|
| Blazor-klient og app-server | 5049 | HTTP: REST og SignalR |
| Domæneserver | 9090 | gRPC, kun internt i Docker |
| PostgreSQL | 5432 | |

## REST-kontrakt

Alle kald undtagen login kræver session-cookien `sid`, som app-serveren sætter
ved login. Cookien er `HttpOnly` og `SameSite=Strict`.

| Metode | Sti | Hvem | Hvad |
|---|---|---|---|
| POST | `/api/auth/login` | alle | `{ "username", "password" }`, sætter cookien |
| POST | `/api/auth/logout` | alle | sletter sessionen |
| GET | `/api/auth/me` | alle | den indloggede bruger |
| GET | `/api/orders?status=PENDING&warehouse=lager-aarhus` | begge | ordrelisten, filtre er valgfrie. En chauffør får kun egne |
| POST | `/api/orders` | disponent | ny ordre med varelinjer, lageret tjekkes |
| GET | `/api/orders/{id}` | begge | ordren og tidslinjen |
| GET | `/api/orders/{id}/transitions` | begge | tilladte overgange for din rolle |
| POST | `/api/orders/{id}/transition` | begge | `{ "toStatus", "expectedVersion", "receivedBy" }` |
| POST | `/api/orders/{id}/assign` | disponent | `{ "driverId", "expectedVersion" }` |
| GET | `/api/stock` | disponent | lagerbeholdning pr. lager |
| GET | `/api/drivers` | disponent | alle chauffører |
| POST | `/api/drivers/{id}/deactivate` | disponent | deaktivér, log ud og frigiv ordrer |
| GET | `/api/dashboard` | disponent | utildelte, forsinkede og belastning pr. chauffør |

Fejl fra Java oversættes til HTTP:

| Java (gRPC) | HTTP | Eksempel |
|---|---|---|
| UNAUTHENTICATED | 401 | ingen session, udløbet eller deaktiveret |
| PERMISSION_DENIED | 403 | chauffør på en andens ordre, forkert rolle |
| INVALID_ARGUMENT | 400 | levering uden modtagerens navn |
| NOT_FOUND | 404 | ukendt ordre |
| FAILED_PRECONDITION | 422 | ulovlig overgang, for lidt på lager, chauffør fra forkert lager |
| ABORTED | 409 | forældet version, nogen ændrede ordren imens |

### Live-opdatering

Disponentens browser forbinder til SignalR-hubben `/hubs/orders`. Kun
disponenter kommer ind. Efter hver lykkedes skrivning (statusskift, tildeling,
ny ordre, deaktivering) sender app-serveren beskeden `OrderChanged` med ordren,
og tavlen og dashboardet henter sig selv igen.

## Test

```bash
cd domain
mvn test
```

46 JUnit-test mod en H2-database i hukommelsen, ingen PostgreSQL nødvendig:
statusmaskinen og rollerne, login og udløb af sessioner, deaktivering,
ejerskab (også over gRPC), lagertjek, tildelingsreglen, filtre og samtidige
skrivninger (præcis én lykkes, præcis én hændelse).

## Bevidst afgrænset

- F15, offline-tilstand for chauffører, er "får ikke" i kravene.
- Sessions-id'et i cookien signeres ikke med HMAC. Det er 256 tilfældige bit,
  og Java slår det op på hvert kald, så en signatur tilføjer ikke sikkerhed.
- Rate limit på login er ikke bygget.
- En annulleret ordre lægger ikke varerne tilbage på lageret.
- Hibernate opretter tabellerne. Migreringer med Flyway er ikke brugt.

## Mapper

| Mappe | Sprog | Indhold |
|---|---|---|
| `client/` | C# | Blazor WebAssembly: login, disponentens tavle og chaufførens visning |
| `bff/` | C# | ASP.NET Core app-server: REST, session-cookie, dashboard og SignalR |
| `domain/` | Java | Spring Boot domæneserver: gRPC, JPA, regler og test |
| `proto/` | | Den delte gRPC-kontrakt |
| `docker/` | | docker-compose for hele systemet |
| `docs/` | | Krav, projektbeskrivelse, arkitektur og skærmbilleder |

## Regler i projektet

- Både Java og C# skal bruges. Det er krav 5 og kan ikke laves om.
- Statusmaskine, ejerskabstjek og lagerregler ligger i Java. De dubleres ikke i C#.
- Ingen kode genbruges fra `reference/`. Kun idé, datamodel og forretningsregler.
- Kontrakt først: `.proto` og REST-kontrakten skrives før implementering.
- Fravalgt og genoptages ikke: RabbitMQ, GraphQL, .NET MAUI, SMS og e-mail,
  ruteoptimering, ERP-integration.

## Proces

Scrum med sprints på to uger. Backlog, sprint backlog og burndown føres som
GitHub Issues og GitHub Projects i dette repo, så proces og kode ligger samme sted.

## Leverancer

| Fil | Indhold |
|---|---|
| `github.txt` | Link til dette repo (krav 14) |
| `demo.txt` | Link til demovideo, højst 3 minutter (krav 15) |

Alle 15 krav står i `docs/sep3-krav.md`.

## Referencemateriale

Dokumentationen for det eksisterende system i samme domæne er ZNG's materiale
og ligger derfor **ikke** i dette repo. Den findes kun lokalt i
`~/Downloads/sep3-reference-lokal/jlr-architecture`.

Kun idé, datamodel og forretningsregler genbruges. Ingen kode.
