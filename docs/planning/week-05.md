# Week 05 (2/12 – 9/12)

Doel: de klant kan een pakket reserveren en krijgt een ophaalcode; de handelaar ziet de reservaties. Rond 16/12 moeten alle Must's af zijn.

## Wat is af
Gebouwd en getest op 8/12 (branch `feature-K8-reserveren`). Check groen (build, lint, unit tests); de nieuwe security rules zijn gepubliceerd en op het live project getest (57 van 57 gevallen goed).
- [x] K8: aantal kiezen en "Reserveer" op het pakketdetail; reservatie en lager aantal in één Firestore-transactie. Het gekozen aantal blijft bij draaien
- [x] K9: ophaalticket met code van 6 tekens; blijft open als dit het laatste pakket was
- [x] K10: "Bestellingen" (actief en vroeger) uit Room; offline getest met de melding "Offline". Room wordt bijgewerkt op elk tabblad van de klant, ook zonder "Bestellingen" te openen
- [x] H5: "x van y gereserveerd" bij "Vandaag" en de ophaalcodes per pakket, realtime (zonder klantnamen)
- [x] K5 (opmerking van de lector over `snapshots()`): reserveert iemand anders het laatste pakket, dan verdwijnt het meteen uit de lijst (getest met een reservatie van buiten de app)

Daarna (8/12) alles van eerdere weken opnieuw doorlopen en naast de opgave gelegd:
- [x] Opnieuw getest op de emulator, geen crashes: inloggen met fouten, locatie weigeren en zelf kiezen, lijst en filters, kaart, detail, reserveren, ticket, bestellingen (ook offline), winkelpin met automatisch adres, nieuw pakket met foto uit galerij en camera (ingevuld formulier overleeft draaien), offline halen, reservaties bij de handelaar
- [x] Hersteld volgens de opgave: afstand met OSMDroid (`distanceToAsDouble`) in km; adres-cache met 4 decimalen, ook voor de winkelpin; maximaal 1 Nominatim-verzoek per seconde
- [x] Ook hersteld: huisnummer "18-22,18A" wordt het eerste nummer; datum bij "Vroeger" leesbaar (wo 25 nov)

Tweede testronde ('s avonds), met nieuwe testaccounts:
- [x] Twee klanten reserveren tegelijk het laatste stuk: één lukt, de andere wordt door de security rules geweigerd
- [x] Registreren als klant en handelaar, "e-mail al in gebruik" en "geen internet", winkelpin verslepen, formulieren draaien
- [x] Zonder internet: winkel opslaan, pakket online zetten, schakelaar en reserveren geven een melding en er blijft niets in de wachtrij staan
- [x] Een tweede klant op hetzelfde toestel ziet alleen de eigen bestellingen

## Problemen / niet gelukt
- Reserveren zonder internet geeft pas na 17 tot 60 seconden "Geen internetverbinding" (zo lang probeert Firestore de transactie). Bewust geen eigen tijdslimiet: die zou een dubbele reservatie kunnen geven.
- Liggend scherm: de reserveerbalk neemt de helft van het detail in (liggend is geen prioriteit).
- Niet getest: de reset-mail echt ontvangen, en een echte telefoon (alleen de emulator, op één toestel).
- Op het testaccount van de klant staan testreservaties (code TEST22 en "Regeltest"). De app kan ze niet verwijderen; voor een demo wissen in de Firebase-console.

## Tegen volgende week (9/12)
- [x] Reserveren vanuit het pakketdetail: aantal kiezen (max. wat er nog is) en de knop "Reserveer"; het aantal daalt in een Firestore-transactie, zodat twee klanten niet samen het laatste pakket krijgen (K8). De security rules voor `reservations` en voor het verlagen van het aantal mee aanpassen en testen
- [x] Na een reservatie de ophaalcode van 6 tekens tonen (Figma "7 - Ophaalticket") (K9)
- [x] "Bestellingen": actieve en vroegere reservaties met status, ook offline via Room (`CachedReservation`) (K10)
- [x] "Vandaag" bij de handelaar: aantal reservaties per pakket, realtime (H5, rest) en de reservaties van een pakket bekijken (Figma "11b")

## Tegen de week erna (16/12)
- [ ] Favorieten: hartje op het detail en de pakketkaart, lokaal in Room (`FavoriteStore`), eigen tabblad (K12)
- [ ] G1/G2/G3 nalopen op alle schermen (geen internet, rotatie, laadindicatoren)
  - Al gezien: "Ontdekken" toont zonder internet de bewaarde lijst zonder melding
  - Bevestigd: opstarten zonder internet en zonder bewaard profiel logt de gebruiker uit, zonder uitleg
  - Klein: bij "Nieuw pakket" staat de foutmelding half achter de knop
  - Klein: de kaart van de klant en de reservaties van een pakket hebben geen laadindicator
- [ ] Should's als de Must's af zijn: reservatie annuleren (K11), reservatie als opgehaald markeren (H6)

## Vragen voor de docent
- (zie week 4: `TakePicture`, navigatiebalk, datamodel, privacytekst, realtime zonder internet)
