# Plan: Audit Punkt 15, dann Punkt 10

**Ziel:** Erst den Code aufräumen, ohne dass sich das Pet anders verhält (einzige Ausnahme: das Lagerfeuer).
Danach mehr Leben links: neue Möbelziele, mehr Wege nach links, breite Zone sinnvoll nutzen.

## Schritte

Punkt 15
- [x] 1. Ausgemustertes Lagerfeuer (`rare_campfire`) nicht mehr von selbst, mit Test
- [x] 2. `stopAllPlay()` statt der ähnlichen Aufräumblöcke, echte Unterschiede als Parameter
- [x] 3. Tabelle `RoomActivities`: Raum, Möbel, Sitzplatz, Uhrzeit, Gewicht; die alten Listen lesen daraus
- [x] 4. Test für alle Verhaltens-IDs und die Tabelle

Punkt 10
- [x] 5. Drei neue Aktivitäten: am Fernseher umschalten, am Schrank stöbern, am Handtuchregal abtrocknen; Testlauf-Einträge
- [x] 6. Öfter ruhig bis ans linke Ende spazieren, dort kurz verweilen; Testlauf-Eintrag
- [x] 7. Breite linke Zone (Anfang 5 %): Möbel über die ganze Breite verteilen

Abschluss
- [ ] 8. Volle Tests und Lint, Audit abhaken, Verlauf und CLAUDE.md, „Später“ in den Eingang, Plan löschen

## Betroffene Dateien

`PetEngine.kt`, `Rooms.kt`, neu `RoomActivities.kt`, `BehaviorDirector.kt`, `RoomBehaviors.kt`, `CalibrationSection.kt`,
`PetState.kt`, Tests in `engine/`, Doku.

## Nicht angefasst

- Balkon (zieht später nach rechts um), rechte Zone, Seitenwechsel, Kalibrierung
- Gespeicherte Reglerwerte und Prefs
- Aufbau der Engine: kein Neuschreiben, keine neue Architektur

Bei Schritt 2 und 3 vergleicht ein temporärer Test viele simulierte Abläufe vor und nach dem Umbau Bild für Bild.

## Später

- Nach dem Baden direkt zum Handtuchregal gehen (jetzt sind Wanne und Abtrocknen voneinander unabhängig)
- Abends sollte die Kerze (`act_evening_candle`) wohl öfter kommen: In der Bevorzugungsliste stand eine ID, die es nicht gibt (`act_candle_chill`, wirkungslos entfernt)
- Sprachaufnahme genau in dem Moment, in dem der Ball in der Kamera verschwindet: Der Kamera-Blitz könnte stehen bleiben (`startVoiceChat` räumt `ballPortalFlashActive` nicht auf)
