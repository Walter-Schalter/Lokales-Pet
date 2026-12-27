# CLAUDE.md – Pixel-Pet (Lokales-Pet)

Android-App (Kotlin, klassische Views, Netzwerk nur für Live-Wetter in `WeatherTrigger`): ein 24×24-Pixel-Haustier lebt
als Overlay in der Statusleiste und reagiert auf die gerade offene App, Sensoren und Systemereignisse.
Package: `com.pixelpet.companion`, minSdk 26, target/compileSdk 37, Java 17.

## Arbeitsweise für Claude (Tokens sparen)

- Diese Datei ist die Übersicht: **nicht das ganze Repo lesen.** Erst die Tabelle „Wo finde ich was“ nutzen,
  dann gezielt mit `grep -n` suchen und nur die betroffenen Abschnitte lesen.
- `PetEngine.kt` (~5800 Zeilen), `BaseSprites.kt` und `PropSprites.kt` **nie komplett lesen**, sondern nur die
  gesuchte Funktion bzw. das gesuchte Sprite per `grep -n` anspringen.
- **Verlauf:** `docs/verlauf.md` nur bei Bedarf gezielt durchsuchen (`grep -n`), nie komplett lesen. Neue Verlaufseinträge
  kommen nur dorthin, nicht in diese Datei.
- **Offene Aufgaben** stehen in `docs/pet-audit.md` (Punkte ohne ✅) und `docs/pet-ideen.md` (nur umsetzen, was der Nutzer
  ausdrücklich freigibt).
- Nach jedem fertigen Feature: Eintrag in `docs/verlauf.md`, Punkt in der Aufgabenliste abhaken, „Wo finde ich was“, „Fallstricke“
  und die Dateien unter „Mehr Details“ nur anpassen, wenn sich dort etwas ändert.
- Leon programmiert nicht: am Ende kurz und einfach sagen, was neu ist und was er am Handy testen soll.
- **Git: immer direkt auf `main` committen und pushen, keine eigenen Branches anlegen.** Ausnahme: Leon sagt
  vorher, dass noch nichts gepusht werden soll.
- **Punkte aus den Aufgabenlisten einzeln fertig machen:** testen, committen, Verlauf ergänzen, erst dann den nächsten anfangen.
  Bei mehreren beauftragten Punkten ohne Rückfrage durcharbeiten.
- **Build-/Test-Ausgaben kurz halten:** Gradle immer mit `-q` und gekürzter Ausgabe, z. B.
  `gradle -q testDebugUnitTest 2>&1 | tail -40`. Bei Fehlern nur die betroffene Stelle gezielt nachsehen
  (`grep -n -A5 'error:\|FAILED'`), nicht das ganze Log erneut ausgeben.
- Nur Tests der geänderten Bereiche laufen lassen (`--tests '*ZoneTest*'`), die volle Suite einmal am Ende.
- Sparsam heißt nicht ungenau: vor Änderungen die betroffene Funktion vollständig lesen, nach Änderungen testen.
- **Nach dem Push auf `main` auf den GitHub-Build warten**, mit EINEM stillen Befehl (nicht wiederholt einzeln abfragen):
  `until s=$(gh api "repos/Walter-Schalter/Lokales-Pet/actions/runs?per_page=1&head_sha=$(git rev-parse HEAD)" --jq '.workflow_runs[0]|.status+" "+(.conclusion//"")'); [[ $s == completed* ]]; do sleep 30; done; echo "$s"`
  Bei `failure`: Fehler gezielt im Log suchen und beheben. Erst bei `success` melden: „APK ist fertig, jetzt neu installieren.“

## Wo finde ich was

| Ich will … | Datei / Stelle |
|---|---|
| neue Reaktion auf eine App | Paket → Kategorie: `state/WorldContext.kt` (`AppCategoryClassifier`), Kategorie → Verhalten: `PetEngine.maybeTriggerAppContextReaction`, Animation: `behaviors/AppContextBehaviors.kt` |
| neues Verhalten/Animation | `behaviors/*.kt` (Keyframes), registrieren in `behaviors/BehaviorRegistry.kt` (`ALL`), Auswahl/Gewichtung in `engine/BehaviorDirector.kt` |
| neuen Sensor/System-Trigger | `triggers/<Name>TriggerMonitor.kt` → `triggers/TriggerEvent.kt`, Reaktion in `behaviors/TriggerBehaviors.kt`, Verarbeitung `PetEngine.onTrigger` |
| Aussehen/Pixel-Art | `sprites/BaseSprites.kt` (Körper), `EmoteSprites`, `PropSprites`, `OutfitSprites`, `VisitorSprites`, `RareEventSprites`, `IdleActivitySprites`; Farben `sprites/PetPalette.kt` |
| Outfits/Jahreszeiten/Feiertage | `sprites/OutfitSprites.kt`, `triggers/SeasonAndHolidayResolver.kt`, UI `ui/WardrobeSection.kt` |
| Einstellungen/Rechte-Screen | `ui/MainActivity.kt`, `res/layout/activity_main.xml`, Werte in `state/PetPreferences.kt` |
| Position/Statusleisten-Zone | `engine/ZoneGeometry.kt` (Zuhause links, Aussichtspunkt rechts der Kamera), Roh-Bounds `service/ScreenBoundsReader.kt`; Einstellung „Benachrichtigungen als Punkt“ = `PetSettings.notificationsAsDot` |
| Live-Chip links (Musik/Anruf/Timer/Navi → Pet rechts) | `triggers/LiveChipTracker.kt`, Auswertung in `PetEngine.manageZones` (`LIVE_CHIP`), Erkennung in `PetAccessibilityService` (`TYPE_NOTIFICATION_STATE_CHANGED`), exakt über `PetNotificationListener` (Musik dort nur bei spielendem Player, `isMusicActive` allein reicht nicht) |
| Kalibrierung (5 Regler, Linien, Testlauf) | Logik `engine/ZoneCalibration.kt`, UI `ui/CalibrationSection.kt`, Linien `StatusBarZoneOverlayView`, Live-Vorschau `PetWorldState.zoneCalibration` → `PetOverlayService.handleZoneCalibrationChanged`, Testlauf `PetQuickCommand.TestZoneCrossing` |
| Seitenwechsel-Varianten (Tunnel, Tür, Untendurch, Drübersprung) | Ablauf/Keyframes `engine/ZoneCrossingAnimator.kt` (`ZoneCrossingPlanner` = Gewichtung, `TEST_PLANS` = Testlauf-Liste), Engine `PetEngine.startZoneCrossing`/`startCrossingAnimator`/`finishCrossing`/`buildCrossingSnapshot` (Zustand `ZONE_CROSSING`), Clipping `PetRenderSnapshot.cameraClip` → `PetView` (`clipOutRect`), Tür/Augen `StatusBarZoneOverlayView` (5b/5c) |
| Zwei-Zonen-Leben (Seitenwechsel, Uhr, Akku-Icon, Benachrichtigungs-Icons) | `PetEngine.manageZones` + Abschnitt „two zones“, Animationen `behaviors/ZoneBehaviors.kt`, Icons exakt über `PetNotificationListener`, sonst Schätzung `triggers/NotificationIconEstimator.kt` |
| Räume, Möbel, Möbelaktivitäten, Balkon, Fundstücke, Weihnachtsbaum, Feuerwerk | Eigene Tabelle in `docs/raeume.md`, vor Arbeiten daran lesen |
| Spaziergang ans linke Ende | `PetEngine.maybeStrollLeft`/`startLeftStroll` (langsam: `calmWalk`), Rast `ZoneBehaviors.LEFT_END_REST`, Testlauf `PetQuickCommand.TestLeftStroll` |
| Alltag lernen (Aufwachzeit, erste App, Handy-weg-Zeit) | Logik `engine/DailyRoutine.kt` (`DailyRoutine`, `RoutineLog`, `LearnedRoutine`; Tag beginnt 04:00), Engine `PetEngine.onRoutineScreenPower`/`onRoutineAppOpened`/`maybePlayRoutineMorningGreeting`/`maybeRoutineEveningYawn`, Verhalten `behaviors/RoutineBehaviors.kt`, Prefs-Key `routine_log` in eigener Datei `pixel_pet_learned` (nie im Backup), Karte „Was das Pet gelernt hat“ `ui/RoutineSection.kt`, Testlauf `PetQuickCommand.TestRoutine` |
| Kleine Erfolge (Wecker sofort aus, Pause nach langem Scrollen) | Logik `engine/SmallWins.kt` (`SmallWinTracker`, `SmallWin`), Engine `PetEngine.maybeCelebrate`, Verhalten `behaviors/SmallWinBehaviors.kt`, Wecker-Start `WorldSignal.AlarmAlertPulse` → `TriggerEvent.AlarmAlertShown` (aus `PetAccessibilityService`), Testlauf `PetQuickCommand.TestSmallWin` |
| Mitreden bei Sprachaufnahme | `triggers/MicRecordingTriggerMonitor.kt`, `behaviors/VoiceChatBehaviors.kt`, `PetEngine.startVoiceChat` |
| Vollbild, offene Leiste, Sperrbildschirm | `service/SystemWindows.kt`, `PetOverlayService.setHiddenByShade` |
| Wetter (einzige Internetverbindung) | `triggers/WeatherTrigger.kt` (`WeatherFetchPolicy`) |
| Effekte in der Zone (Wetter, Ball …) | `ui/StatusBarZoneOverlayView.kt` (+ `ZoneOverlaySnapshot` in `engine/PetState.kt`) |
| Render-Loop/FPS/Akku | `service/PetOverlayService.kt` (`scheduleLoopForSnapshot`, `LoopMode`) |
| Autostart nach Neustart/Update | `service/PetAutoStart.kt` (`shouldStart`, `PetAutoStartReceiver`), Aufruf auch in `PetAccessibilityService.onServiceConnected` |
| Schlaf/Nickerchen, Scroll-/Akku-Hinweis | `BehaviorDirector.shouldEnterSleep`, `triggers/ScrollTracker.kt`, `triggers/LowBatteryNotice.kt` |
| Tests | `app/src/test/java/com/pixelpet/companion/{engine,service,sprites,triggers}/` |

## Fallstricke

- **Uhren:** Die Engine bekommt immer `petClock.now()` (`FreezableClock`, steht bei offener Leiste still). Alles, was Neustarts
  überdauert, rechnet mit der Wanduhr (`epochClockMs`).
- **Kamera:** Das Pet darf nie über dem Kameraloch liegen. `currentSnapshot` verschiebt Frames ohne `CameraClip`. Bricht ein
  Seiten- oder Raumwechsel ab, geht es an der sichtbaren Stelle weiter (`settleCrossing`, `abortRoomChange`).
- **Overlay-Reihenfolge:** Das Zonen-Overlay liegt unter dem Pet. Sitzen heißt anheben und den Teil unter der Möbelkante
  ausblenden (`SeatClip`).
- **Räume:** Bei Live-Chip ist links kein Raum. Benachrichtigungs-Icons lassen Möbel wegfallen, daher Aktivitäten nur bei
  sichtbarem Möbel (`furnitureVisibleFor`). Neue Aktivitäten in `RoomActivities` eintragen, `RETIRED` startet nie von selbst.
- **Balkon:** `updateBalcony` läuft erst nach `evaluateState`. Wer direkt bei der Ankunft `balcony.isOpen` braucht, ruft es
  vorher auf. Balkon nie von Hand schließen, er folgt Zone und `LookoutPurpose` (neue Zwecke dort eintragen).
- **Aufräumen:** Wer Spiele, Wechsel und Einladungen beendet, ruft `PetEngine.stopAllPlay()` auf (Unterschiede als Parameter),
  keine eigenen Aufräumblöcke.
- **Möbel-Upgrades:** Die Reihenfolge entsteht aus `RoomCompositions`, gespeichert ist nur die Schrittzahl. Saisonale Möbel
  gehören deshalb nicht hinein (`seasonal`).
- **Akku:** höchstens 60 fps (`FrameLimiter`). Der Raum-`tick` zählt nur, wenn etwas animiert ist, sonst zeichnet das Overlay
  dauernd neu.
- **Schlaf:** tagsüber erst nach 10 min ohne Nutzung, Nickerchen höchstens 10 min, immer im Bett, wenn Räume da sind.
- **Systemfenster:** Sperrbildschirm und offene Leiste sind dasselbe Fenster, nur `isKeyguardLocked` trennt sie. Lautstärke
  und Pop-ups sagen nichts über Vollbild.
- **Accessibility:** unterscheidet beim Wecker nicht „Aus“ und „Schlummern“ und sieht nicht, wenn Benachrichtigungen verschwinden.
- **Gelerntes** liegt in `pixel_pet_learned.xml` und bleibt aus dem Backup ausgeschlossen (`data_extraction_rules.xml`,
  `backup_rules.xml`). Bei Pause oder ausgeschaltetem Lernen wird nichts gesammelt.

## Build & Tests

- `gradle testDebugUnitTest` – JVM-Unit-Tests (`app/src/test/...`: PetEngine, SpriteRenderer, BehaviorDirector, Triggers)
- `gradle assembleRelease` – signiert nur, wenn `KEYSTORE_FILE` & Co. gesetzt sind
- CI: `.github/workflows/build.yml` (Push auf `main` → Tests, signiertes APK, GitHub-Release `latest`)
- Kein Gradle-Wrapper im Repo; CI nutzt Gradle 9.3.1 (in der Cloud-Umgebung: `/opt/gradle-9.3.1/bin/gradle`,
  das `gradle` im PATH ist 8.14 und zu alt). Lokal braucht der Build das Android-SDK
  (Platform `android-37.0`, Build-Tools 36.0.0) über `ANDROID_HOME` oder `local.properties`.

## Mehr Details (nur bei Bedarf lesen)

- `docs/architektur.md`: Pakete und Datenfluss, Erkennung der aktiven App, Zeichnen in der Statusleiste, Garderobe.
- `docs/raeume.md`: Räume, Möbel, Balkon, Fundstücke, Weihnachtsbaum und Feuerwerk.

## Konventionen

- UI-Texte auf Deutsch; Release-Commits als „Release vX.Y.Z: …“, `versionName` in `app/build.gradle.kts`.
- Engine-/Sprite-/Behavior-Logik ist reines Kotlin und JVM-testbar halten (in `engine/` importiert nur `SpriteRenderer` Android-Klassen).
- Datenschutz: keine Bildschirminhalte lesen, nur Paketnamen/Fenstergeometrie.
