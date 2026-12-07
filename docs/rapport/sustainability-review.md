# Sustainability Review: Leveringsplanlægger

**Projekt:** Leveringsplanlægger, SEP3, VIA Software Engineering, 3. semester
**Gruppe:** individuel besvarelse
**Medlem:** Abdirahman Isse Ibrahim Mahamed, 364963

## 1. Projekt og prioritering

Leveringsplanlæggeren koordinerer leveringer af hvidevarer fra flere lagre. En disponent opretter ordrer, tjekker lagerbeholdningen og tildeler en chauffør fra ordrens lager. Chaufføren flytter ordren gennem statusforløbet fra telefonen, fra afhentet over undervejs til leveret eller mislykket, og registrerer, hvem der modtog varen. Hver ændring gemmes som en hændelse med aktør og tidsstempel, som ikke kan redigeres. I dag foregår arbejdet i delte opgavelister, hvor et mislykket forsøg forsvinder, og hvor ingen kan se, hvem der gjorde hvad.

Ud fra en gennemgang af systemet er tre problemstillinger valgt. De er valgt, fordi konsekvenserne rammer flere grupper, og fordi de er bundet til beslutninger, der bliver svære at ændre, når systemet er i drift.

1. **Forgæves leveringer:** hvordan et mislykket forsøg registreres.
2. **Tidslinjen:** hvor meget der logges om medarbejderne.
3. **Sessioner:** om adgang kontrolleres med et opslag ved hvert kald eller med et selvstændigt token.

## 2. Analyse og afvejning

Dimensionerne er miljømæssig, økonomisk, social, individuel og teknisk (Becker m.fl., 2015).

| Dimension | Relevans i dette system |
|---|---|
| Miljømæssig | Høj, indirekte: forgæves ture er kørte kilometer i varevogn uden værdi |
| Økonomisk | Høj: en forgæves levering koster en ekstra tur og en utilfreds kunde |
| Social | Middel: tillid mellem kunde, forhandler og chauffør ved tvister |
| Individuel | Høj: chaufførens privatliv og oplevelse af kontrol |
| Teknisk | Middel: hvor nemt systemet er at ændre og drive |

**Problemstilling 1: forgæves leveringer.** Den nuværende løsning er, at opgaven oprettes igen, og forsøget forsvinder. Den løsning, der er bygget, er en tilstand FAILED, som skriver en hændelse, og som kan planlægges igen uden at historikken går tabt. Et realistisk alternativ er at annullere ordren og oprette en ny, som i dag.

Effektkæde: et registreret forsøg (teknisk) gør det muligt at tælle forgæves ture pr. kunde, kundetype og leveringsvindue. Det gør årsagerne synlige for forhandleren (økonomisk), som kan ændre for eksempel leveringsvinduer for private husstande. Færre forgæves ture giver færre kørte kilometer (miljømæssig) og færre kunder, der har taget fri forgæves (social). Gevinsten tilfalder forhandleren og kunderne. Ulempen bæres af chaufføren, som skal angive, hvorfor en levering mislykkedes, og af disponenten, som skal planlægge igen.

Belæg: at FAILED kan planlægges igen uden tab af historik, er vist i testen `failedOrderCanBeAssignedAgainWithoutLosingHistory`. Antagelse: at forhandleren faktisk bruger tallene til at rette årsagerne. Systemet viser dem endnu ikke samlet på dashboardet.

**Problemstilling 2: tidslinjen.** Den byggede løsning logger kun handlinger i systemet: hvem flyttede ordren, hvornår, fra hvilken status til hvilken, og hvem modtog varen. Et realistisk alternativ er GPS-sporing af chaufførens position og køretid, som mange transportsystemer har.

Afvejning: tidslinjen beskytter chaufføren, fordi den dokumenterer, at varen blev leveret, og hvem der tog imod den (social, individuel). Men den er også registrering af medarbejderens arbejde og dermed en personoplysning (individuel). GPS-sporing ville give disponenten mere overblik og bedre grundlag for ruteplanlægning (økonomisk, miljømæssig), men den ville flytte formålet fra at placere ansvaret for en levering til at måle den enkeltes tempo. Det kan skade tilliden mellem ledelse og chauffører, og det kræver et klart lovligt grundlag efter GDPR.

Belæg: projektbeskrivelsen, afsnit 10, fastlægger grænsen, og datamodellen har ingen felter for position. Antagelse: at chaufførerne opfatter den nuværende log som beskyttelse og ikke som kontrol. Det er ikke undersøgt.

**Problemstilling 3: sessioner.** Den byggede løsning er en sessionstabel, som slås op ved hvert kald. Alternativet er et signeret token (JWT), som kontrolleres uden databaseopslag.

Afvejning: sessionstabellen koster et databaseopslag pr. kald, altså lidt mere beregning og energi (teknisk, miljømæssig). Til gengæld lukkes en medarbejders adgang med det samme, når vedkommende deaktiveres, så en tidligere ansat ikke kan se kunders navne og adresser (social, individuel). Med et token ville adgangen vare, til tokenet udløb. Ved 20 chauffører og 200 aktive ordrer pr. lager er den ekstra belastning lille.

Belæg: testen `deactivatedDriverIsRejectedOnTheNextCall` viser, at adgangen lukkes ved første kald. Antagelse: at belastningen er ubetydelig. Den er ikke målt.

## 3. Anbefaling og efterprøvning

**Forgæves leveringer.** Behold FAILED som en tilstand, der kan planlægges igen. Det, der kunne ændre anbefalingen, er hvis forhandleren ikke vil bruge tallene. Undersøgelse: vis disponenten en optælling af FAILED pr. kundetype og leveringsvindue for en testperiode, og spørg, om den ville ændre deres planlægning. Svarer de nej, er funktionen ikke prioriteret.

**Tidslinjen.** Behold grænsen: handlinger i systemet, ingen position. Det, der kunne ændre anbefalingen, er hvis chaufførerne selv ønsker positionsdeling for at undgå opkald fra kunder. Undersøgelse: en samtale med to chauffører, hvor de ser tidslinjen for deres egne leveringer. Opfatter de den som kontrol, skal formålet forklares i systemet, eller bemærkningsfeltet begrænses.

**Sessioner.** Behold sessionstabellen. Det, der kunne ændre anbefalingen, er en måling, der viser, at opslaget er en flaskehals. Undersøgelse: en belastningstest med 20 chauffører og 200 ordrer, som måler svartiden på ordrelisten mod kravet på ét sekund (I2).

**Første handling.** Samtalen med chauffører og en disponent prioriteres først, fordi den både dækker tidslinjen og den største usikkerhed i projektet: at systemet ikke er afprøvet af rigtige brugere. Den skal ind i projektet som en backlogopgave i næste sprint, og resultatet skal føre til et nyt krav om optælling af forgæves leveringer på dashboardet.

## Kilder

- Becker, C. m.fl. (2015). Sustainability Design and Software: The Karlskrona Manifesto. ICSE 2015.
- Leveringsplanlægger, projektbeskrivelse afsnit 10, og kildekoden på https://github.com/iabdirahman120/sep3-leveringsplanlaegger
