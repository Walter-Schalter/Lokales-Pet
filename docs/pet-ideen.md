# Pet-Ideen

Sammelstelle für alles, was nach der Prüfliste (`docs/pet-audit.md`) kommen kann.
Hier stehen Ideen, keine Aufträge: Umgesetzt wird nur, was ausdrücklich freigegeben ist.

**Status:** 💡 Idee · ✅ freigegeben · 🔨 in Arbeit · 🎉 fertig · ❌ verworfen
**Aufwand (grob geschätzt):** S = klein · M = mittel · L = groß · XL = eigenes Projekt

## Grundregeln für jede Idee

- Begleiter, kein Tamagotchi: keine Pflichten, kein Hunger, keine Schuldgefühle.
- Gelerntes und Erinnerungen bleiben auf dem Handy. Nur das Wetter darf ins Internet.
- Benachrichtigungen: nur Paketnamen nutzen, nie Inhalte lesen.
- Es stört nie: keine Taps abfangen, keinen Text und keine Knöpfe verdecken.
- Besonderes passiert selten, damit es besonders bleibt.
- Akku zuerst: keine Animation bei ausgeschaltetem Display.

## Vorher noch offen

Aus der Prüfliste:

1. Punkt 11: Alltag lernen

## Übersicht

| Nr. | Idee | Aufwand | Status |
|---|---|---|---|
| 1 | Weihnachten und Silvester | S | 🎉 |
| 2 | Kamera als Teil der Welt | M | 💡 |
| 3 | Ausflug zur Tastatur | L | 💡 |
| 4 | Fotoalbum | M | 💡 |
| 5 | Wecker am Bett | S | 💡 |
| 6 | Paket | S | 💡 |
| 7 | Jahreszeiten | M | 💡 |
| 8 | Besuch von anderen Pets | L | 💡 |
| 9 | Live-Hintergrund mit ganzem Haus | XL | 💡 |
| 10 | Balkon mit Raucherpause | M | 🎉 |

## Die Ideen

### 1. Weihnachten und Silvester

- Weihnachtsbaum im Wohnzimmer, etwa vom 1. Dezember bis 6. Januar.
- Kleines Feuerwerk an Silvester um Mitternacht, wenn das Display an ist.
- Läuft nur über das Datum, danach verschwindet alles von selbst.
- **Umgesetzt (22.12.2026):** Baum zwischen Fernseher und Stehlampe, Geschenk am Baum vom 24. bis 26. Dezember, Feuerwerk mit Wunderkerze.

### 2. Kamera als Teil der Welt

- Das Pet angelt im Kameraloch, wirft eine Münze hinein oder schaut neugierig rein.
- Ganz selten zieht es einen besonderen Fund für das Schatzglas heraus.
- Gibt es schon: Angeln, aber nur auf dem Balkon und nicht im Kameraloch (`lr_fishing`).
- Offen: Wie oft darf das passieren?

### 3. Ausflug zur Tastatur

- Es klettert ab und zu an einem Seil herunter, sitzt auf der Kante der Tastatur und schaut beim Tippen zu.
- Variante: Es lugt kurz am Bildschirmrand hervor.
- Schließt sich die Tastatur, klettert es ohne Sprung zurück.
- Es bekommt nie mit, was getippt wird. Bei Passwortfeldern, im Vollbild und in Banking-Apps bleibt es oben.
- Bisher bleibt das Pet beim Tippen absichtlich oben in der Statusleiste. Diese Idee würde das ändern.
- Offen: Abschaltbar machen, und in welchen Apps erlaubt?

### 4. Fotoalbum

- Pixel-Polaroids von gemeinsamen Momenten: erster Schnee, seltener Fund, 100. Tag.
- Nur schöne Momente, keine Statistik über die Handyzeit.
- Das Pet zeichnet die Szenen selbst nach, es entstehen keine echten Screenshots.
- Offen: Einzelne Bilder löschen und exportieren?

### 5. Wecker am Bett

- Ist im Handy ein Wecker gestellt, steht ein kleiner Wecker neben dem Bett.
- Das Pet wacht zur Weckzeit mit auf.

### 6. Paket

- Meldet sich eine Paket-App wie DHL, schleppt es einen Karton herein.
- Reagiert nur auf den Paketnamen der App. Es weiß also nicht, ob das Paket wirklich da ist.

### 7. Jahreszeiten

- Kleine Deko je Jahreszeit, zum Beispiel Ventilator im Sommer und Laub im Herbst.
- Baut auf der Datumslogik aus Idee 1 auf.

### 8. Besuch von anderen Pets

- Ein Freund mit der App scannt einen QR-Code, dann taucht das Pet bei ihm als Gast auf und bringt etwas mit.
- Ohne Server. Im Code stecken nur Name, Aussehen und Mitbringsel.
- Offen: Lohnt sich erst, wenn noch jemand die App nutzt.

### 9. Live-Hintergrund mit ganzem Haus

- Das ganze Haus groß auf dem Startbildschirm, die Leiste ist der Dachboden.
- Das Pet läuft zwischen beidem hin und her.
- Offen: Akkuverbrauch zuerst mit einem kleinen Prototyp prüfen.

### 10. Balkon mit Raucherpause

- Balkon rechts von der Kamera, nur sichtbar, solange das Pet draußen ist.
- Entschieden: Der neue Balkon rechts ersetzt den bisherigen Balkon-Raum links.
- Ablauf: Tür auf, Balkon erscheint, ans Geländer lehnen, rauchen mit Pixel-Rauch, ausdrücken, reingehen, Balkon verschwindet.
- Zufällig alle 30 bis 60 Minuten, nur wenn wach und Display an, verpasste Pausen nicht nachholen.
- Bei zu wenig Platz neben den Statussymbolen verschieben, nichts verdecken.
- Ausweichen (neu, 22.12.2026): Muss das Pet länger nach rechts (Musik, Anruf, Timer, Navi, zu viele Icons), geht es dort
  auf den Balkon, statt nur dazustehen: anlehnen, sitzen, Kaffee, in die Ferne schauen, bei Musik mitwippen. Die Raucherpause
  behält auch dann ihren Abstand. Uhr-Blick und Anlehnen am Akku bleiben kurz und ohne Balkon.
- Varianten: Schirm bei Regen, Mütze bei Kälte, Sterne nachts, morgens Kaffee, selten eine Taube.
- Bei einer Benachrichtigung ausdrücken und reingehen.
- Silvesterfeuerwerk vom Balkon aus ansehen.
- Schalter: Raucherpause, nur Kaffee oder aus.
- **Umgesetzt (22.12.2026):** alles oben. Der Abstand gilt auch, wenn die Pause wegen Platzmangel ausfällt: Sie wartet
  höchstens fünf Minuten und entfällt dann.

## Vorgeschlagene Reihenfolge

1. Weihnachten und Silvester (Nr. 1), darf wegen des Datums vorgezogen werden
2. Kamera (Nr. 2)
3. Tastatur (Nr. 3)
4. Fotoalbum (Nr. 4)
5. Danach nach Lust und Laune

## Eingang für neue Ideen

Einfach eine Zeile dazuschreiben, sortiert wird später.

- Ladekabel: Beim Laden zieht es ein kleines Kabel ins Zimmer und macht es sich daneben gemütlich
- Kopfhörer: Beim Verbinden setzt es welche auf und wippt mit (gibt es schon)
- Schwerkraft: Rutscht beim Kippen, hält sich beim Schütteln fest. Sensor nur bei Display an (gibt es schon zum Teil: stemmt sich beim Kippen dagegen, beim Schütteln wird ihm schwindelig)
- Taschenlampe: Setzt eine Sonnenbrille auf (gibt es schon, im Wechsel mit einer Laterne)
- Eigene Hobbys: Malt, gärtnert oder baut über Tage an etwas, nichts kann verderben (gibt es schon zum Teil: malt und gießt, aber ohne Fortschritt über Tage)
- Träume: Nachts Denkblase mit einem Erlebnis vom Tag
- Besucher: Ganz selten Katze, Geist oder Mini-Ufo (gibt es schon zum Teil: Katze und Mini-Ufo, kein Geist)
- Geheimnisse: Versteckte Reaktionen zu besonderen Uhrzeiten, Tagen und Akkuständen
- Umräumen: Möbel selbst umstellen, neue Farben über Funde freischalten
- Kleine Geschichten: vorhandene Animationen zu Abläufen verbinden, z. B. kochen, Pizza zur Couch tragen, fernsehen
- Die Katze bleibt: wird über Wochen zutraulicher und schläft irgendwann auf der Couch
- Funde können was: Eichel wird Pflanze, Sternsplitter leuchtet nachts, Schlüssel öffnet etwas
- Eigene Bilder: Gemaltes hängt danach an der Wand
- Vorlieben: entwickelt über Wochen eigene Lieblingsbeschäftigungen
- Geheimer Raum: bei vollem Schatzglas öffnet der Schlüssel eine Kellertür mit Platz für alle Funde
- Nach dem Baden direkt zum Handtuchregal gehen (jetzt sind Wanne und Abtrocknen voneinander unabhängig)
- Kerze am Abend öfter: In der Bevorzugungsliste für abends stand eine ID, die es nicht gibt (`act_candle_chill`, wirkungslos entfernt). Gemeint war wohl `act_evening_candle`
- Kleiner Fehler: Beginnt eine Sprachaufnahme genau dann, wenn der Ball in der Kamera verschwindet, könnte der Kamera-Blitz stehen bleiben (`startVoiceChat` setzt `ballPortalFlashActive` nicht zurück)

## Verworfen

Mit kurzem Grund, damit nichts doppelt diskutiert wird.

-
