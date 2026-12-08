# Week 05 (2/12 – 9/12)

Doel: de klant kan een pakket reserveren en krijgt een ophaalcode; de handelaar ziet de reservaties. Rond 16/12 moeten alle Must's af zijn.

## Wat is af
- Gebouwd op 8/12 (branch `feature-K8-reserveren`, lokaal; build, lint en 239 unit tests groen; **nog niet getest op de emulator**, de nieuwe security rules moeten eerst gepubliceerd worden):
  - K8: aantal kiezen en "Reserveer" op het pakketdetail; reservatie en lager aantal in één Firestore-transactie
  - K9: ophaalticket met code van 6 tekens
  - K10: "Bestellingen" (actief en vroeger) uit Room, ook offline
  - H5: "x van y gereserveerd" bij "Vandaag" en de ophaalcodes per pakket, realtime (zonder klantnamen)
- K5 (opmerking van de lector over `snapshots()`): al gebouwd op 1/12; met reserveren is nu ook te tonen dat het laatste pakket bij anderen verdwijnt

## Problemen / niet gelukt
- ...

## Tegen volgende week (9/12)
- [ ] Reserveren vanuit het pakketdetail: aantal kiezen (max. wat er nog is) en de knop "Reserveer"; het aantal daalt in een Firestore-transactie, zodat twee klanten niet samen het laatste pakket krijgen (K8). De security rules voor `reservations` en voor het verlagen van het aantal mee aanpassen en testen
- [ ] Na een reservatie de ophaalcode van 6 tekens tonen (Figma "7 - Ophaalticket") (K9)
- [ ] "Bestellingen": actieve en vroegere reservaties met status, ook offline via Room (`CachedReservation`) (K10)
- [ ] "Vandaag" bij de handelaar: aantal reservaties per pakket, realtime (H5, rest) en de reservaties van een pakket bekijken (Figma "11b")

## Tegen de week erna (16/12)
- [ ] Favorieten: hartje op het detail en de pakketkaart, lokaal in Room (`FavoriteStore`), eigen tabblad (K12)
- [ ] G1/G2/G3 nalopen op alle schermen (geen internet, rotatie, laadindicatoren)
- [ ] Should's als de Must's af zijn: reservatie annuleren (K11), reservatie als opgehaald markeren (H6)

## Vragen voor de docent
- (zie week 4: `TakePicture`, navigatiebalk, datamodel, privacytekst, realtime zonder internet)
