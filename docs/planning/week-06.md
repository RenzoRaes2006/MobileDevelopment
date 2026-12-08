# Week 06 (9/12 – 16/12)

Doel: alle Must's af. Daarna alleen nog afwerken, Should's, een eigen feature en de presentatie (6/1).

## Wat is af
- (nog in te vullen)

## Problemen / niet gelukt
- (nog in te vullen)

## Tegen volgende week (16/12)

### Must (eerst)
- [ ] K12 favorieten: hartje op het detail en de pakketkaart, lokaal in Room (`FavoriteStore`), eigen tabblad. Met een echte Room-migratie (versie 3 naar 4), zodat favorieten niet gewist worden
- [ ] G1: "Ontdekken" zegt het als de lijst zonder internet komt
- [ ] G1: opstarten zonder internet logt de gebruiker niet meer uit
- [ ] G1: de foutmelding bij "Nieuw pakket" is volledig zichtbaar
- [ ] G2: alle schermen draaien, ook de nieuwe
- [ ] G3: laadindicator op de kaart van de klant en bij de reservaties van een pakket

### Should (daarna)
- [ ] K11: reservatie annuleren zolang het ophaalvenster niet begonnen is; het pakket komt terug beschikbaar (transactie en security rules)
- [ ] H6: reservatie als opgehaald markeren na controle van de ophaalcode (security rules)
- [ ] H7: een pakket aanpassen (offline halen werkt al)
- [ ] G4: dark mode (kleurenschema en app-icoon zijn af). Eerst kiezen hoe: de app start nu altijd in light, dus bijvoorbeeld een schakelaar in het profielmenu

## Tegen de week erna (23/12)
- [ ] Wat van de lijst hierboven niet af raakte
- [ ] Eén kleine eigen extra feature (extra punten)
- [ ] Testen op een echte telefoon (camera, GPS, snelheid) en de reset-mail controleren
- [ ] Presentatie voorbereiden: demoflow, en elk een stuk code kunnen uitleggen (transactie, security rules, Room, kaart, reverse geocoding)

## Vragen voor de docent
- Moeten de collecties en velden exact zijn zoals in de opgave (`bags`, `stores`, `quantityLeft`, tijden als Timestamp, `location` als GeoPoint)? Wij gebruiken `packages` en `shops` met eigen veldnamen. Nog niet beantwoord (zie week 4).
- Zie week 4 voor de andere open vragen (`TakePicture`, navigatiebalk, privacytekst, realtime zonder internet).
