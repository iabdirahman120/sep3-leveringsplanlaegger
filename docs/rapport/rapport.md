# Resumé

Rapporten beskriver Leveringsplanlæggeren, et distribueret system til leveringskoordinering hos en hvidevareforhandler med flere lagre. Disponenter opretter ordrer, tjekker lagerbeholdning og tildeler chauffører. Chauffører flytter ordren gennem statusforløbet fra telefonen og registrerer, hvem der modtog varen. Hver ændring gemmes som en hændelse, der ikke kan redigeres.

Systemet består af tre processer: en Blazor WebAssembly-klient og en ASP.NET Core-app-server i C#, og en Spring Boot-domæneserver i Java, der ejer en PostgreSQL-database. Browseren taler REST og SignalR med app-serveren, og app-serveren kalder domæneserveren over gRPC.

Rapportens hovedpointe er, at reglerne for en ordres livscyklus håndhæves ét sted, i Java, i samme transaktion som skrivningen, og at optimistisk låsning med et versionsnummer følger ordren gennem alle tre processer. Det betyder, at to samtidige ændringer på samme ordre giver præcis én skrivning og præcis én hændelse, og at en deaktiveret bruger afvises ved første kald. Begge egenskaber er dækket af automatiske test, og alle 46 test består.

Projektet er lavet af én person med Scrum som metode. Rapporten beskriver ærligt, hvor processen afveg fra planen, og hvad det har lært mig.

# 1. Indledning

En dansk forhandler af hvidevarer leverer fra flere lagre med egne chauffører. Koordineringen sker i dag i delte opgavelister med én afkrydsning pr. levering. Det giver tre problemer i driften (Projektbeskrivelse, afsnit 1):

- **Ingen historik.** Når en levering mislykkes, oprettes opgaven bare igen, og forsøget forsvinder.
- **Intet ejerskab.** Ingen kan bagefter se, hvem der flyttede en ordre, eller hvem der kvitterede for varen.
- **Intet overblik.** Disponenten opdager først en forsinkelse, når kunden ringer.

Løsningen er udviklet gennem ZNG til brug hos en virksomhed, og jeg har selv udviklet hele systemet, fra krav og arkitektur til kode og test. Systemet er bygget fra bunden i Java og C#, og alle data i systemet, i rapporten og i videoen er opdigtede.

**Problemformulering.** Hvordan kan der udvikles et distribueret system i Java og C#, hvor reglerne for en leveringsordres livscyklus håndhæves ét sted og ikke kan omgås, også når flere brugere handler på den samme ordre samtidig fra hver sin enhed?

Underspørgsmålene handler om, hvor reglerne skal placeres (afsnit 3), hvilken kommunikationsform der passer til hvilket led (afsnit 4), hvordan samtidige ændringer håndteres (afsnit 3 og 6), og hvordan adgang lukkes øjeblikkeligt (afsnit 3 og 6).

# 2. Analyse

## 2.1 Aktører

| Aktør | Behov |
|---|---|
| **Disponent** | Kontorpersonale. Skal kunne oprette, tildele og overvåge ordrer på tværs af lagre fra en computer |
| **Chauffør** | Knyttet til ét lager. Arbejder fra en telefon i en varevogn og skal kun se egne leveringer |
| **Kunde** | Modtager varen, men bruger ikke systemet. Kundetypen styrer leveringsvindue og kontaktfelter |

## 2.2 Krav

Kravene er skrevet som user stories og prioriteret efter MoSCoW. Tabellen viser de vigtigste og deres status ved aflevering. Den fulde liste står i projektbeskrivelsen, afsnit 5 (bilag A).

| # | Krav (forkortet) | Prioritet | Status |
|---|---|---|---|
| F1 | Login med rollebaseret visning | Skal | Bygget |
| F2 og F3 | Opret ordre med varelinjer, afvis hvis lageret ikke rækker | Skal | Bygget |
| F4 | Kun chauffører fra ordrens eget lager kan vælges | Skal | Bygget |
| F5 til F7 | Chauffør ser egne leveringer på telefonen, flytter status og registrerer modtager | Skal | Bygget |
| F8 | Tidslinje pr. ordre med aktør og tidsstempel, kan ikke redigeres | Skal | Bygget |
| F9 | Dashboard med utildelte, forsinkede og belastning pr. chauffør | Skal | Bygget |
| F10 | Deaktivering lukker adgangen med det samme og frigiver ordrer | Skal | Bygget |
| F11 | Mislykket levering kan planlægges igen uden tab af historik | Bør | Bygget i statusmaskinen |
| F12 | Dashboardet opdaterer sig selv | Bør | Bygget med SignalR |
| F13 | Filter på status og lager | Bør | Bygget |
| F14 | Strøm af ændringer fra domæneserveren | Kunne | Ikke bygget |
| F15 | Offline-tilstand for chauffører | Får ikke | Bevidst fravalgt |

De ikke-funktionelle krav, der styrer arkitekturen mest, er I3 (to samtidige ændringer giver præcis én skrivning og én hændelse), I4 (en chauffør kan ikke se eller ændre andres ordrer, heller ikke uden om brugerfladen) og I5 (en deaktiveret bruger afvises ved første kald). De tre bestemmer, hvor reglerne ligger, og hvordan sessioner er bygget.

## 2.3 Domænemodel og statusforløb

Den konceptuelle domænemodel (bilag B) har otte begreber: Kunde, Ordre, Varelinje, Vare, Lager, Beholdning, Bruger og Hændelse. Den vigtigste relation er, at en ordre altid har en historik af hændelser, og at hver hændelse er udført af en bruger. Det er den relation, der løser problemet med manglende ejerskab.

En ordre har syv tilstande:

```
PENDING -> ASSIGNED -> PICKED_UP -> IN_TRANSIT -> DELIVERED
                          |              |
                          +---> FAILED <-+
                                  |
                                  +---> ASSIGNED (planlægges igen)
PENDING, ASSIGNED og FAILED kan gå til CANCELLED.
```

FAILED er med vilje ikke en sluttilstand. En mislykket levering er normal i hvidevarelogistik og skal kunne planlægges igen, uden at forsøget forsvinder. Det er præcis det, der mangler i den nuværende arbejdsgang.

Rollerne har hver sin del af forløbet. Disponenten må tildele, fjerne en chauffør og annullere. Chaufføren må hente, køre, levere og melde fejl. En overgang er kun tilladt, når både overgangstabellen og rollen siger ja.

# 3. Design og arkitektur

## 3.1 Tre processer

![Systemarkitektur, afleveret 8. oktober](figurer/1-systemarkitektur-1.png)

| Proces | Teknologi | Ansvar |
|---|---|---|
| Klient | C#, Blazor WebAssembly | Disponentens tavle og chaufførens telefonvisning i én app |
| App-server | C#, ASP.NET Core | REST-kontrakten, session-cookie, dashboard-tal, SignalR-hub, oversættelse af fejl til HTTP |
| Domæneserver | Java, Spring Boot, gRPC, JPA | Ejer databasen inklusive brugere og sessioner. Statusmaskine, ejerskab, lagerregler, hændelser og låsning |
| Database | PostgreSQL | Brugere, sessioner, ordrer, varelinjer, hændelser og lagerbeholdning |

Server til server-kommunikationen (krav 6) er kaldet fra app-serveren til domæneserveren over gRPC. Domæneserverens port er kun åben inde i Docker-netværket, så browseren kan ikke nå Java direkte (I6).

Arkitekturen har ændret sig to steder siden afleveringen 8. oktober. Sessions-id'et signeres ikke med HMAC, fordi det er 256 tilfældige bit, som Java slår op ved hvert kald, så en signatur tilføjer ingen sikkerhed. Og SignalR er kommet til mellem browser og app-server for at opfylde F12.

## 3.2 Tre beslutninger

**Statusmaskinen ligger i Java, i samme transaktion som skrivningen.** Spørgsmålet "må denne bruger flytte denne ordre" er kun gyldigt for det øjebliksbillede, der skrives mod. Lå reglen i C#, ville C# først læse ordren over gRPC, afgøre sagen og derefter bede Java skrive. Imellem kan en anden have ændret ordren, og Java ville blive en ubevogtet datalagring, som alle der kunne nå porten, kunne skrive til. Derfor findes overgangstabellen kun i `StatusMachine.java`. Klienten tegner sine knapper ud fra et kald til `GetAllowedTransitions`, så tabellen ikke dubleres, og brugerfladen kan ikke vise en knap, som serveren vil afvise.

**Optimistisk låsning hele vejen.** Klienten tegnede knapperne ud fra en bestemt version af ordren. Den version sendes med tilbage som `expectedVersion` gennem C# til Java. Er versionen ændret, afviser Java skrivningen med gRPC-status ABORTED, som app-serveren oversætter til HTTP 409, og brugeren bliver bedt om at genindlæse. Dertil kommer JPA's `@Version`, som fanger det tilfælde, hvor to transaktioner læser samme version i samme millisekund: `UPDATE ... WHERE version = ?` rammer kun én af dem. Mønstret er Fowlers Optimistic Offline Lock (Fowler, 2002).

**Sessioner er en tabel, ikke et JWT.** Når en disponent deaktiverer en chauffør, skal chaufføren være afvist ved næste kald (I5). Et signeret token, der kontrolleres uden databaseopslag, er gyldigt til det udløber. Derfor ligger sessionerne i en tabel i Java, og hvert kald slår sessionen op, tjekker udløb (otte timer) og tjekker, at brugeren stadig er aktiv. Prisen er ét opslag pr. kald, og den er betalt med vilje.

## 3.3 Kontrakt først

`proto/delivery.proto` blev skrevet, før der var kode på nogen af siderne. Den definerer tre services: `AuthService` (login, logout, nuværende bruger), `OrderService` (opret, hent, liste, tilladte overgange, overgang, tildel, lager) og `UserService` (chauffører og deaktivering). Koden til både Java og C# genereres fra filen, så de to sider kan ikke blive uenige om formatet. REST-kontrakten mellem browser og app-server står i README.

Fejl følger en fast oversættelse: en domænefejl i Java bliver til en gRPC-statuskode, som app-serveren oversætter til HTTP. Ingen session giver 401, en chauffør på en andens ordre giver 403, en ulovlig overgang eller for lidt på lager giver 422, og en forældet version giver 409.

# 4. Teknologivalg holdt op mod alternativer

| Led | Valg | Alternativer | Begrundelse |
|---|---|---|---|
| App-server til domæneserver | gRPC | REST med JSON, RabbitMQ, sockets | Kontrakten genereres til begge sprog. Fejl har faste statuskoder. En kø ville tilføje drift uden at løse et behov, fordi hvert kald venter på et svar |
| Browser til app-server | REST og SignalR | GraphQL, rå WebSocket | Kaldene er få og faste. SignalR giver push uden en egen protokol |
| Klient | Blazor WebAssembly | Blazor Server, .NET MAUI | Kører i browseren og kalder REST, så laget er synligt. Blazor Server kræver en konstant forbindelse, som er skrøbelig i en varevogn. MAUI kræver en tredje byggekæde |
| Database | PostgreSQL | SQLite, MongoDB | Rigtige transaktioner og relaterede data: ordre, varelinje, lager, hændelse |
| Samtidighed | Optimistisk låsning | `SELECT FOR UPDATE` | En pessimistisk lås beskytter kun inde i Java og fanger ikke, at klienten handlede på et forældet billede |
| Regler | I Java | I C#, eller begge steder | Én kilde til sandhed. To kopier af overgangstabellen driver fra hinanden |
| Sessioner | Tabel | JWT | Øjeblikkelig deaktivering (I5) |

**gRPC mod REST mellem serverne.** REST havde været enklere at fejlfinde, fordi JSON kan læses direkte. Men så skulle formatet aftales to gange, én gang i Java og én gang i C#, og en ændring i den ene ende ville først blive opdaget, når et kald fejlede. Med gRPC ændres `.proto`-filen, koden genereres igen, og en uoverensstemmelse bliver til en kompileringsfejl. Prisen er, at trafikken er binær og ikke kan læses i browserens udviklerværktøjer. Det er acceptabelt, fordi gRPC-trafikken aldrig når browseren.

**Hvorfor ikke en beskedkø.** RabbitMQ blev overvejet og fravalgt tidligt. En kø er stærk, når afsenderen ikke skal vente, for eksempel ved notifikationer. Men alle skrivninger i systemet skal give et svar med det samme: lykkedes overgangen, eller var versionen forældet? En kø ville gøre det svar asynkront og kræve en ekstra komponent i drift, uden at løse et problem systemet har.

**Hvad der kunne ændre valgene.** Skulle chaufførerne arbejde offline (F15), ville en kø eller en synkroniseringsprotokol give mening, fordi ændringer så skal kunne vente. Skulle flere tjenester reagere på den samme hændelse, for eksempel en kundenotifikation, ville publish-subscribe være det naturlige valg.

**Hvorfor transaktioner er afgørende.** En serverløs platform uden interaktive transaktioner var et realistisk alternativ, fordi den er billig at drive. Men så kan en regel ikke tjekkes og skrives i samme transaktion, og to samtidige ændringer kan begge lykkes. De tre beslutninger i afsnit 3.2 bygger netop på, at reglen og skrivningen sker samlet. PostgreSQL og JPA giver det direkte.

# 5. Implementering

Domæneserveren er delt i pakker efter forretningsbegreb: `order`, `stock`, `user`, `auth`, `grpc` og `error`. gRPC-laget kender ikke reglerne. Det oversætter kun mellem protobuf og domæneobjekter og mellem domænefejl og statuskoder.

En overgang i `OrderService.transition` sker i én transaktion og i fast rækkefølge: ejerskab tjekkes (403), versionen tjekkes (409), overgangstabellen tjekkes (422), rollen tjekkes (403), og ved DELIVERED kræves modtagerens navn (400). Først derefter ændres status, og hændelsen skrives. `saveAndFlush` sender opdateringen med versionsbetingelsen med det samme, så en samtidig skrivning opdages, før transaktionen afsluttes.

Lagertjekket ved oprettelse sker i samme transaktion som reservationen, og beholdningen har sit eget versionsnummer. Databasens CHECK-constraints er en bagstopper mod negativ beholdning og mod en leveret ordre uden modtager. De bør aldrig udløses, hvis reglerne i Java virker.

Adgangskoder er hashet med BCrypt. Session-id'et er 256 tilfældige bit fra `SecureRandom`, og app-serveren lægger det i en cookie med `HttpOnly` og `SameSite=Strict`, så JavaScript ikke kan læse den, og den ikke sendes med fra andre sider.

Ejerskab håndhæves i forespørgslen og ikke kun i brugerfladen. Når en chauffør henter ordrelisten, filtrerer Java på den tildelte chauffør i den samme JPA-forespørgsel, som også filtrerer på status og lager. En chauffør kan derfor ikke se andres ordrer ved at kalde REST-laget direkte (I4).

Hele systemet startes med én kommando: `docker compose up --build` starter database, domæneserver og app-server, og demo-data lægges ind første gang (I8).

# 6. Test

Domæneserveren har 46 JUnit-test i ni klasser, der kører mod en H2-database i hukommelsen. Alle består.

| Testklasse | Antal | Hvad den viser |
|---|---|---|
| StatusMachineTest | 11 | Hele overgangstabellen og rollerne, uden database |
| AuthServiceTest | 6 | Login, forkert adgangskode, udløbet session, logout |
| OwnershipTest | 6 | En chauffør kan ikke se eller flytte andres ordrer (I4) |
| StockCheckTest | 5 | Ordre afvises, hvis lageret ikke rækker |
| AssignDriverTest | 4 | Kun chauffører fra ordrens lager kan tildeles (F4) |
| DeactivationTest | 4 | Deaktiveret bruger afvises ved næste kald, ordrer frigives (I5) |
| FilterTest | 4 | Filtre på status og lager holder ejerskabsreglen |
| GrpcAccessTest | 4 | Ejerskab gælder også, når gRPC kaldes direkte |
| ConcurrencyTest | 2 | To samtidige skrivninger: præcis én lykkes, præcis én hændelse (I3) |

`ConcurrencyTest` er den vigtigste. To tråde forsøger at flytte samme ordre med samme forventede version på samme tid. Testen kræver, at præcis én lykkes, at den anden får en versionsfejl, og at tidslinjen har præcis én ny hændelse.

**Hvad der ikke er testet.** Der er ingen automatiske test af C#-delen og ingen ende til ende-test gennem browseren. Projektbeskrivelsens definition of done lovede e2e-test af de tre vigtigste flows, og det løfte er ikke indfriet. Flowene er afprøvet manuelt i browser på computer og telefon, og skærmbillederne ligger i `docs/sprint4`. I4 og I5 er dog dækket på det lag, hvor reglen ligger, og `GrpcAccessTest` viser, at reglerne holder, også når brugerfladen omgås. I1 og I2 (svartider og belastning) er ikke målt.

# 7. Bæredygtighed og slutbrugeren

## 7.1 Slutbrugerens opgave

Systemet er bygget omkring to meget forskellige arbejdssituationer. Disponenten sidder ved en skærm og har brug for overblik på tværs af lagre. Chaufføren står i en opgang med en hvidevare og har ofte kun én hånd fri. Derfor har klienten to visninger i samme app. Chaufførens visning viser kun egne leveringer og kun de knapper, rollen må trykke på, og en statusændring kræver højst to tryk (I7). Modtagerens navn kræves ved levering, fordi det er det, der afgør en senere tvist.

Systemet er ikke afprøvet med rigtige disponenter eller chauffører. Visningerne bygger på min forståelse af domænet og på antagelser om arbejdssituationen. Det er projektets største usikkerhed set fra slutbrugerens side, og det første, der bør undersøges (afsnit 7.3).

## 7.2 Tre problemstillinger

Bæredygtighed er vurderet i fem dimensioner: miljømæssig, økonomisk, social, individuel og teknisk. Den fulde analyse står i bilag D. Her er de tre vigtigste problemstillinger.

**Forgæves leveringer.** I den nuværende arbejdsgang forsvinder et mislykket forsøg. I systemet er FAILED en tilstand med en hændelse, der kan tælles. Effektkæden går på tværs af dimensioner: når forgæves forsøg bliver synlige (teknisk), kan årsagerne findes, for eksempel en bestemt kundetype eller et leveringsvindue, der ofte rammes forkert (økonomisk). Færre forgæves ture betyder færre kørte kilometer i varevogn (miljømæssig) og færre kunder, der har taget fri forgæves (social). Det er en antagelse, at årsagerne faktisk bliver rettet. Systemet gør dem kun synlige.

**Tidslinjen som beskyttelse og som overvågning.** Tidslinjen beskytter chaufføren, fordi den viser, hvem der leverede, og hvem der modtog varen. Men den registrerer også medarbejderens handlinger, og det er personoplysninger. Afvejningen er, at loggen bevidst kun indeholder handlinger i systemet. Der registreres ikke position, køretid eller tempo. Formålet er at placere ansvaret for en levering, ikke at måle den enkelte. Et realistisk alternativ, GPS-sporing, ville give disponenten mere overblik, men flytte balancen fra dokumentation til kontrol.

**Opslag ved hvert kald.** Sessionstabellen koster et databaseopslag ved hvert kald, hvor et JWT ikke ville. Den tekniske og miljømæssige pris er lille ved 20 chauffører pr. lager, og gevinsten er, at en tidligere medarbejders adgang lukkes med det samme. Her er sikkerhed for de ansatte og kunderne vægtet højere end et lille energiforbrug.

## 7.3 Anbefaling

Den første handling bør være en samtale med to chauffører og en disponent, hvor de prøver telefonvisningen og tidslinjen. Hvis chaufførerne opfatter tidslinjen som overvågning, skal formålet forklares, eller feltet for bemærkninger skal begrænses. Den næste handling er at føje en optælling af FAILED pr. kunde og pr. leveringsvindue til dashboardet. Den hører hjemme som et nyt Bør-krav i backloggen.

FN's verdensmål 11 (bæredygtige byer) og 13 (klimaindsats) er relevante, men effekten er indirekte. Systemet reducerer ikke selv udledning. Det gør spildte kørsler synlige, så de kan reduceres.

# 8. Proces

## 8.1 Scrum tilpasset én person

Projektet er lavet med Scrum og sprints på to uger. Det var et bevidst valg i september, efter at en første version af projektbeskrivelsen havde foreslået Kanban. Scrum gav faste sprintgrænser, der passede med studiets afleveringer, og et review med noget færdigt ved hver grænse. Rollerne som product owner, scrum master og udvikler falder sammen i mig, og der er derfor ingen daglige møder. Vejledermøderne og præsentationen af proof of concept fungerede som sprint reviews med interessenter.

## 8.2 Sådan forløb sprintene

| Sprint | Mål | Det, der skete |
|---|---|---|
| 1 (23/9 til 8/10) | Projektbeskrivelse og arkitektur | Nået. Review på vejledermøder 25/9 og 9/10 |
| 2 (9/10 til 22/10) | Gående skelet gennem alle tre processer | Nået 20/10 |
| 3 (23/10 til 5/11) | Opret ordre, lagertjek, tildeling, hændelser | Ikke nået. Kun brugerfladen blev redesignet. Review ved proof of concept 6/11 |
| 4 (6/11 til 19/11) | Telefonvisning, dashboard, roller, deaktivering | Sprint 3 og 4 blev bygget samlet, med test |
| 5 (20/11 til 3/12) | Test og dokumentation | Intet arbejde på grund af en rejse. Testene var lavet i sprint 4 |
| 6 (7/12 til 18/12) | Rapport, video og aflevering | Ført i GitHub Projects med issues |

Forløbet er rekonstrueret fra Git-historikken og vejledermøderne (bilag C).

## 8.3 Afvigelser fra planen

Projektbeskrivelsen lovede, at product backlog, sprint backlog og burndown skulle føres i GitHub Issues og GitHub Projects, med en skriftlig log tre gange om ugen og et retrospektiv efter hver sprint. Det blev ikke gjort i sprint 1 til 5. Arbejdet kom i få store skub i stedet for jævnt fordelt, og alle ændringer blev lagt direkte på hovedgrenen uden pull requests.

Konsekvensen var konkret. Uden en synlig sprint backlog blev det først klart ved præsentationen 6. november, at sprint 3 ikke havde nået sit mål. Sprintet faldt sammen med afleveringer i to andre fag, og det burde have været synligt og håndteret ved sprintstart ved at gøre sprintmålet mindre. I sidste sprint er backloggen derfor ført som issues på et board med en milestone, så status kan ses løbende.

**Retrospektiv for projektet.** Behold: kontrakt først og et gående skelet tidligt, fordi integrationen mellem tre processer aldrig blev et problem. Stop: at samle arbejdet i få lange dage. Prøv: en sprint backlog på et board fra første dag og et sprintmål, der tager højde for afleveringer i andre fag.

# 9. Diskussion og konklusion

Problemformuleringen spurgte, hvordan reglerne for en ordres livscyklus kan håndhæves ét sted og ikke omgås, også ved samtidige ændringer fra flere enheder. Svaret i dette projekt er tre beslutninger, der hænger sammen: reglerne ligger i Java i samme transaktion som skrivningen, versionsnummeret følger ordren gennem alle tre processer, og sessioner slås op ved hvert kald. Testene viser, at to samtidige ændringer giver præcis én skrivning og én hændelse, at en chauffør ikke kan nå andres ordrer, heller ikke over gRPC, og at en deaktiveret bruger afvises med det samme.

Alle krav mærket Skal er bygget, og tre af fire Bør-krav. Systemet opfylder studiets krav: det er distribueret, bruger Java og C#, har server til server-kommunikation over gRPC, bruger REST og gRPC som to netværksteknologier, har en grafisk brugerflade og en database.

Svaghederne er, at C#-delen ikke har automatiske test, at der ikke er ende til ende-test, at svartider og belastning ikke er målt, og at systemet ikke er prøvet af rigtige brugere. Hvis jeg startede forfra, ville jeg føre backloggen på et board fra første sprint, skrive en enkelt ende til ende-test sammen med det gående skelet, så den voksede med systemet, og tale med en chauffør, før telefonvisningen blev designet.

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

AI (Claude, Anthropic) er brugt som værktøj i projektet, på samme måde som en IDE eller en dokumentationsside. Det er brugt til at skrive og rette kode ud fra mine krav og min arkitektur, til at slå teknologier op, som var nye for mig, og til at formulere og redigere tekst i rapporten ud fra projektbeskrivelsen, koden og mine noter.

Problemformulering, krav, arkitektur, teknologivalg, afgrænsning og prioritering er mine beslutninger, og de er truffet og godkendt undervejs på vejledermøderne. Jeg har gennemgået al kode og tekst og kan forklare og ændre den.
