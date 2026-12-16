# Bilag C: Sprintforløb rekonstrueret fra Git

Kilde: `git log` i repoet. Tabellen viser hver commit, og hvilken sprint den faldt i. Datoerne er Gits egne og er ikke rettet bagefter.

| Dato | Sprint | Commit |
|---|---|---|
| 2026-09-23 | 1 | Projektgrundlag: krav, projektforslag, arkitektur og gRPC-kontrakt |
| 2026-09-23 | 1 | Udfyld github.txt med repo-link, krav 14 |
| 2026-09-23 | 1 | Tilføj projektbeskrivelse til godkendelse hos vejlederne, krav 2 |
| 2026-09-23 | 1 | Projektbeskrivelse rettet til ét-mandsprojekt: Kanban i stedet for Scrum, navn og vejledere udfyldt |
| 2026-09-23 | 1 | Scrum som udviklingsmetode, tilpasset ét-mandsprojekt. Forside omskrevet |
| 2026-09-23 | 1 | Projektbeskrivelse følger VIA's indholdsliste: problemformulering, MoSCoW-krav, ikke-funktionelle krav, omverden og referencer |
| 2026-09-23 | 1 | ZNG som virksomhed på forsiden og i baggrunden |
| 2026-09-23 | 1 | Ret kontaktperson hos ZNG til Abdiqani Mohamud |
| 2026-09-23 | 1 | Flyt ZNG-materiale ud af repoet |
| 2026-09-23 | 1 | Tilføj projektbeskrivelsen som PDF, den version der afleveres |
| 2026-09-28 | 1 | Arkitektur til aflevering 8. oktober: systemarkitektur, konceptuel domænemodel og systemsekvensdiagram |
| 2026-09-28 | 1 | Værktøj til at lave diagram-PDF'er ud fra mermaid-kilderne |
| 2026-10-20 | 2 | Add domain server: status machine, JPA entities with @Version and gRPC OrderService |
| 2026-10-20 | 2 | Keep the domain server process alive while the gRPC server runs |
| 2026-10-20 | 2 | Add BFF: REST endpoints for orders that call the domain server over gRPC |
| 2026-10-20 | 2 | Add Blazor client: order list with server-provided transitions, hosted by the BFF |
| 2026-10-20 | 2 | Document how to start the proof of concept and add a solution file |
| 2026-10-20 | 2 | Restyle the client with a header, status badges and a responsive order list |
| 2026-10-20 | 2 | Show the problem the system solves and explain rejected transitions in plain Danish |
| 2026-10-20 | 2 | Update proof of concept screenshots for computer, tablet and mobile |
| 2026-10-20 | 2 | Stop tracking local notes file |
| 2026-11-03 | 3 | Redesign the client with status tiles, order cards and a detail panel |
| 2026-11-03 | 3 | Show deliveries as a board with one column per status |
| 2026-11-03 | 3 | Serve index.html and CSS with no-cache |
| 2026-11-03 | 3 | Version the stylesheet URL and give icons a fixed size |
| 2026-11-17 | 4 | Align the gRPC contract with what is built: roles, order lines, stock, drivers; drop unused dashboard RPCs |
| 2026-11-17 | 4 | Add login with session table, roles, ownership checks, stock check, driver assignment and deactivation in the domain server |
| 2026-11-17 | 4 | Test sessions, deactivation, ownership, stock check, assignment rule and concurrent writes |
| 2026-11-17 | 4 | BFF: session cookie forwarded to Java, endpoints for login, orders, stock, drivers and dashboard |
| 2026-11-17 | 4 | Client: login page, disponent board with dashboard, new order, assignment, timeline and deactivation, and a phone view for drivers |
| 2026-11-17 | 4 | Keep the phone topbar on one line and label the cancel action as an action |
| 2026-11-17 | 4 | Add screenshots of disponent and driver views at computer and phone width |
| 2026-11-17 | 4 | Serve client files with MapStaticAssets so the published build loads Blazor without the HTML placeholder |
| 2026-11-17 | 4 | Start database, domain server and app server with one docker compose command; keep gRPC port internal |
| 2026-11-17 | 4 | Filter the order list on status and warehouse in one JPA query that keeps the driver ownership rule |
| 2026-11-17 | 4 | Push changed orders to disponents over SignalR and add status and warehouse filters to the board |
| 2026-11-17 | 4 | Ignore an older order list response when a newer reload has started |
| 2026-11-17 | 4 | Document Docker start, demo users, REST contract, live updates and tests in the README |
| 2026-11-17 | 4 | Refresh screenshots including live update and filters |

Reviews: feedbackmøde 25/9 (projektbeskrivelse), feedback på arkitektur 9/10, præsentation af proof of concept 6/11. Sprint 6 er ført som issues #1 til #15 på GitHub-boardet SEP3 Sprint 6.
