# CLAUDE.md – Pixel-Pet (Lokales-Pet)

Android-App (Kotlin, klassische Views, Netzwerk nur für Live-Wetter in `WeatherTrigger`): ein 24×24-Pixel-Haustier lebt
als Overlay in der Statusleiste und reagiert auf die gerade offene App, Sensoren und Systemereignisse.
Package: `com.pixelpet.companion`, minSdk 26, target/compileSdk 37, Java 17.

## Arbeitsweise für Claude (Tokens sparen)

- Diese Datei ist die Übersicht: **nicht das ganze Repo lesen.** Erst die Tabelle „Wo finde ich was“ nutzen,
  dann gezielt mit `grep -n` suchen und nur die betroffenen Abschnitte lesen.
- `PetEngine.kt` (~5500 Zeilen), `BaseSprites.kt` und `PropSprites.kt` **nie komplett lesen**, sondern nur die
  gesuchte Funktion bzw. das gesuchte Sprite per `grep -n` anspringen.
- **Verlauf:** `docs/verlauf.md` nur bei Bedarf gezielt durchsuchen (`grep -n`), nie komplett lesen. Neue Verlaufseinträge
  kommen nur dorthin, nicht in diese Datei.
- **Offene Aufgaben** stehen in `docs/pet-audit.md` (Punkte ohne ✅) und `docs/pet-ideen.md` (nur umsetzen, was der Nutzer
  ausdrücklich freigibt).
- Nach jedem fertigen Feature: Eintrag in `docs/verlauf.md`, Punkt in der Aufgabenliste abhaken, hier nur „Wo finde ich was“
  und „Fallstricke“ anpassen, wenn sich dort etwas ändert.
- **Git: immer direkt auf `main` committen und pushen, keine eigenen Branches anlegen.**
- **Pro Chat nur EINEN Punkt** aus den Aufgabenlisten umsetzen, danach committen, Verlauf ergänzen und stoppen.
- **Build-/Test-Ausgaben kurz halten:** Gradle immer mit `-q` und gekürzter Ausgabe, z. B.
  `gradle -q testDebugUnitTest 2>&1 | tail -40`. Bei Fehlern nur die betroffene Stelle gezielt nachsehen
  (`grep -n -A5 'error:\|FAILED'`), nicht das ganze Log erneut ausgeben.
- Nur Tests der geänderten Bereiche laufen lassen (`--tests '*ZoneTest*'`), die volle Suite einmal am Ende.
- Sparsam heißt nicht ungenau: vor Änderungen die betroffene Funktion vollständig lesen, nach Änderungen testen.
- **Nach dem Push auf `main` auf den GitHub-Build warten**, mit EINEM stillen Befehl (nicht wiederholt einzeln abfragen):
  `until s=$(gh api 'repos/Walter-Schalter/Lokales-Pet/actions/runs?per_page=1' --jq '.workflow_runs[0]|.status+" "+(.conclusion//"")'); [[ $s == completed* ]]; do sleep 30; done; echo "$s"`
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
| Räume (ein Raum links, Möbel, Raumtür, Raumwahl) | Daten/Logik `engine/Rooms.kt` (`PetRoom`, `RoomFurniture` = Maßtabelle in Pet-Pixeln (Pet = 24) + Upgrade-Reihenfolge, `RoomCompositions` = feste Plätze je Raum, `RoomLayout.place` = Skalierung/Statusleisten-Obergrenze, `RoomPlanner.choose` = Uhrzeit/Gewohnheit/App/Wetter, `BehaviorRooms` = Filter Raum/Uhrzeit, Zeilen in `RoomActivities`) (nur `PetRoom.HOME`, Balkon siehe unten), Tür `engine/RoomDoorAnimator.kt`, Pixel `sprites/RoomSprites.kt` (Stufen 0–2), Raum-Verhalten `behaviors/RoomBehaviors.kt`, Engine `PetEngine.maybeChangeRoom`/`runRoomChange`/`snapRoom`/`buildRoomSnapshot`/`furnitureFor`, Zeichnen `StatusBarZoneOverlayView.drawRoom`/`drawRoomDoor` (Schritt 0), Testlauf `PetQuickCommand.TestRoom` |
| **Neue Möbelaktivität** (Raum, Möbel, Sitzplatz, Uhrzeit, Gewicht) | eine Zeile in `engine/RoomActivities.kt` + Animation in `behaviors/RoomBehaviors.kt` (`SEAT_BEHAVIORS`/`INTERACTIONS`), Testlauf-Eintrag in `CalibrationSection.SEAT_TESTS`; `BehaviorIdsTest` prüft IDs und Tabelle |
| Balkon rechts (Ausweichen, Raucherpause, Taube) | Größe/Erscheinen/Pausen-Zeitplan/Taube `engine/Balcony.kt` (`BalconyLayout`, `BalconyStage`, `BreakTimer`, `PigeonVisit`), Verhalten und Auswahl `behaviors/BalconyBehaviors.kt` (`pick`, `breakFor`, `RAIN_IDS`), Engine `PetEngine.updateBalcony`/`startBalconyActivity`/`maybeBalconyBreak`/`endBreakForNotification`/`maybeStartPigeon`/`startBalconyTest`, Zeichnen `ZoneOverlaySnapshot.balcony`/`pigeon`, Taube `sprites/PigeonSprites.kt`, Einstellung `PetSettings.balconyBreak`, Testlauf `PetQuickCommand.TestBalcony` |
| Spaziergang ans linke Ende | `PetEngine.maybeStrollLeft`/`startLeftStroll` (langsam: `calmWalk`), Rast `ZoneBehaviors.LEFT_END_REST`, Testlauf `PetQuickCommand.TestLeftStroll` |
| Fundstücke & Möbel-Upgrades | Logik `engine/HomeCollection.kt` (`HomeCollector.maybeFind`/`maybeUpgrade`, `HomeInventory` v2 mit `upgradeSteps`), Farben fürs Schatzglas aus `sprites/HomeItemSprites.kt`, Brücke `engine/HomeScene.kt` (`HomeScene.check`, `HomeKeeper` = Speichern), Engine `PetEngine.maybeRunHomeCheck`/`startHomeEvent`, Verhalten `ZoneBehaviors.HOME_FIND`/`HOME_UPGRADE`, Prefs-Key `home_inventory`, Testlauf `PetQuickCommand.TestHome(upgrade)` |
| Alltag lernen (Aufwachzeit, erste App, Handy-weg-Zeit) | Logik `engine/DailyRoutine.kt` (`DailyRoutine`, `RoutineLog`, `LearnedRoutine`; Tag beginnt 04:00), Engine `PetEngine.onRoutineScreenPower`/`onRoutineAppOpened`/`maybePlayRoutineMorningGreeting`/`maybeRoutineEveningYawn`, Verhalten `behaviors/RoutineBehaviors.kt`, Prefs-Key `routine_log` in eigener Datei `pixel_pet_learned` (nie im Backup), Karte „Was das Pet gelernt hat“ `ui/RoutineSection.kt`, Testlauf `PetQuickCommand.TestRoutine` |
| Kleine Erfolge (Wecker sofort aus, Pause nach langem Scrollen) | Logik `engine/SmallWins.kt` (`SmallWinTracker`, `SmallWin`), Engine `PetEngine.maybeCelebrate`, Verhalten `behaviors/SmallWinBehaviors.kt`, Wecker-Start `WorldSignal.AlarmAlertPulse` → `TriggerEvent.AlarmAlertShown` (aus `PetAccessibilityService`), Testlauf `PetQuickCommand.TestSmallWin` |
| Möbel-Stil E (Strich + Akzente + Lichtschein) & Möbel-Interaktionen (Lampe, Ofen, Kühlschrank, Nachtlicht, Zudecken, Buch, Zigarette) | Pixel `sprites/RoomLineArt.kt` (`ACCENTS` je Möbel, `OPEN_ACCENTS`, Farben `LINE`/`INNER`/`FILL`), Zeichnen `StatusBarZoneOverlayView.drawRoom` (`drawGlow`, `drawBlanket`), Zustand `PetEngine.updateRoomInteractions` (Schaltmoment `RoomBehaviors.SWITCH_AT_MS`), Aufgaben `PetEngine.maybeRoomChore` (Kühlschrank zu, Essen raus; `BehaviorRooms.CHORES`), Vorbedingungen `interactionAllows`, Verhalten `RoomBehaviors.INTERACTIONS` + `TABLE_READ`, Zudecken `FurnitureSeat.tucked`/`TUCK_COVER_PET_PX` → `ZoneRoomSnapshot.blanket`, Testlauf „Möbel: …“ |
| Möbel benutzen (sitzen/liegen/TV/Bett-Schlaf) & Möbelfarben | Sitzplätze `engine/Rooms.kt` (`FurnitureSeat`, `FurnitureSeats` = Sitze, Zuordnung in `RoomActivities`, `place` = Anheben/Verdecken, `SLEEP` = Bett, `TV_BEHAVIORS`), Verhalten `RoomBehaviors.SEAT_BEHAVIORS`, Engine `PetEngine.seated`/`activeSeat`/`seatStandX`/`prepareBedSleep`, Verdecken `PetRenderSnapshot.seatClip` → `PetView` (`hiddenBelowRect`), Farben `sprites/RoomPalette.kt`, TV-Flimmern `StatusBarZoneOverlayView`, Testlauf `PetQuickCommand.TestSeat` |
| Weihnachtsbaum & Silvester-Feuerwerk (nur über das Datum) | Zeiträume `SeasonAndHolidayResolver.isChristmasTreeSeason`/`isNewYearFireworksTime`/`newYearWakeDelayMs`, Baum `RoomFurniture.CHRISTMAS_TREE` (`seasonal`), Platz `RoomLayout.withChristmasTree`, Pixel/Lichter `RoomSprites.TREE_LIGHTS`, Feuerwerk `engine/Fireworks.kt` (`FireworkShow`), Engine `PetEngine.maybeStartNewYearFireworks`/`planFireworks` (erst auf den Balkon)/`startFireworks`, Verhalten `behaviors/SeasonalBehaviors.kt`, Testlauf `PetQuickCommand.TestFireworks` |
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

## Aufbau (`app/src/main/java/com/pixelpet/companion/`)

| Paket | Inhalt |
|---|---|
| `service/` | `PetOverlayService` (Foreground-Service, besitzt Fenster + Render-Loop), `PetAccessibilityService` (App-Erkennung), `PetNotificationListener` (optional), `PetAutoStart`, `SystemWindows`, `PetTileService` (Quick-Settings-Kachel) |
| `engine/` | `PetEngine` (zentrale Zustandsmaschine), ausgelagert u. a. `ZoneGeometry`, `EyeController` (Blinzeln & Blickrichtung), `DustPuffSystem` (Staubwölkchen), `BehaviorDirector` (wählt Verhalten/Tageslaune), `SpriteRenderer` (Pixel → Bitmap, LRU-Cache), `PetState.kt` (Enums/Datenklassen) |
| `behaviors/` | Deklarative Verhaltensdefinitionen (`BehaviorDefinition` aus Keyframes), gesammelt in `BehaviorRegistry.ALL` |
| `sprites/` | Pixel-Art als String-Raster, Möbel als `RoomSprites`/`RoomLineArt` |
| `triggers/` | Sensor-/System-Monitore → `TriggerEvent` |
| `state/` | `PetWorldState` (Singleton, Brücke zwischen den Services), `PetPreferences`, `WorldContext.kt` (`AppCategory` + `AppCategoryClassifier`), `LedgeBounds` |
| `ui/` | `MainActivity` (Einstellungen/Rechte), Karten `WardrobeSection`, `CalibrationSection`, `RoutineSection`, `PetView` (zeichnet das Pet), `StatusBarZoneOverlayView` (Räume und Effekte), Action-Bar (`PetActionBarController` + Trampolin-Activity) |

Datenfluss: Accessibility-Service / Trigger-Monitore → `PetWorldState` bzw. `TriggerEvent` →
`PetOverlayService.observeWorldState()` → `PetEngine` (`updateAccessibilityWorld`, `onTrigger`, `tick`) →
`PetRenderSnapshot` → `applyRenderSnapshot()` → Views.

## Wie die aktive App erkannt wird

`service/PetAccessibilityService.kt` (Konfiguration: `res/xml/accessibility_service_config.xml`,
u. a. `flagRetrieveInteractiveWindows`):

1. Bei `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOWS_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED` (letzteres gedrosselt
   über `INSPECT_THROTTLE_MS`) und bei Fokus-Events läuft `inspectActiveWindows()`.
2. Je Fenster (`windows`):
   - `TYPE_APPLICATION`: Paketname, das aktive/fokussierte Fenster gewinnt, die eigene App wird ignoriert. Deckt es den
     ganzen Bildschirm ab → Kandidat für Vollbild.
   - `TYPE_INPUT_METHOD` → Tastatur-Bounds; `TYPE_SYSTEM` → `SystemWindows` trennt nach Größe (Balken, große Fläche, Pop-up).
   - Fallback: `rootInActiveWindow.packageName`; letzter Wert bleibt in `cachedPackageName`.
3. `AppCategoryClassifier.classify(pkg)` ordnet per Paketlisten/Suffixen einer `AppCategory` zu. Neue Kategorien **hinten**
   anfügen, damit bestehende Zuordnungen gleich bleiben. **Es wird nie UI-Text gelesen**, nur Paketnamen, Bounds, Fokus
   und `isPassword`.
4. Ergebnis geht über `PetWorldState.updateWindowInspection(...)` als `AccessibilityWorldSnapshot`
   an `PetEngine.updateAccessibilityWorld(...)`. Die Engine nutzt Kategorie, Tastatur (Pet bleibt absichtlich
   oben in der Statusleiste und spielt dort Tipp-Animationen; `LedgeBounds` ist ungenutzt),
   Passwortfeld (Pet versteckt sich) und Vollbild (`isFullscreenHiddenNow()` → Zustand `HIDDEN_FULLSCREEN`).

Zusätzlich liefert der Service Impulse (Tippen, Scrollen, Benachrichtigungen, Screenshot, Copy/Paste,
Wecker) über `PetWorldState.signals`.

## Wie das Pet in der Statusleiste gezeichnet wird

**Fenster** (`PetOverlayService.attachOverlayWindow`): zwei Overlay-Fenster, `Gravity.TOP|START`,
`LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS/SHORT_EDGES`, `FLAG_LAYOUT_IN_SCREEN|LAYOUT_NO_LIMITS|NOT_FOCUSABLE`:
- `PetView`: klein (Pet-Größe + seitlicher Rand für Emote-Blasen), wird per `updateViewLayout` bewegt.
- `StatusBarZoneOverlayView`: volle Breite über der Statusleiste, immer `NOT_TOUCHABLE`.

Fenstertyp (`resolveTargetWindowHost`): Ist der Accessibility-Service aktiv, wird dessen `WindowManager`
mit `TYPE_ACCESSIBILITY_OVERLAY` benutzt (darf über der Statusleiste liegen), sonst
`TYPE_APPLICATION_OVERLAY` (benötigt `SYSTEM_ALERT_WINDOW`). `maybeMigrateOverlayHost()` wechselt live.

**Position**: `readScreenBounds()` liest Display-Cutout und Insets → `PetScreenBounds`. Die Engine
setzt das Pet auf `statusBarAnchorY()` (Unterkante der Kamera-Aussparung bzw. `safeTopPx`);
`statusBarFloorY()` ist der „Boden“. Horizontal läuft es zwischen `minStatusBarZoneX()` und
`maxStatusBarZoneX()` der aktuellen Zone (links oder rechts der Kamera, Ränder aus der Kalibrierung).

**Render-Loop**: `refreshRenderNow()` → `petEngine.tick()` → `applyRenderSnapshot()`.
`scheduleLoopForSnapshot` wählt nach `LoopMode`: `MOVING_60_FPS` (Choreographer),
`STATIONARY_LOW_FPS` (Handler, 100–1000 ms) oder `STOPPED_0_FPS` (nur Weck-Timer).

**Pixel-Zeichnen**:
- `SpriteRenderer.getBitmap(PetAppearance)` setzt Body + Gesicht + Props + Outfit aus den
  String-Rastern in `sprites/` zu einem 24×24-ARGB-Bitmap zusammen (gecacht).
- `PetView.onDraw` skaliert es nearest-neighbour ins
  Ziel-Rect, plus 1-px-Schatten, Spiegelung bei Blickrichtung links, Rotation, Emote-Bitmap daneben.
- `StatusBarZoneOverlayView.onDraw` zeichnet `ZoneOverlaySnapshot` mit `drawRect`-Pixeln:
  Räume, Türen, Wetter, Besucher, Ball, Staub, Feuerwerk, Kalibrierlinien.

## Garderobe

`PetSettings.wardrobeOutfit` (`null` = automatische Rotation nach Jahreszeit) und
`wardrobeHolidayOverride` (Feiertag schlägt festes Outfit), aufgelöst in `SeasonAndHolidayResolver.resolveWardrobeOutfit`.
Eine Änderung löst in `PetEngine.updateSettings` den Wechsel samt Kamera-Portal aus.

## Konventionen

- UI-Texte auf Deutsch; Release-Commits als „Release vX.Y.Z: …“, `versionName` in `app/build.gradle.kts`.
- Engine-/Sprite-/Behavior-Logik ist reines Kotlin und JVM-testbar halten (in `engine/` importiert nur `SpriteRenderer` Android-Klassen).
- Datenschutz: keine Bildschirminhalte lesen, nur Paketnamen/Fenstergeometrie.
