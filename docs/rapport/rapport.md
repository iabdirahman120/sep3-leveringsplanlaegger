# Abstract

This report describes Leveringsplanlæggeren, a distributed system for coordinating deliveries at a home appliance retailer with several warehouses. Dispatchers create orders, check stock and assign drivers. Drivers move each order through its delivery statuses from a phone and record who received the goods. Every change is stored as an event that cannot be edited afterwards.

The system consists of three processes: a Blazor WebAssembly client and an ASP.NET Core application server written in C#, and a Spring Boot domain server written in Java, which owns a PostgreSQL database. The browser communicates with the application server through REST and SignalR, and the application server calls the domain server through gRPC.

The central design decision is that the rules for an order's life cycle are enforced in one place, the Java domain server, in the same transaction as the write. An optimistic lock in the form of a version number follows the order through all three processes. As a result, two simultaneous changes to the same order lead to exactly one write and one event, and a deactivated user is rejected on the next request. Both properties are covered by automated tests, and all 46 tests pass.

The project was carried out by one student using Scrum. The report also describes where the process deviated from the plan and what was learned from it.

# 1. Indledning

En dansk forhandler af hvidevarer leverer fra flere lagre med sine egne chauffører. I dag koordineres leveringerne i delte opgavelister, hvor hver levering er én linje, der krydses af. Det giver tre problemer i hverdagen (Projektbeskrivelse, afsnit 1):

- **Ingen historik.** Når en levering mislykkes, bliver opgaven bare oprettet igen, og det første forsøg forsvinder.
- **Intet ejerskab.** Bagefter kan ingen se, hvem der flyttede en ordre, eller hvem der kvitterede for varen.
- **Intet overblik.** Disponenten opdager først en forsinkelse, når kunden ringer.

Løsningen er udviklet gennem ZNG til brug hos en virksomhed. Jeg har selv udviklet hele systemet, fra krav og arkitektur til kode og test. Systemet er bygget fra bunden i Java og C#, og alle data i systemet, rapporten og videoen er opdigtede.

**Problemformulering.** Hvordan kan der udvikles et distribueret system i Java og C#, hvor reglerne for en leveringsordres livscyklus håndhæves ét sted og ikke kan omgås, heller ikke når flere brugere arbejder på den samme ordre på samme tid fra hver sin enhed?

Til problemformuleringen hører fire underspørgsmål: hvor reglerne skal ligge (afsnit 3), hvilken kommunikationsform der passer til hvert led (afsnit 4), hvordan samtidige ændringer håndteres (afsnit 3 og 6), og hvordan en brugers adgang kan lukkes med det samme (afsnit 3 og 6).

# 2. Analyse

## 2.1 Aktører

| Aktør | Behov |
|---|---|
| **Disponent** | Sidder på kontoret. Skal kunne oprette, tildele og følge ordrer på tværs af lagre fra en computer |
| **Chauffør** | Hører til ét lager. Arbejder fra en telefon i varevognen og skal kun se sine egne leveringer |
| **Kunde** | Modtager varen, men bruger ikke selv systemet. Kundetypen bestemmer leveringsvindue og kontaktfelter |

## 2.2 Krav

Kravene er skrevet som user stories og prioriteret med MoSCoW. Tabellen viser de vigtigste krav og deres status ved afleveringen. Den fulde liste står i projektbeskrivelsen, afsnit 5 (bilag A).

| # | Krav (forkortet) | Prioritet | Status |
|---|---|---|---|
| F1 | Login, hvor visningen afhænger af rollen | Skal | Bygget |
| F2 og F3 | Opret ordre med varelinjer, og afvis den, hvis lageret ikke rækker | Skal | Bygget |
| F4 | Kun chauffører fra ordrens eget lager kan vælges | Skal | Bygget |
| F5 til F7 | Chaufføren ser sine leveringer på telefonen, flytter status og registrerer modtageren | Skal | Bygget |
| F8 | Tidslinje for hver ordre med aktør og tidspunkt, som ikke kan redigeres | Skal | Bygget |
| F9 | Dashboard med utildelte og forsinkede ordrer og belastning pr. chauffør | Skal | Bygget |
| F10 | Deaktivering lukker adgangen med det samme og frigiver brugerens ordrer | Skal | Bygget |
| F11 | En mislykket levering kan planlægges igen, uden at historikken går tabt | Bør | Bygget i statusmaskinen |
| F12 | Dashboardet opdaterer sig selv | Bør | Bygget med SignalR |
| F13 | Filter på status og lager | Bør | Bygget |
| F14 | Strøm af ændringer fra domæneserveren | Kunne | Ikke bygget |
| F15 | Offline-tilstand for chauffører | Får ikke | Fravalgt |

Tre ikke-funktionelle krav har haft størst betydning for arkitekturen. I3: to samtidige ændringer skal give én skrivning og én hændelse. I4: en chauffør må ikke kunne se eller ændre andres ordrer, heller ikke uden om brugerfladen. I5: en deaktiveret bruger skal afvises ved første kald. De tre krav afgør, hvor reglerne ligger, og hvordan sessioner er lavet.

## 2.3 Domænemodel og statusforløb

Den konceptuelle domænemodel (bilag B) har otte begreber: Kunde, Ordre, Varelinje, Vare, Lager, Beholdning, Bruger og Hændelse. Den vigtigste relation er, at en ordre har en række hændelser, og at hver hændelse er udført af en bruger. Den relation løser problemet med manglende ejerskab.

En ordre kan være i syv tilstande:

```
PENDING -> ASSIGNED -> PICKED_UP -> IN_TRANSIT -> DELIVERED
                          |              |
                          +---> FAILED <-+
                                  |
                                  +---> ASSIGNED (planlægges igen)
PENDING, ASSIGNED og FAILED kan gå til CANCELLED.
```

FAILED er bevidst ikke en sluttilstand. Mislykkede leveringer er almindelige, når man leverer hvidevarer, og de skal kunne planlægges igen, uden at forsøget forsvinder. Det er netop det, den nuværende arbejdsgang ikke kan.

Hver rolle har sin del af forløbet. Disponenten må tildele en chauffør, fjerne en chauffør og annullere en ordre. Chaufføren må melde varen hentet, på vej, leveret eller mislykket. En overgang er kun tilladt, hvis både overgangstabellen og rollen tillader den.

# 3. Design og arkitektur

## 3.1 Tre processer

![Systemarkitektur, afleveret 8. oktober](figurer/1-systemarkitektur-1.png)

| Proces | Teknologi | Ansvar |
|---|---|---|
| Klient | C#, Blazor WebAssembly | Disponentens tavle og chaufførens telefonvisning i samme app |
| App-server | C#, ASP.NET Core | REST-kontrakten, session-cookie, tal til dashboardet, SignalR-hub og oversættelse af fejl til HTTP |
| Domæneserver | Java, Spring Boot, gRPC, JPA | Ejer databasen, også brugere og sessioner. Statusmaskine, ejerskab, lagerregler, hændelser og låsning |
| Database | PostgreSQL | Brugere, sessioner, ordrer, varelinjer, hændelser og lagerbeholdning |

Kommunikationen fra server til server (krav 6) er app-serverens kald til domæneserveren over gRPC. Domæneserverens port er kun åben inde i Docker-netværket, så browseren kan ikke kalde Java direkte (I6).

Arkitekturen er ændret to steder siden afleveringen 8. oktober. Sessions-id'et bliver ikke længere signeret med HMAC. Det består af 256 tilfældige bit, og Java slår det op ved hvert kald, så en signatur gør det ikke mere sikkert. Desuden er SignalR kommet til mellem browser og app-server, så dashboardet kan opdatere sig selv (F12).

## 3.2 Tre beslutninger

**Statusmaskinen ligger i Java, i samme transaktion som skrivningen.** Om en bruger må flytte en ordre, kan kun afgøres ud fra ordrens tilstand i det øjeblik, der skrives. Hvis reglen lå i C#, skulle C# først hente ordren over gRPC, træffe afgørelsen og bagefter bede Java om at skrive. I mellemtiden kunne en anden have ændret ordren. Java ville samtidig blive et lager uden egne regler, som alle med adgang til porten kunne skrive i. Derfor findes overgangstabellen kun i `StatusMachine.java`. Klienten spørger `GetAllowedTransitions`, hvilke knapper den skal vise. På den måde findes tabellen kun ét sted, og brugerfladen viser aldrig en knap, som serveren vil afvise.

**Optimistisk låsning hele vejen igennem.** Klienten viser knapperne ud fra en bestemt version af ordren. Når brugeren trykker, sender klienten versionen med som `expectedVersion` gennem C# til Java. Hvis ordren er ændret i mellemtiden, afviser Java skrivningen med gRPC-status ABORTED. App-serveren oversætter den til HTTP 409, og brugeren bliver bedt om at genindlæse. Derudover fanger JPA's `@Version` det tilfælde, hvor to transaktioner læser den samme version på samme tid: `UPDATE ... WHERE version = ?` rammer kun den ene. Mønstret hedder Optimistic Offline Lock (Fowler, 2002).

**Sessioner ligger i en tabel og ikke i et JWT.** Når en disponent deaktiverer en chauffør, skal chaufføren afvises ved næste kald (I5). Et signeret token, der kontrolleres uden at spørge databasen, gælder, indtil det udløber. Derfor ligger sessionerne i en tabel i Java. Ved hvert kald slår Java sessionen op, tjekker at den ikke er udløbet (efter otte timer), og tjekker at brugeren stadig er aktiv. Det koster ét databaseopslag pr. kald, og det er et bevidst valg.

## 3.3 Kontrakt først

`proto/delivery.proto` blev skrevet, før der fandtes kode på nogen af siderne. Filen definerer tre services: `AuthService` (login, logout og den aktuelle bruger), `OrderService` (opret, hent, list, tilladte overgange, overgang, tildel og lager) og `UserService` (chauffører og deaktivering). Koden til både Java og C# bliver genereret ud fra filen, så de to sider altid er enige om formatet. REST-kontrakten mellem browser og app-server står i README.

Fejl bliver oversat efter en fast regel. En domænefejl i Java bliver til en gRPC-statuskode, og app-serveren oversætter den til HTTP. Mangler sessionen, svarer serveren 401. En chauffør, der prøver at ændre en andens ordre, får 403. En ulovlig overgang eller for lidt på lager giver 422, og en forældet version giver 409.

# 4. Teknologivalg holdt op mod alternativer

| Led | Valg | Alternativer | Begrundelse |
|---|---|---|---|
| App-server til domæneserver | gRPC | REST med JSON, RabbitMQ, sockets | Kontrakten bliver genereret til begge sprog, og fejl har faste statuskoder. En kø ville kræve mere drift uden at løse et behov, fordi hvert kald venter på svar |
| Browser til app-server | REST og SignalR | GraphQL, rå WebSocket | Der er få og faste kald. SignalR giver push uden en hjemmelavet protokol |
| Klient | Blazor WebAssembly | Blazor Server, .NET MAUI | Kører i browseren og kalder REST, så laget er tydeligt. Blazor Server kræver en forbindelse hele tiden, og den er ustabil i en varevogn. MAUI kræver en tredje byggekæde |
| Database | PostgreSQL | SQLite, MongoDB | Rigtige transaktioner og data, der hænger sammen: ordre, varelinje, lager og hændelse |
| Samtidighed | Optimistisk låsning | `SELECT FOR UPDATE` | En pessimistisk lås beskytter kun inde i Java og opdager ikke, at klienten handlede ud fra en forældet version |
| Regler | I Java | I C# eller begge steder | Én kilde til sandhed. To kopier af overgangstabellen glider fra hinanden med tiden |
| Sessioner | Tabel | JWT | Adgangen kan lukkes med det samme (I5) |

**gRPC eller REST mellem serverne.** REST havde været lettere at fejlsøge, fordi JSON kan læses direkte. Til gengæld skulle formatet så beskrives to gange, én gang i Java og én gang i C#, og en ændring i den ene ende ville først blive opdaget, når et kald fejlede. Med gRPC retter man `.proto`-filen og genererer koden igen, og hvis de to sider ikke passer sammen, giver det en kompileringsfejl. Ulempen er, at trafikken er binær og ikke kan læses i browserens udviklerværktøjer. Det betyder ikke så meget her, fordi gRPC-trafikken aldrig når browseren.

**Hvorfor ikke en beskedkø.** RabbitMQ blev overvejet og fravalgt tidligt. En kø er god, når afsenderen ikke behøver at vente, for eksempel ved notifikationer. I dette system skal hver skrivning give svar med det samme: Lykkedes overgangen, eller var versionen forældet? En kø ville gøre svaret asynkront og kræve en komponent mere i drift, uden at løse et problem, systemet har.

**Hvad der kunne ændre valgene.** Hvis chaufførerne skulle kunne arbejde offline (F15), ville en kø eller en synkroniseringsprotokol give mening, fordi ændringer så skulle kunne vente. Hvis flere tjenester skulle reagere på den samme hændelse, for eksempel en besked til kunden, ville publish-subscribe være det oplagte valg.

**Hvorfor transaktioner er afgørende.** En serverløs platform uden interaktive transaktioner var et realistisk alternativ, fordi den er billig i drift. Men så kan en regel ikke tjekkes og skrives i den samme transaktion, og to samtidige ændringer kan begge gå igennem. Alle tre beslutninger i afsnit 3.2 bygger på, at reglen og skrivningen sker samlet, og det får man direkte med PostgreSQL og JPA.

# 5. Implementering

Domæneserveren er delt i pakker efter forretningsbegreb: `order`, `stock`, `user`, `auth`, `grpc` og `error`. gRPC-laget kender ikke reglerne. Det oversætter kun mellem protobuf og domæneobjekter og mellem domænefejl og statuskoder.

En overgang i `OrderService.transition` sker i én transaktion og i en fast rækkefølge. Først tjekkes ejerskab (403), så versionen (409), så overgangstabellen (422) og så rollen (403). Ved DELIVERED skal modtagerens navn også være udfyldt (400). Først derefter ændres status, og hændelsen bliver skrevet. `saveAndFlush` sender opdateringen med versionsbetingelsen med det samme, så en samtidig skrivning bliver opdaget, før transaktionen er færdig.

Lagertjekket ved oprettelse sker i samme transaktion som reservationen af varerne, og beholdningen har sit eget versionsnummer. CHECK-constraints i databasen er en sidste sikring mod negativ beholdning og mod en leveret ordre uden modtager. Hvis reglerne i Java virker, bliver de aldrig udløst.

Adgangskoder er hashet med BCrypt. Session-id'et er 256 tilfældige bit fra `SecureRandom`. App-serveren gemmer det i en cookie med `HttpOnly` og `SameSite=Strict`, så JavaScript ikke kan læse den, og så den ikke bliver sendt med fra andre sider.

Ejerskab bliver håndhævet i selve databaseforespørgslen og ikke kun i brugerfladen. Når en chauffør henter sin ordreliste, filtrerer Java på den tildelte chauffør i den samme JPA-forespørgsel, som også filtrerer på status og lager. En chauffør kan derfor ikke se andres ordrer ved at kalde REST-laget direkte (I4).

Hele systemet starter med én kommando. `docker compose up --build` starter database, domæneserver og app-server, og demodata bliver lagt ind første gang (I8).

# 6. Test

Domæneserveren har 46 JUnit-test fordelt på ni klasser. De kører mod en H2-database i hukommelsen, og alle består.

| Testklasse | Antal | Hvad den viser |
|---|---|---|
| StatusMachineTest | 11 | Hele overgangstabellen og rollerne, uden database |
| AuthServiceTest | 6 | Login, forkert adgangskode, udløbet session og logout |
| OwnershipTest | 6 | En chauffør kan ikke se eller flytte andres ordrer (I4) |
| StockCheckTest | 5 | En ordre bliver afvist, hvis lageret ikke rækker |
| AssignDriverTest | 4 | Kun chauffører fra ordrens lager kan tildeles (F4) |
| DeactivationTest | 4 | En deaktiveret bruger bliver afvist ved næste kald, og ordrerne frigives (I5) |
| FilterTest | 4 | Filtrene på status og lager overholder ejerskabsreglen |
| GrpcAccessTest | 4 | Ejerskab gælder også, når gRPC bliver kaldt direkte |
| ConcurrencyTest | 2 | To samtidige skrivninger: kun én lykkes, og der kommer kun én hændelse (I3) |

`ConcurrencyTest` er den vigtigste test. To tråde prøver at flytte den samme ordre med den samme forventede version på samme tid. Testen kræver, at den ene lykkes, at den anden får en versionsfejl, og at tidslinjen kun får én ny hændelse.

**Hvad der ikke er testet.** C#-delen har ingen automatiske test, og der er ingen ende til ende-test gennem browseren. Projektbeskrivelsens definition of done lovede ende til ende-test af de tre vigtigste flows, og det er ikke nået. Flowene er afprøvet manuelt i browseren på computer og telefon, og skærmbillederne ligger i `docs/sprint4`. I4 og I5 er dog testet i det lag, hvor reglerne ligger, og `GrpcAccessTest` viser, at reglerne også holder, når man går uden om brugerfladen. I1 og I2, svartider og belastning, er ikke målt.

# 7. Bæredygtighed og slutbrugeren

## 7.1 Slutbrugerens opgave

Systemet er bygget til to vidt forskellige arbejdssituationer. Disponenten sidder ved en skærm og har brug for overblik over flere lagre. Chaufføren står i en opgang med en hvidevare og har ofte kun én hånd fri. Derfor har klienten to visninger i den samme app. Chaufføren ser kun sine egne leveringer og kun de knapper, rollen må bruge, og en statusændring kræver højst to tryk (I7). Modtagerens navn er påkrævet ved levering, fordi det er det, der afgør sagen, hvis der senere opstår uenighed.

Systemet er ikke prøvet af rigtige disponenter eller chauffører. Visningerne bygger på min forståelse af domænet og på antagelser om, hvordan arbejdet foregår. Det er projektets største usikkerhed set fra slutbrugerens side, og det er det første, der bør undersøges (afsnit 7.3).

## 7.2 Tre problemstillinger

Bæredygtighed er vurderet i fem dimensioner: miljømæssig, økonomisk, social, individuel og teknisk. Hele analysen står i bilag D. Her er de tre vigtigste problemstillinger.

**Forgæves leveringer.** I den nuværende arbejdsgang forsvinder et mislykket forsøg. I systemet er FAILED en tilstand med en hændelse, så forsøgene kan tælles. Det har betydning i flere dimensioner. Når de forgæves forsøg bliver synlige (teknisk), kan man finde årsagerne, for eksempel en bestemt kundetype eller et leveringsvindue, der ofte ikke passer (økonomisk). Færre forgæves ture betyder færre kilometer i varevogn (miljømæssig) og færre kunder, der har taget fri uden at få deres vare (social). Systemet gør dog kun årsagerne synlige. Om de bliver rettet, afhænger af virksomheden.

**Tidslinjen som beskyttelse og som overvågning.** Tidslinjen beskytter chaufføren, fordi den viser, hvem der leverede, og hvem der tog imod varen. Men den registrerer også, hvad medarbejderen gør, og det er personoplysninger. Derfor indeholder loggen bevidst kun handlinger i systemet. Der registreres ikke position, køretid eller tempo. Formålet er at kunne placere ansvaret for en levering, ikke at måle den enkelte medarbejder. GPS-sporing ville give disponenten mere overblik, men ville flytte balancen fra dokumentation til kontrol.

**Opslag ved hvert kald.** Sessionstabellen koster et databaseopslag ved hvert kald, hvilket et JWT ikke ville. Med omkring 20 chauffører pr. lager er den tekniske og miljømæssige pris lille. Til gengæld bliver en tidligere medarbejders adgang lukket med det samme. Her er sikkerheden for medarbejdere og kunder vægtet højere end et lille ekstra energiforbrug.

## 7.3 Anbefaling

Det første, der bør gøres, er en samtale med to chauffører og en disponent, hvor de prøver telefonvisningen og tidslinjen. Hvis chaufførerne oplever tidslinjen som overvågning, skal formålet forklares bedre, eller feltet til bemærkninger skal begrænses. Derefter bør dashboardet vise antallet af mislykkede leveringer pr. kunde og pr. leveringsvindue. Det hører hjemme som et nyt Bør-krav i backloggen.

FN's verdensmål 11 (bæredygtige byer og lokalsamfund) og 13 (klimaindsats) er relevante, men effekten er indirekte. Systemet reducerer ikke selv udledningen. Det gør de spildte kørsler synlige, så de kan blive færre.

# 8. Proces

## 8.1 Scrum tilpasset én person

Projektet er lavet med Scrum og sprints på to uger. Det var et bevidst valg i september, efter at det første udkast til projektbeskrivelsen havde foreslået Kanban. Scrum gav faste sprintgrænser, der passede med studiets afleveringer, og noget færdigt at vise ved hvert review. Jeg har selv haft rollerne som product owner, scrum master og udvikler, og derfor har der ikke været daglige møder. Vejledermøderne og præsentationen af proof of concept har fungeret som sprint reviews med interessenter.

## 8.2 Sådan forløb sprintene

| Sprint | Mål | Det, der skete |
|---|---|---|
| 1 (23/9 til 8/10) | Projektbeskrivelse og arkitektur | Nået. Review på vejledermøderne 25/9 og 9/10 |
| 2 (9/10 til 22/10) | Gående skelet gennem alle tre processer | Nået 20/10 |
| 3 (23/10 til 5/11) | Opret ordre, lagertjek, tildeling og hændelser | Ikke nået. Kun brugerfladen blev lavet om. Review ved proof of concept 6/11 |
| 4 (6/11 til 19/11) | Telefonvisning, dashboard, roller og deaktivering | Sprint 3 og 4 blev bygget samlet, med test |
| 5 (20/11 til 3/12) | Test og dokumentation | Intet arbejde på grund af en rejse. Testene var allerede lavet i sprint 4 |
| 6 (7/12 til 18/12) | Rapport, video og aflevering | Ført på et board i GitHub Projects med issues og pull requests |

Forløbet for sprint 1 til 5 er rekonstrueret ud fra Git-historikken og vejledermøderne (bilag C).

## 8.3 Afvigelser fra planen

Ifølge projektbeskrivelsen skulle product backlog, sprint backlog og burndown føres i GitHub Issues og GitHub Projects, med en skriftlig log tre gange om ugen og et retrospektiv efter hver sprint. Det blev ikke gjort i sprint 1 til 5. Arbejdet blev lavet i få, lange arbejdsdage i stedet for at være fordelt jævnt, og alle ændringer blev lagt direkte på hovedgrenen uden pull requests.

Det fik en konkret konsekvens. Fordi der ikke var en synlig sprint backlog, blev det først klart ved præsentationen 6. november, at sprint 3 ikke havde nået sit mål. Sprintet lå samtidig med afleveringer i to andre fag. Det burde have været opdaget ved sprintstart, og sprintmålet burde have været gjort mindre. I sidste sprint er backloggen derfor ført som issues på et board med en milestone, så status hele tiden kunne ses.

**Retrospektiv for projektet.** Behold: kontrakten først og et gående skelet tidligt, fordi integrationen mellem de tre processer aldrig blev et problem. Stop: at samle arbejdet i få, lange dage. Prøv: en sprint backlog på et board fra første dag og sprintmål, der tager højde for afleveringer i andre fag.

# 9. Diskussion og konklusion

Problemformuleringen spurgte, hvordan reglerne for en ordres livscyklus kan håndhæves ét sted, så de ikke kan omgås, heller ikke når flere enheder ændrer den samme ordre samtidig. Projektets svar er tre beslutninger, der hænger sammen: Reglerne ligger i Java i samme transaktion som skrivningen, versionsnummeret følger ordren gennem alle tre processer, og sessionen bliver slået op ved hvert kald. Testene viser, at to samtidige ændringer giver én skrivning og én hændelse, at en chauffør ikke kan nå andres ordrer, heller ikke over gRPC, og at en deaktiveret bruger bliver afvist med det samme.

Alle Skal-krav er bygget, og det samme er tre af de fire Bør-krav. Systemet opfylder studiets krav: Det er distribueret, bruger både Java og C#, har kommunikation fra server til server over gRPC, bruger to netværksteknologier (REST og gRPC), har en grafisk brugerflade og en database.

Systemets svagheder er, at C#-delen ikke har automatiske test, at der ikke er ende til ende-test, at svartider og belastning ikke er målt, og at systemet ikke er prøvet af rigtige brugere. Hvis jeg skulle starte forfra, ville jeg føre backloggen på et board fra første sprint, skrive én ende til ende-test sammen med det gående skelet, så den kunne vokse med systemet, og tale med en chauffør, før jeg designede telefonvisningen.

# Kilder

- Coulouris, G., Dollimore, J., Kindberg, T. og Blair, G. (2012). *Distributed Systems: Concepts and Design*, 5. udgave. Addison-Wesley.
- Fowler, M. (2002). *Patterns of Enterprise Application Architecture*. Addison-Wesley. Optimistic Offline Lock.
- Newman, S. (2021). *Building Microservices*, 2. udgave. O'Reilly.
- Becker, C. m.fl. (2015). Sustainability Design and Software: The Karlskrona Manifesto. ICSE 2015.
- gRPC Documentation. https://grpc.io/docs/
- Protocol Buffers Language Guide (proto3). https://protobuf.dev/programming-guides/proto3/
- Spring Boot og Spring Data JPA Reference Documentation. https://docs.spring.io/
- Microsoft Learn: ASP.NET Core, Blazor og SignalR. https://learn.microsoft.com/aspnet/core/

# Erklæring om brug af AI

AI (Claude, Anthropic) er brugt som et værktøj i projektet, på samme måde som en IDE eller en dokumentationsside. Jeg har brugt det til at skrive og rette kode ud fra mine krav og min arkitektur, til at slå teknologier op, som var nye for mig, og til at formulere og redigere tekst i rapporten ud fra projektbeskrivelsen, koden og mine noter.

Problemformulering, krav, arkitektur, teknologivalg, afgrænsning og prioritering er mine egne beslutninger, og de er truffet og godkendt undervejs på vejledermøderne. Jeg har gennemgået al kode og tekst og kan forklare og ændre den.
