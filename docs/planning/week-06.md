# Week 06 (9/12 – 16/12)

Doel: alle Must's af. Daarna alleen nog afwerken, Should's, een eigen feature en de presentatie (6/1).

## Wat is af
- G1: opstarten zonder internet logt de gebruiker niet meer uit. De rol komt eerst uit de kopie van het profiel op de telefoon; alleen een ontbrekend of onleesbaar profiel logt nog uit
- G1: "Ontdekken" zegt "Offline – deze lijst kan verouderd zijn" als de lijst uit de cache komt, en bij een lege lijst offline staat er "Geen internet" in plaats van "geen pakketten". De balk komt na 2 seconden, zodat hij niet flitst bij een gewone start
- G1: de foutmelding bij "Nieuw pakket" staat nu boven de knop en is altijd volledig zichtbaar. Bij een fout in een veld scrolt het formulier naar de eerste fout
- G3: laadindicator op de kaart van de klant en bij de reservaties van een pakket. "Nog geen reservaties" staat er pas nadat de lijst gelezen is zonder fout
- Alles opnieuw getest op de emulator (offline herstarten als klant en handelaar, formulier met fouten, kaart, reservaties) en 262 unit tests slagen
- K12 favorieten: het hartje op de pakketkaart en het detail markeert de winkel van het pakket (pakketten verdwijnen elke dag, een winkel blijft). Het tabblad Favorieten toont de bewaarde winkels met "N pakketten nu beschikbaar" en werkt offline; een tik op de kaart opent het dichtstbijzijnde pakket, het hartje haalt de favoriet weg. Bewaard in Room (`FavoriteShop`, `FavoriteStore`) met de sleutel klant + winkel, zodat twee accounts op één telefoon elk hun eigen favorieten houden
- Echte Room-migratie van versie 3 naar 4 (`MIGRATION_3_4`, geen wissen meer): getest met een instrumented test op de emulator en met een echte upgrade van de oude app, waarbij de bestellingen bleven staan en de tabel `favorite_shop` erbij kwam. Het hartje schakelt in één transactie, dus snel tikken eindigt altijd goed (270 unit tests en 6 instrumented tests slagen)

- G2 rotatie: alle schermen op de emulator gekanteld (staand, liggend, weer staand) en de zichtbare teksten vergeleken: login (ingetypte tekst), registreren (rol en velden), Ontdekken (filter, hartje), Kaart (winkelkaart open, verschoven kaart), pakketdetail (gekozen aantal), Bestellingen, Favorieten, Vandaag, Mijn winkel (bewerkte naam, open categoriemenu) en Nieuw pakket (ingevulde velden, open klok). Er ging nergens iets verloren. Aangepast voor de liggende stand: de reservatiebalk staat op één rij en de foto van het detail is lager; de winkelkaart op de kaart past nu helemaal (de balk erboven maakt plaats zolang de kaart open is); de kaart houdt positie en zoom bij het draaien (`MarkerMap`); het categoriemenu blijft open (`rememberSaveable`)

- Vorige bestellingen in pagina's van 5 met "Toon meer (nog N)"; het aantal zichtbare staat in de ViewModel, dus het blijft bij draaien
- H6 afhalen door de handelaar: knop "Bestelling afhalen" op Vandaag. Code intypen (kleine letters of streepjes mogen, `normalizePickupCode`) of de QR-code scannen (ZXing `zxing-android-embedded`, werkt offline). Foute code, al opgehaald, geannuleerd en "nog niet" geven elk een eigen melding; zonder internet zegt het "geen internet". Markeren gebeurt in één transactie
- Security rules voor "opgehaald": alleen de handelaar van de winkel, alleen van `reserved` naar `collected`, alleen samen met de juiste ophaalcode (`collectedWithCode`) en een servertijd, en er mag niets anders veranderen. Uitgerold en getest op het echte project met `scripts/test-package-rules.mjs`: 73 van de 73 gevallen kloppen, waaronder 16 nieuwe voor H6
- De klant kiest op het ticket en bij een actieve bestelling tussen "Code" (zoals het was) en "QR-code". De QR-tekst is `LR:` + de code. Een test leest de QR terug met dezelfde bibliotheek als de scanner, en een tweede lezer (jsQR) las de QR van het scherm als `LR:FTD4WG`
- Twee bestellingen bij dezelfde handelaar worden één: een tweede reservatie van dezelfde klant bij dezelfde winkel op dezelfde dag, terwijl de eerste nog niet is afgehaald, krijgt de ophaalcode van de eerste. De klant ziet één ticket met alle pakketten en één totaal, de handelaar voert één code in en alles wordt in één keer afgehaald. Zo is er geen nieuw datamodel nodig en blijven de security rules voor reserveren hetzelfde
- 323 unit tests slagen

- H7 pakket aanpassen: knop "Aanpassen" op elke pakketkaart bij Vandaag opent hetzelfde formulier als "Nieuw pakket", ingevuld met het bestaande pakket (titel, beschrijving, prijzen, aantal, uur, foto). De dag en de eigenaar blijven. Het aantal wordt alleen geschreven als de handelaar het wijzigt, zodat een klant die ondertussen reserveerde niet overschreven wordt; een uitverkocht pakket (0) kan zonder aantal aangepast worden. Wie al reserveerde, houdt prijs, titel en ophaaluur van dat moment (er staat een melding bij het formulier). De bestaande rules volstaan; 7 nieuwe regeltestgevallen (80 van 80 slagen)

- K11 reservatie annuleren: knop "Annuleren" per bestelling (met bevestiging) zolang het ophaalvenster nog niet begonnen is; daarna staat er een uitleg. Eén transactie per reservatie: status wordt `cancelled` en het pakket krijgt zijn aantal terug. De rules controleren dat server-side (eigen reservatie, enkel reserved naar cancelled, juiste aantal terug, tijd van de server, venster niet begonnen). 99 van 99 regeltestgevallen slagen. Bestellingen van een andere dag tonen nu de datum in plaats van "Vandaag"

## Problemen / niet gelukt
- (nog in te vullen)

## Tegen volgende week (16/12)

### Must (eerst)
- [x] K12 favorieten: hartje op het detail en de pakketkaart, lokaal in Room (`FavoriteStore`), eigen tabblad. Met een echte Room-migratie (versie 3 naar 4), zodat favorieten niet gewist worden
- [x] G1: "Ontdekken" zegt het als de lijst zonder internet komt
- [x] G1: opstarten zonder internet logt de gebruiker niet meer uit
- [x] G1: de foutmelding bij "Nieuw pakket" is volledig zichtbaar
- [x] G2: alle schermen draaien, ook de nieuwe
- [x] G3: laadindicator op de kaart van de klant en bij de reservaties van een pakket

### Should (daarna)
- [x] K11: reservatie annuleren zolang het ophaalvenster niet begonnen is; het pakket komt terug beschikbaar (transactie en security rules)
- [x] H6: reservatie als opgehaald markeren na controle van de ophaalcode (security rules)
- [x] H7: een pakket aanpassen (offline halen werkt al)
- [ ] G4: dark mode (kleurenschema en app-icoon zijn af). Eerst kiezen hoe: de app start nu altijd in light, dus bijvoorbeeld een schakelaar in het profielmenu

## Tegen de week erna (23/12)
- [ ] Wat van de lijst hierboven niet af raakte
- [ ] Eén kleine eigen extra feature (extra punten)
- [ ] Testen op een echte telefoon (camera, GPS, snelheid) en de reset-mail controleren
- [ ] Presentatie voorbereiden: demoflow, en elk een stuk code kunnen uitleggen (transactie, security rules, Room, kaart, reverse geocoding)

## Vragen voor de docent
- Moeten de collecties en velden exact zijn zoals in de opgave (`bags`, `stores`, `quantityLeft`, tijden als Timestamp, `location` als GeoPoint)? Wij gebruiken `packages` en `shops` met eigen veldnamen. Nog niet beantwoord (zie week 4).
- Zie week 4 voor de andere open vragen (`TakePicture`, navigatiebalk, privacytekst, realtime zonder internet).
