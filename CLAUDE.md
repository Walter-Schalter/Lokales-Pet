# CLAUDE.md – Pixel-Pet (Lokales-Pet)

Android-App (Kotlin, klassische Views, Netzwerk nur für Live-Wetter in `WeatherTrigger`): ein 24×24-Pixel-Haustier lebt
als Overlay in der Statusleiste und reagiert auf die gerade offene App, Sensoren und Systemereignisse.
Package: `com.pixelpet.companion`, minSdk 26, target/compileSdk 37, Java 17.

## Arbeitsweise für Claude (Tokens sparen)

- Diese Datei ist die Übersicht: **nicht das ganze Repo lesen.** Erst die Tabelle „Wo finde ich was“ nutzen,
  dann gezielt mit `grep -n` suchen und nur die betroffenen Abschnitte lesen.
- `PetEngine.kt` (~5450 Zeilen), `BaseSprites.kt` und `PropSprites.kt` **nie komplett lesen**, sondern nur die
  gesuchte Funktion bzw. das gesuchte Sprite per `grep -n` anspringen.
- Nach jedem fertigen Feature: Abschnitt „Stand“ unten und ggf. „Wo finde ich was“ aktualisieren.
- **Git: immer direkt auf `main` committen und pushen, keine eigenen Branches anlegen.**
- **Pro Chat nur EINEN Punkt** aus „Offen / Ideen“ umsetzen, danach committen, Stand aktualisieren und stoppen.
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
| Position/Statusleisten-Zone | `engine/ZoneGeometry.kt` (Zuhause links / Aussichtspunkt rechts der Kamera; `notificationsWidthPx` = Icons oder Punkt), Roh-Bounds `service/ScreenBoundsReader.kt`; Einstellung „Benachrichtigungen als Punkt“ = `PetSettings.notificationsAsDot` (Schalter in der Kalibrierkarte) |
| Live-Chip links (Musik/Anruf/Timer/Navi → Pet rechts) | `triggers/LiveChipTracker.kt`, Auswertung in `PetEngine.manageZones` (`LIVE_CHIP`), Erkennung in `PetAccessibilityService` (`TYPE_NOTIFICATION_STATE_CHANGED`) |
| Kalibrierung (5 Regler, Linien, Testlauf) | Logik `engine/ZoneCalibration.kt` (`calibrate`, `withValue`, `CalibrationLine`, `ZoneCrossingVariant`), UI `ui/CalibrationSection.kt`, Linien `StatusBarZoneOverlayView` (Punkt 8), Live-Vorschau `PetWorldState.zoneCalibration` → `PetOverlayService.handleZoneCalibrationChanged`, Testlauf `PetQuickCommand.TestZoneCrossing` |
| Seitenwechsel-Varianten (Tunnel, Tür, Untendurch, Drübersprung) | Ablauf/Keyframes `engine/ZoneCrossingAnimator.kt` (`ZoneCrossingPlan`, `ZoneCrossingPlanner` = Gewichtung, `TEST_PLANS` = Testlauf-Liste), Engine `PetEngine.startZoneCrossing`/`startCrossingAnimator`/`finishCrossing`/`buildCrossingSnapshot` (Zustand `ZONE_CROSSING`), Clipping `PetRenderSnapshot.cameraClip` → `PetView` (`clipOutRect`), Tür/Augen `StatusBarZoneOverlayView` (5b/5c) |
| Zwei-Zonen-Leben (Seitenwechsel, Uhr, Akku-Icon, Benachrichtigungs-Icons) | `PetEngine.manageZones` + Abschnitt „two zones“, Animationen `behaviors/ZoneBehaviors.kt`, Icon-Schätzung `triggers/NotificationIconEstimator.kt` |
| Räume (Punkt 7: ein Raum links, Möbel, Raumtür, Raumwahl) | Daten/Logik `engine/Rooms.kt` (`PetRoom`, `RoomFurniture` = Maßtabelle in Pet-Pixeln (Pet = 24) + Upgrade-Reihenfolge, `RoomCompositions` = feste Plätze je Raum, `RoomLayout.place` = Skalierung/Statusleisten-Obergrenze, `RoomPlanner.choose` = Uhrzeit/Gewohnheit/App/Wetter, `BehaviorRooms` = welches Verhalten in welchen Raum), Tür `engine/RoomDoorAnimator.kt`, Pixel `sprites/RoomSprites.kt` (aus Formen gebaut: `Grid.box/fill`, Stufen 0–2, offener Kühlschrank, `JAR_CELLS`), Raum-Verhalten `behaviors/RoomBehaviors.kt`, Engine `PetEngine.maybeChangeRoom`/`runRoomChange`/`snapRoom`/`buildRoomSnapshot`/`furnitureFor` (Priorität 5b-1), Zeichnen `StatusBarZoneOverlayView.drawRoom`/`drawRoomDoor` (Schritt 0), Testlauf `PetQuickCommand.TestRoom` |
| Fundstücke & Möbel-Upgrades (Punkt 4 → 7) | Logik `engine/HomeCollection.kt` (`HomeCollector.maybeFind`/`maybeUpgrade`, `HomeInventory` v2 mit `upgradeSteps`), Farben fürs Schatzglas aus `sprites/HomeItemSprites.kt`, Brücke `engine/HomeScene.kt` (`HomeScene.check`, `HomeKeeper` = Speichern), Engine `PetEngine.maybeRunHomeCheck`/`startHomeEvent`, Verhalten `ZoneBehaviors.HOME_FIND`/`HOME_UPGRADE`, Prefs-Key `home_inventory`, Testlauf `PetQuickCommand.TestHome(upgrade)` |
| Alltag lernen (Punkt 5: Aufwachzeit, erste App, Handy-weg-Zeit) | Logik `engine/DailyRoutine.kt` (`DailyRoutine`, `RoutineLog`, `LearnedRoutine`; Tag beginnt 04:00), Engine `PetEngine.onRoutineScreenPower`/`onRoutineAppOpened`/`maybePlayRoutineMorningGreeting`/`maybeRoutineEveningYawn`, Verhalten `behaviors/RoutineBehaviors.kt`, Prefs-Key `routine_log` in eigener Datei `pixel_pet_learned` (nie im Backup), Karte „Was das Pet gelernt hat“ `ui/RoutineSection.kt` (Schalter, Anzeige, „Vergessen“), Testlauf `PetQuickCommand.TestRoutine` |
| Kleine Erfolge (Punkt 6: Wecker sofort aus, Pause nach langem Scrollen) | Logik `engine/SmallWins.kt` (`SmallWinTracker`, `SmallWin`), Engine `PetEngine.maybeCelebrate` (Wecker: Priorität 9a-2 vor dem Schlafen + beim Entsperren; Pause: `UnlockPresent`), Verhalten `behaviors/SmallWinBehaviors.kt`, Wecker-Start `WorldSignal.AlarmAlertPulse` → `TriggerEvent.AlarmAlertShown` (aus `PetAccessibilityService`), Testlauf `PetQuickCommand.TestSmallWin` |
| Möbel-Stil E (Strich + Akzente + Lichtschein) & Möbel-Interaktionen (Lampe, Ofen, Kühlschrank, Nachtlicht, Zudecken, Buch, Zigarette) | Pixel `sprites/RoomLineArt.kt` (`ACCENTS` je Möbel, `OPEN_ACCENTS`, Farben `LINE`/`INNER`/`FILL`), Zeichnen `StatusBarZoneOverlayView.drawRoom` (Lichtschein `drawGlow`, Ofenfenster, Nachtlicht-Farbe, `drawBlanket`), Zustand `PetEngine.updateRoomInteractions` (Schaltmoment `RoomBehaviors.SWITCH_AT_MS`), Aufgaben `PetEngine.maybeRoomChore` (Kühlschrank zu, Essen raus; `BehaviorRooms.CHORES`), Vorbedingungen `interactionAllows`, Verhalten `RoomBehaviors.INTERACTIONS` + `TABLE_READ`, Zudecken `FurnitureSeat.tucked`/`TUCK_COVER_PET_PX` → `ZoneRoomSnapshot.blanket`, Prop `CIGARETTE_A/B` (`IdleActivitySprites`), Testlauf „Möbel: …“, Tests `RoomInteractionsTest` |
| Möbel benutzen (sitzen/liegen/TV/Bett-Schlaf) & Möbelfarben | Sitzplätze `engine/Rooms.kt` (`FurnitureSeat`, `FurnitureSeats` = Verhalten → Sitz, `place` = Anheben/Verdecken, `SLEEP` = Bett, `TV_BEHAVIORS`), Verhalten `RoomBehaviors.SEAT_BEHAVIORS`, Engine `PetEngine.seated`/`activeSeat`/`seatStandX`/`prepareBedSleep` (Schlaf 9b + Nickerchen Priorität 2), Verdecken `PetRenderSnapshot.seatClip` → `PetView` (`hiddenBelowRect`), Farben `sprites/RoomPalette.kt` (gedämpft, Kleinbuchstabe = dunklere Kante, kein Schwarz), TV-Flimmern `StatusBarZoneOverlayView`, Testlauf `PetQuickCommand.TestSeat` |
| Weihnachtsbaum & Silvester-Feuerwerk (nur über das Datum) | Zeiträume `SeasonAndHolidayResolver.isChristmasTreeSeason`/`isNewYearFireworksTime`/`newYearWakeDelayMs`, Baum `RoomFurniture.CHRISTMAS_TREE` (`seasonal`), Platz `RoomLayout.withChristmasTree`, Pixel/Lichter `RoomSprites.TREE_LIGHTS`, Feuerwerk `engine/Fireworks.kt` (`FireworkShow`), Engine `PetEngine.maybeStartNewYearFireworks`/`startFireworks`, Verhalten `behaviors/SeasonalBehaviors.kt`, Testlauf `PetQuickCommand.TestFireworks`, Tests `ChristmasAndNewYearTest` |
| Effekte in der Zone (Wetter, Ball …) | `ui/StatusBarZoneOverlayView.kt` (+ `ZoneOverlaySnapshot` in `engine/PetState.kt`) |
| Render-Loop/FPS/Akku | `service/PetOverlayService.kt` (`scheduleLoopForSnapshot`, `LoopMode`) |
| Autostart nach Neustart/Update | `service/PetAutoStart.kt` (`shouldStart`, `PetAutoStartReceiver`), Aufruf auch in `PetAccessibilityService.onServiceConnected` |
| Schlaf/Nickerchen, Scroll-/Akku-Hinweis | `BehaviorDirector.shouldEnterSleep`, `triggers/ScrollTracker.kt`, `triggers/LowBatteryNotice.kt` |
| Tests | `app/src/test/java/com/pixelpet/companion/{engine,triggers}/` |

## Stand (v0.9.0, Dez. 2026)

Umgesetzt: App-Erkennung mit Kategorien (Browser, Hochkant-Video, Maps, Messenger, Kamera, Banking/Shopping,
Spiele, Arbeit, Fotos, Fitness, Kalender/Uhr, Einstellungen), Tastatur-Ledge, Verstecken bei Passwortfeld/Vollbild,
~200 Verhaltensdefinitionen (Idle, Wohnzimmer, Rituale, Besucher, Portal, Zero-G, Neige-Ball, Raritäten,
Wiedersehen/Geschenke, Saisonales, Wetter), viele Sensor-Trigger (Akku, Bildschirm, Schütteln, Neigen, Wiegen,
Licht, Bluetooth, Kamera/Taschenlampe, Klingelton/DND, S-Pen, Netz, Live-Wetter, Tipp-/Scroll-Rhythmus,
Benachrichtigungen, Copy/Paste, Trink-/Bewegungserinnerung), Garderobe mit Jahreszeit-/Feiertags-Outfits,
Quick-Settings-Kachel, Action-Bar, CI mit signiertem APK-Release.
Zwei Zonen (Punkt 1, Dez. 2026): Zuhause links der Kamera (Startpunkt per Regler „Zuhause beginnt bei“),
Aussichtspunkt rechts; Seitenwechsel vorläufig über die Kamera-Portal-Animation (`zoneCrossingTo`);
Aussichtspunkt für kurze Besuche, Uhr-Check zur vollen Stunde, Anlehnen ans Akku-Icon bei < 15 %;
neue Benachrichtigungs-Icons (geschätzt über Paketnamen) werden angestupst, bei vielen Icons weicht das Pet aus.
Kalibrierung (Punkt 2, Dez. 2026): Karte „Kalibrierung Statusleiste“ mit 5 Reglern in px (Linke Zone Anfang,
Kamera links/rechts/Höhe, Rechte Zone Ende) + −/+ je 1 px, Startwerte aus dem Android-Cutout („auto“), Zurücksetzen,
farbige Live-Linien (blau/orange/grün/rot, aktive Linie dicker, ~2,5 s Nachlauf), Knopf „Seitenwechsel testen“
(bisher nur Variante Kamera-Portal; Punkt 3 ergänzt `ZoneCrossingVariant`). Kamera-Werte als dp-Override
(`cameraLeftDp` … , `-1` = auto), Zonenränder als Bildschirmanteil; `rightZoneLimitPercent` heißt jetzt
`rightZoneEndPercent` (gleicher Prefs-Key). Die Engine rechnet nur noch mit kalibrierten Bounds;
`currentSnapshot` schiebt das Pet nie über das Kameraloch (`ZoneGeometry.keepOffCameraHoleX`).
Live-Chip (Nachtrag Punkt 2): Musik (`isMusicActive`), Anruf (Audio-Modus) oder laufender Timer/Navi
(laufende Benachrichtigung, nur Kategorie + Paketname) → `LookoutPurpose.LIVE_CHIP`, Pet bleibt rechts.
Entprellt in `triggers/LiveChipTracker.kt` (3 s rein, 8 s raus, danach 4 s Nachsitzen). Timer/Navi exakt über
den optionalen `service/PetNotificationListener` (Benachrichtigungszugriff, Rechte-Karte 5; nur Paket, „laufend“,
Kategorie) → Chip endet sofort mit der Benachrichtigung. Ohne Zugriff: Navi wird ignoriert, Timer endet mit dem
Alarmton oder nach 60 min (Accessibility sieht kein Entfernen).
Wohnung weg bei Live-Chip (18.12.2026): solange der Chip zählt, zeigt die linke Zone keinen Raum
(`buildRoomSnapshot` → null bei `liveChipShown`). Ende ohne Musik (Anruf vorbei, Timer-/Navi-Benachrichtigung weg)
zählt sofort, nur Musik behält 8 s Nachlauf (`LiveChipTracker.musicInvolved`); danach ist der Raum sofort wieder da
und das Pet geht direkt heim, auch aus dem Sitzen am Aussichtspunkt (`liveChipReturnPending` = dringend).
Ton einer offenen Video-App (18.12.2026): Instagram-Reels, TikTok, YouTube … (`AppCategory.PORTRAIT_VIDEO` im
Vordergrund) zählen nicht als Musik-Chip (`LiveChipTracker.musicFromForegroundApp`), weil dann links kein Chip steht;
vorher lief das Pet beim Öffnen von Instagram grundlos nach rechts. Hintergrundmusik, Anruf, Timer, Navi unverändert.
Seitenwechsel-Varianten (Punkt 3, Dez. 2026): Tunnel (Haupt-, an den kalibrierten Kamerakanten abgeschnitten,
in der Mitte nur leuchtende Augen unter dem Loch), Tür (Pfosten neben dem Loch, zwei Flügel: Eingangsseite öffnet zuerst,
schließt hinter dem Pet, während die Ausgangsseite aufgeht – `ZoneDoor.leftOpenness`/`rightOpenness`; Staub beim
Verschwinden), Untendurch (flach robbend), Drübersprung (Anlauf, Bogen hinter der Kamera, Landungs-Wackler).
Gewichtet: Tunnel 45/Tür 20/Unten 15/Sprung 20, nachts Tür ×3, Regen Tunnel ×2 & Sprung ×0,5; Extras:
Zögern 18 %, morgens 60 % verschlafener Kurzsprung, Marienkäfer-Schreck 4 %. Jeder Frame trägt ein
`CameraClip` (mind. das Loch), `currentSnapshot` verschiebt nur Frames ohne Clip. Testlauf-Knopf bietet alle
Varianten + Extras einzeln; das alte Kamera-Portal bleibt für Outfit-Wechsel und als Testlauf-Eintrag.
Eigenes Zuhause (Punkt 4, Dez. 2026): Pet sammelt über Wochen bis zu 8 von 12 Pixel-Gegenständen (erst nach 24 h,
dann ≥ 40 h Abstand), räumt alle ≥ 5 Tage mal um; Teile stehen links im Zuhause (Schlafplatz an der Kamera frei),
weichen Benachrichtigungs-Icons aus, werden in den Prefs gespeichert; Testlauf-Einträge in der Kalibrierkarte.
Alltag lernen (Punkt 5, Dez. 2026): merkt sich je Tag erstes Display-an (05–13 Uhr), erste App danach (≤ 30 min,
ohne Launcher/SystemUI) und letztes Display-aus (18–04 Uhr); 21 Tage gespeichert, gelernt = Median der letzten
14 Tage (ab 3 Tagen, Wochenende/Werktag getrennt, wenn je ≥ 3 Tage). Morgens ±45 min um die gewohnte Zeit: erstes
Entsperren → „wartet schon“ (`routine_morning_waiting`) statt Unlock-/Wiedersehens-Reaktion; gewohnte erste App →
Herz; abends 30 min vor bis 10 min nach der gewohnten Handy-weg-Zeit einmal `routine_evening_yawn`.
Kleine Erfolge (Punkt 6, Dez. 2026): kurzer Freudensprung, keine Punkte, nichts gespeichert. Wecker morgens (5–10:30)
≤ 30 s nach dem Klingeln aus und 12 min kein neuer Alarm (sonst war es Schlummern) → `win_alarm_up`, einmal pro Tag,
bis 60 min danach (im Idle, auch aus dem Schlaf, oder beim nächsten Entsperren). Scroll-Sitzung ≥ 20 min (Lücken
< 90 s), Display ≤ 2 min nach dem letzten Scrollen aus, ≥ 5 min weg → beim Entsperren `win_break_taken` (höchstens
alle 3 h; nach ≥ 2 h Abwesenheit übernimmt die Wiedersehens-Reaktion).
Räume (Punkt 7, Dez. 2026): links der Kamera steht immer genau EIN Raum (Wohnzimmer, Schlafzimmer, Bad, Küche,
Balkon) mit 3–4 Möbeln im Maßstab zum Pet (Pet kniehoch zum Menschen: Couch 2 Pets lang, Sitz ½ Pet, Stehlampe/
Kühlschrank/Herd/Schrank/Palme höher als das Pet) als Komposition: Ankermöbel, Gruppe drumherum, Teppich, leichte
Überlappung, Laufweg-Lücke, ein dezentes Wandelement, Bodenlinie. Statusleiste = Obergrenze, dann schrumpft alles
gemeinsam; Benachrichtigungs-Icons blenden links Möbel aus statt sie zu schieben, „als Punkt“ belegt nur 8 dp. Fundstücke landen im Schatzglas (Wohnzimmer), Möbel werden über Wochen
schöner (2 Stufen, alle ≥ 5 Tage höchstens ein Schritt). Raumwahl nach Uhrzeit + gelernter Aufsteh-/Handy-weg-Zeit,
App (Lieferdienst → Küche, Video/Spiele → Wohnzimmer) und Wetter (Balkon: Sonne, Regen mit Schirm, Sterne);
Raumwechsel durch EINE Tür links der Kamera, Mindestverweildauer 10 min (App-Grund 90 s), Bildschirm ≥ 5 min aus →
Raum stimmt einfach wieder. Raum-Specials: Zähneputzen morgens am Waschbecken, seltenes Schaumbad mit Seifenblasen,
Kühlschrank auf, Kochen am Herd, Nachtlicht abends, Liegestuhl auf dem Balkon.

Möbel gedämpft & benutzbar (18.12.2026, Feedback vom Handy „Simpsons-Optik, unruhig“): Möbel ohne schwarze
Kontur, eigene warm gedeckte `RoomPalette` (Kanten = dunklere Variante der Füllfarbe, alles dunkler als das Pet),
keine Punkt-/Streifenmuster mehr (Teppiche einfarbig, Fliesen grob, Bettdecke glatt); Deckkraft unverändert.
Wohnzimmer: Topfpflanze raus, dafür `TV_LOWBOARD` (TV auf Lowboard links, 13 × 19) gegenüber der Couch; TV leuchtet
und flimmert, solange das Pet schaut. Das Pet benutzt Möbel oft (Gewicht 1,8–2,6): Couch sitzen/liegen/fernsehen
(`room_sofa_*`, auch `lr_armchair_tv` ohne eigenen Sessel-Prop, `act_gaming_handheld`), Bett kuscheln
(`room_bed_cuddle`), Wanne (`room_tub_soak`, Schaumbad), Hocker am Küchentisch (`room_table_sit`, Pizza/Ramen/Kaffee),
Liegestuhl (`room_deckchair_lie`, Sonnenbrille). Schlafen (nachts + Nickerchen) immer im Bett: erst durch die
Raumtür ins Schlafzimmer (ohne Mindestverweildauer), dann aufs Bett; ohne Räume wie bisher an der Kamera.
Darstellung: Statusleiste ist meist zu niedrig zum Anheben, daher wird das Pet so weit wie möglich angehoben und
der Teil unter der Möbel-Vorderkante (`frontPx`) per `SeatClip` ausgeblendet – das Möbel dahinter scheint durch, das
Pet sitzt *in* Couch/Bett/Wanne. Testlauf-Dialog: „Möbel: …“ (7 Einträge). Tests: `SeatTest` (5),
`PetEngineTest` an Nickerchen im Bett angepasst; lokal ohne SDK nur Engine-Tests isoliert (121 grün).

Eigenes Leben mit Sinn (18.12.2026, Schritt 1 von „Begleiter statt Bewohner“; Feedback: „macht Handstand in der
Küche“): `BehaviorRooms.RETIRED` (nie mehr als Eigenaktivität: Handstand – bleibt als Aktionsmenü-Trick –, Klimmzüge,
Skateboard, Trampolin, Schattenboxen, Ball gegen Kamera, Balance-Ball + Duplikate act_yoyo/act_rubiks_cube/
act_paint_statusbar/act_paper_plane_throw/rare_campfire); Sport (Joggen, Seil, Hula-Hoop, Liegestütze, Hanteln,
Hampelmann) nur Balkon, 06–16 Uhr, Gewicht × 0,35 (`weightScale`, `pickNextCameraBehavior(weightOf)`); Zeitfenster
`fitsTime` (Zähneputzen 05–11, Kaffee 05–12, Kerze 18–02, Lagerfeuer 18–24) im `PetEngine.roomAllows`; Kaugummi →
Wohnzimmer, tollpatschiges Kochen → Küche. Director: keine 72-%-Wohnzimmer-Bevorzugung nach „Überspringen“ mehr;
Eigenaktivitäten × 1,3 länger (`OWN_ACTIVITY_LENGTH_SCALE`), Ruhepausen 8–16 s statt 4,5–9,5 s. Tests: `OwnLifeTest` (3).
Du hast Vorrang (18.12.2026, Schritt 2): `triggers/MicRecordingTriggerMonitor.kt` (`AudioRecordingCallback`, nur
Audioquelle, nie Ton/App; `MicRecordingFilter` zählt Mikro/Sprache/Camcorder, nicht Hotword 1999, nicht stummgeschaltet)
→ `TriggerEvent.MicRecordingChanged` → `PetEngine.startVoiceChat` (Priorität 3c, vor Reaktionen/Tastatur): Pet redet
mit (`behaviors/VoiceChatBehaviors.kt`: mitreden, zuhören/nicken, Mini-Mikro, abwechselnd, solange aufgenommen wird),
nicht im Anruf/in der Kamera-App/Nickerchen; Ende → Herz, eigene Aktivität läuft weiter. Tippen → Blick nach unten
(wie Scrollen). Innerhalb 5 s nach Tippen/Scrollen/Touch/Mikro startet zu 70 % keine neue Eigenaktivität
(`WATCH_USER_MS`/`WATCH_INSTEAD_CHANCE`): es sitzt und schaut zu. Möbel: Einstellung „Möbel sichtbar (wenn unbenutzt)“
(`PetSettings.furnitureOpacityPercent`, Prefs `furniture_opacity_percent`, Standard 70 %, Regler unter „Deckkraft“);
benutzte Möbel (`ZoneFurniture.inUse` aus `PetEngine.furnitureInUse`: Sitz/Bett/TV+Couch/Aktivitäts-Möbel/Schatzglas)
voll sichtbar, Rest mit `ZoneRoomSnapshot.idleAlpha`. Tests: `YouFirstTest` (4).

Stil E & Möbel-Interaktionen (19.12.2026, Feedback „nicht ganz zufrieden mit den Räumen“, Mockups A–E im Chat):
Möbel als ruhige 1-px-Strichzeichnung (Creme-Umriss `RoomLineArt.LINE`, Innenlinien `INNER`, fast schwarzer Körper
`FILL`, damit das Pet beim Sitzen verdeckt bleibt), nur wenige gedämpfte Akzente (Lampenschirm, Bild, Schatzglas,
grüne Decke auf der Couch, blaue Bettdecke, Fenster, Wasserlinie/Ente, Topf, Regal-Dosen, Magnete, Palme,
Liegestuhl-Kissen, Pflanze am Beistelltisch); Fliesen/Geländer nur Innenlinienfarbe + blass. Weicher Lichtschein
(3 Kreise, `drawGlow`) hinter Stehlampe (Stufe 0–3), Nachtlicht (orange/rot), Küche, TV (blau, flimmert), Ofen.
Interaktionen: Stehlampe dimmen/heller (`room_lamp_adjust`, tagsüber 0–2, abends 1–3), Backofen an
(`room_oven_on`, 4–8 min oranges Licht im Ofenfenster, danach holt das Pet das Essen raus `room_oven_off`; außerhalb
der Küche geht er 10 min später allein aus), Kühlschrank bleibt nach dem Snack 2–4 min offen, dann macht das Pet
ihn zu (`room_fridge_close`; Raumwechsel schließt ihn), Buch lesen am Küchentisch (`room_table_read`, Hocker),
Nachtlicht anschalten (`room_night_light_on`, 18–03 Uhr, nur wenn aus; ab 23 Uhr oder zu 30 % rot; nachts beim
Schlafengehen automatisch rot; morgens ab 7 Uhr aus), Balkon-Zigarette am Geländer (`room_balcony_smoke`), Sonnen
wie bisher (`room_balcony_deckchair`). Im Bett (Schlaf + Kuscheln) deckt sich das Pet zu: Seat `BED_TUCKED`
verdeckt alles unter 5 Pet-Pixeln über seiner Unterkante, das Overlay zeichnet dort die hochgezogene blaue Decke.
Testlauf-Dialog: 7 neue „Möbel: …“-Einträge (Ofen/Kühlschrank im Test mit 20-s-Timern). Tests: `RoomInteractionsTest` (7);
lokal ohne SDK nur Engine-Tests isoliert mit kotlinc 2.0.21 + JUnit 4.13.2 (144 grün, ohne `YouFirstTest`).

Audit-Umbau (21.12.2026, `docs/pet-audit.md`, Punkte 1, 2, 3, 4, 6, 7, 8, 9, 13; Rest offen):
Schlaf: tagsüber erst nach 10 min ohne Nutzung, Nickerchen höchstens 10 min (auch per Aktionsmenü; Video/Musik/Lesen/
Anruf zählen als Nutzung), nachts wie bisher (`BehaviorDirector.shouldEnterSleep`, `PetEngine.dayNapIsOver`, `DaySleepTest`).
Autostart: nach Neustart/Update und beim Verbinden der Bedienungshilfe, nicht wenn pausiert oder gestoppt.
Benachrichtigungen: mit Benachrichtigungszugriff exakt (`PetNotificationListener` → `PetWorldState.notificationPackages`,
nur Paketnamen), sonst Schätzung. Render: höchstens 60 fps (`FrameLimiter`), kein Staub mehr beim Hüpfen.
Reaktionen: langes Scrollen neutral (`sys_scroll_along`, ab 5 min am Stück, höchstens alle 45 min), niedriger Akku einmal
pro Entladung (`LowBatteryNotice`, wieder scharf ab 20 %), Schalter „Trink-Erinnerung“ (`hydration_reminder_enabled`).
Abgebrochener Seiten-/Raumwechsel: Pet macht da weiter, wo es zu sehen ist (`settleCrossing`, `abortRoomChange`).
Kalibrierlinien nur beim Ziehen + Nachlauf. Möbel: Aktivitäten nur, wenn ihr Möbel sichtbar ist
(`PetEngine.furnitureVisibleFor`), Bettdecke entsteht im selben Bild (`PetEngine.seated`).

Audit Punkt 5 (22.12.2026): Alles über Handy-Zeiten (`routine_log`, letztes Display-aus, letzter Morgengruß) liegt in
`pixel_pet_learned.xml`, ausgeschlossen in `res/xml/data_extraction_rules.xml` + `backup_rules.xml`; alte Werte werden in
`PetPreferences` einmal umgezogen. `DailyRoutine.mayLearn` = Schalter `routine_learning_enabled` an und nicht pausiert; ein
nicht beobachteter Morgen zählt nicht (`morningMissedOn`). „Vergessen“ → Prefs leeren + `PetWorldState.requestForgetRoutine`.

Audit Punkt 12 (22.12.2026): `service/SystemWindows.kt` unterscheidet Systemfenster nach Größe (Balken, große Fläche,
kleines Popup). Große SystemUI-Fläche ohne Sperre = Leiste offen (`isShadeOpen`): `PetOverlayService.setHiddenByShade` blendet
aus und hält die Engine-Uhr an (`FreezableClock`; der Engine immer `petClock.now()` geben). Sperrbildschirm und offene Leiste sind
dasselbe Fenster, daher zählt dort nur `isKeyguardLocked`; 700 ms Schonfrist beim Entsperren (`ShadeTracker`). Vollbild
endet nur durch einen sichtbaren Balken, nicht durch Lautstärke oder Pop-ups. Tests: `SystemWindowsTest` (4).

Audit Punkt 14 (22.12.2026): Wetter höchstens ein Versuch pro Stunde (`WeatherFetchPolicy`; Zeitpunkt wird vor der Abfrage
gespeichert, gilt auch nach Fehler, Neustart, Ortswechsel), nur bei Display an, Koordinaten auf 0,1° gerundet, neutraler
User-Agent; Ort speichern schaltet das Wetter nicht mehr ein. Keine Klick-Ereignisse und keine Beschriftungen mehr:
Kopieren wird nur noch an einem eigenen Zwischenablage-Fenster des Systems erkannt, Einfügen nur danach.
Schalter „Mikrofon-Erkennung“ (`mic_recording_enabled`); aus oder pausiert ist der Monitor abgemeldet.

Weihnachten und Silvester (22.12.2026, Idee 1 aus `docs/pet-ideen.md`): 1.12.–6.1. steht im Wohnzimmer ein Baum zwischen
TV und Stehlampe, hinter allem. Er ist `seasonal`: nicht in `RoomCompositions`, kein Upgrade, verschiebt und verdrängt nichts;
ohne Platz (Benachrichtigungs-Icons) fehlt er. Lichter wechseln alle 2 s, wecken aber nie den Render-Loop. 24.–26.12.: Geschenk
neben dem Baum (`holiday_christmas_tree_gift`), der Mini-Baum in der Hand nur, wenn der große nicht zu sehen ist
(`interactionAllows`). Feuerwerk einmal zwischen 00:00 und 00:05 am 1.1., 16 s, nur bei Display an, in der Zone des Pets, auch
über dem schlafenden Pet (`animatedForFireworks`); dazu die vorhandene Wunderkerze, außer bei Nickerchen, Anruf, Tastatur.

## Offen / Ideen (Reihenfolge = Umsetzungsreihenfolge; 1 + 2 sind das Fundament)

### 1. Zwei Bereiche + Kamera als Haustür (S25 Ultra: Kamera mittig, Status-Icons rechts) – ✅ umgesetzt
(„Sachen zur Seite räumen“ folgt mit Punkt 4, sobald es Gegenstände gibt.)
- Links = Zuhause (größte freie Fläche): gesammelte Gegenstände, Schlafplatz.
- Rechts = Aussichtspunkt (wenig Platz bis Empfang/Akku/Uhr): kurz sitzen,
  zur vollen Stunde auf die Uhr schauen, bei wenig Akku ans Akku-Icon lehnen.
- Benachrichtigungs-Icons links = Besuch im Zuhause: Pet räumt Sachen zur Seite,
  setzt sich neben neue Icons/stupst sie an; bei vielen Icons kurz nach rechts ausweichen.
- Umbau: `ZoneGeometry` von einer Zone auf zwei Zonen (links/rechts der Kamera).

### 2. Kalibrierung in der App (5 Regler) – ✅ umgesetzt
- Linke Zone Anfang, Kamera links, Kamera rechts, Kamera Höhe, Rechte Zone Ende
  (ersetzt `rightZoneLimitPercent`).
- Startwerte aus Android-Cutout, −/+ Knöpfe für Pixel-Feinschritte.
- Live-Vorschau: farbige Linien in der Statusleiste (Kalibrierlinie in
  `StatusBarZoneOverlayView` erweitern).
- Testlauf-Knopf: jede Seitenwechsel-Variante einzeln abspielen.
- Pet darf nie über das Kameraloch gezeichnet werden.

### 3. Seitenwechsel-Varianten (zufällig, gewichtet) – ✅ umgesetzt
- Tunnel (Hauptvariante): krabbelt ins Loch, an Kamerakanten abgeschnitten
  (Clipping), in der Mitte nur leuchtende Augen, ploppt drüben raus.
- Tür: Pixel-Tür ploppt vor der Kamera auf, Pet geht durch, Tür verschwindet
  mit Staubwölkchen (`DustPuffSystem`).
- Untendurch: flach robbend unter dem Loch durch.
- Drübersprung: Anlauf, Bogen, Landung mit Wackler.
- Abwechslung: manchmal zögern/reinschauen/umdrehen; nachts eher Tür,
  morgens verschlafen zu kurz springen; bei Regen lieber Tunnel;
  selten kommt zuerst ein Marienkäfer aus dem Loch und Pet erschrickt.

### 4. Eigenes Zuhause – ✅ umgesetzt
- Pet sammelt über Wochen kleine Pixel-Gegenstände (ohne Zutun des Nutzers),
  räumt ab und zu um. Kein Tamagotchi: keine Bedürfnisse, keine Strafen.
- **Teilweise umgesetzt (18.12.2026):** reine Logik in `engine/HomeCollection.kt` (`HomeItemKind` 12 Gegenstände
  mit Gewicht/Breite, `HomeInventory` + `serialize`/`parse`, `HomeCollector.maybeFind` = 24 h Eingewöhnung,
  ≥ 40 h Abstand, 8 % je Prüfung, max. 8 Slots, volle Wohnung tauscht häufigstes/ältestes Teil;
  `maybeRearrange` ≥ 5 Tage; `layout` hält Schlafplatz frei; `pushAside` = „Sachen zur Seite räumen“) +
  `HomeCollectionTest`. Diese Sitzung hatte weder Gradle 9.3.1 noch Android-SDK noch Maven-Zugriff; die Tests
  wurden nur isoliert mit kotlinc 2.0.21 + JUnit-Stub geprüft (alle grün), der volle Gradle-Lauf steht aus.
- **Teil 2 (18.12.2026, Nachtlauf):** Sprites der 12 Gegenstände in `sprites/HomeItemSprites.kt` (`rows`, `pixels`
  mit dx/dy ab Boden, Breite = `HomeItemKind.widthPx`, max. 4 Zeilen) + `HomeItemSpritesTest`. Wieder kein
  Gradle/SDK/Maven erreichbar (Proxy blockt); nur isoliert mit kotlinc 2.0.21 + JUnit-Stub geprüft (grün).
- **Teil 3 (18.12.2026, Nachtlauf):** `engine/HomeScene.kt` als reine Kotlin-Brücke: `check` (max. alle 30 min,
  setzt `createdAtMs`, dann Fund oder Umräumen) und `scene` (Layout + `pushAside` um gesperrte x-Bereiche →
  `ZoneHomeItem(kind, x)`) + `HomeSceneTest`. Wieder kein Gradle 9.3.1/SDK/Maven; nur isoliert mit dem kotlinc 2.0.21
  aus `/opt/gradle-8.14.3/lib` + JUnit-Stub geprüft (grün).
- **Voller Gradle-Lauf nachgeholt (18.12.2026):** `gradle -q testDebugUnitTest` mit Gradle 9.3.1 + SDK: 113 Tests
  in 15 Klassen grün (inkl. `HomeCollectionTest` 6, `HomeItemSpritesTest` 2, `HomeSceneTest` 4).
- **Teil 4 – Android-Anbindung (18.12.2026):** `HomeKeeper` (in `engine/HomeScene.kt`) hält Inventar + letzten Check,
  speichert als `"lastCheckMs|inventory"` unter Prefs-Key `home_inventory` (`PetPreferences.get/setHomeInventoryRaw`,
  übergeben in `PetOverlayService.onCreate`). Zeitbasis = Wanduhr (`epochClockMs`), damit 24 h/40 h/5 Tage Neustarts
  überstehen. `PetEngine.maybeRunHomeCheck` läuft im Idle zu Hause (nicht nachts/leise/Tastatur/Vollbild, vor dem
  Aussichtspunkt-Bummel); Fund → `zone_home_find` (Pet läuft zum neuen Teil, hält es hoch), Umräumen →
  `zone_home_rearrange` (fegt/schiebt). `ZoneOverlaySnapshot.homeItems` = `homeSceneItems()`: Bereich
  `homeZoneBaseMinX` … `homeZoneMaxX + Pet-Breite`, Schlafplatz = 1 Pet-Breite an der Kamera, Benachrichtigungs-Icons
  (`homeZoneBaseMinX` … `homeZoneMinX`) werden per `pushAside` umgangen; Skala = `ceil(petSize/24)`. Gezeichnet als
  Schritt 0 (hinter allem) in `StatusBarZoneOverlayView` auf `petFloorYPx`. Testlauf-Dialog der Kalibrierkarte
  (Knopf heißt jetzt „Testlauf (Seitenwechsel & Zuhause)“) hat „Zuhause: Gegenstand finden“ / „Zuhause: Umräumen“
  (`PetQuickCommand.TestHome`, erzwingt `HomeCollector.find`). Tests: `HomeKeeperTest` (6), voller Lauf 119 grün.
- Auf dem Handy testen: Kalibrierkarte → Testlauf → „Zuhause: Gegenstand finden“ (mehrmals), dann „Umräumen“;
  Teile stehen links in der Statusleiste, nie über der Kamera, weichen neuen Benachrichtigungs-Icons aus und
  bleiben nach Neustart erhalten. Ohne Testlauf: erster Fund frühestens nach 24 h Eingewöhnung.

### 5. Alltag lernen – ✅ umgesetzt
- Merkt sich Gewohnheiten (welche App wann zuerst, wann Handy abends weg)
  und passt sich an: wartet morgens schon, gähnt abends zur gewohnten Zeit.
- Nur lokal speichern, nur Paketnamen + Uhrzeiten (Datenschutz-Konvention).
- **Umgesetzt (18.12.2026):** `engine/DailyRoutine.kt` (rein Kotlin; „Routinetag“ ab 04:00, Minuten ab 04:00, damit
  23:30/01:00 zum selben Abend gehören), Prefs-Key `routine_log` (`r1;Datum,ersteAnMin,ersteApp,letzteAusMin;…`).
  Engine: Display an/aus in `onTrigger(ScreenPowerChanged)`, App-Wechsel in `updateAccessibilityWorld`; Morgengruß
  gilt 10 min nach dem ersten Display-an für das nächste `UnlockPresent`/`ReunionUnlock`; Gähnen im Idle (9b-2).
  Testlauf-Dialog: „Alltag: Morgens schon warten“, „Alltag: Abends gähnen“, „Alltag: Was hat das Pet gelernt?“
  (liest nur die lokalen Prefs). Tests: `DailyRoutineTest` (10), voller Lauf 129 grün.
- Auf dem Handy testen: Testlauf-Einträge sofort; echtes Lernen nach 3 Tagen normaler Nutzung, dann „Was hat das
  Pet gelernt?“ prüfen und am 4. Morgen zur gewohnten Zeit entsperren bzw. abends vor der gewohnten Zeit schauen.

### 6. Kleine Erfolge mitfeiern – ✅ umgesetzt
- Kurzer Freudensprung z. B. bei Wecker sofort aus oder Handy weglegen nach
  langem Scrollen. Keine Punkte, kein Belohnungssystem.
- **Umgesetzt (18.12.2026):** `engine/SmallWins.kt` (rein Kotlin, Wanduhr-Zeiten, nur im Speicher). Accessibility kann
  „Aus“ und „Schlummern“ nicht unterscheiden (kein UI-Text), daher zählt der Wecker erst nach 12 min ohne neuen Alarm.
  Neues Signal beim Erscheinen des Weckerfensters (`recordAlarmAlertShownEvent`). Testlauf-Dialog: „Erfolg: Wecker
  sofort aus“, „Erfolg: Pause nach langem Scrollen“. Tests: `SmallWinsTest` (7), voller Lauf 136 grün.
- Auf dem Handy testen: Testlauf-Einträge sofort; echt: Wecker stellen, innerhalb von 30 s ausschalten (nicht
  schlummern), Handy ~12 min später benutzen bzw. entsperren → Freudensprung mit Sternen; ≥ 20 min am Stück scrollen,
  Display aus, ≥ 5 min warten, entsperren → Freudensprung mit Herz.

### 7. Räume statt Fundstück-Kram (ersetzt die Darstellung aus Punkt 4) – ✅ umgesetzt
- Linke Zone zeigt immer EINEN Raum; alle Räume von Anfang an verfügbar:
  Wohnzimmer (Standard), Schlafzimmer, Badezimmer, Küche, Balkon.
- Möbel in Pet-Größe (ca. 8–16 px hoch statt 2–4 px), max. 3–4 pro Raum,
  feste Plätze, aufgeräumt. Möbel werden über die Wochen schöner (Upgrades
  statt mehr Teile).
- Fundstücke aus Punkt 4 liegen nicht mehr herum, sondern landen in einem
  Schatzglas im Wohnzimmer, das sichtbar voller wird.
- Raumwechsel: Pet läuft zur Kamera, links neben der Kamera ploppt EINE Tür
  auf (nur die linke, nie auf beiden Seiten), Pet geht durch, Raum wechselt,
  Pet kommt durch dieselbe Tür zurück in den neuen Raum, Tür verschwindet.
- Welcher Raum: Tageszeit + Gewohnheiten aus Punkt 5 (abends Schlafzimmer,
  morgens Bad), offene App (Video → Wohnzimmer/TV, Lieferdienst → Küche),
  Wetter (Balkon: Sonne, Regen mit Schirm, nachts Sterne).
- Besonderheiten: Bad = Zähneputzen morgens, selten Schaumbad mit Seifenblasen;
  Küche = kochen/Kühlschrank; Schlafzimmer = Nachtlicht.
- Rechts neben der Kamera bleibt der Aussichtspunkt wie bisher.
- **Zuerst prüfen und aufräumen:** alle bestehenden Animationen und Abläufe (Seitenwechsel,
  Live-Chip-Ausweichen, Benachrichtigungs-Icons, Zuhause-Logik aus Punkt 4, Alltag, Idle-/Wohnzimmer-
  Verhalten in `LivingRoomBehaviors`, Besucher, Wetter-Effekte) auf Konflikte mit den Räumen, doppelte oder
  sich überschneidende Animationen und hektisches Hin-und-Her prüfen. Was mit den Räumen kollidiert oder
  überflüssig wird, **entfernen oder in die Räume überführen** (z. B. alte Bodengegenstände, doppelte
  Wohnzimmer-Animationen). Gegen Hektik: Mindest-Verweildauer pro Raum, Prioritäten, Abklingzeiten.
  Alles Entfernte/Geänderte unter diesem Punkt kurz auflisten.
- **Umgesetzt (18.12.2026).** Geprüft und aufgeräumt:
  - **Entfernt:** Bodengegenstände aus Punkt 4 (`ZoneHomeItem`, `ZoneOverlaySnapshot.homeItems`, `HomeScene.scene`,
    `HomeCollector.layout`/`pushAside`/`maybeRearrange`, `HomeEvent.Rearranged`, Szenen-Cache im `HomeKeeper`) und das
    Umräumen (`zone_home_rearrange` → `zone_home_upgrade` „Möbel verschönern“). `HomeItemSprites` liefert nur noch die
    Farben fürs Schatzglas. Prefs `home_inventory` liest das alte Format (v1) weiter.
  - **In Räume überführt (`BehaviorRooms`):** ~40 Idle-/Wohnzimmer-Verhalten liefen überall; jetzt Wohnzimmer (TV-Sessel,
    Schreibtisch, Domino, Staffelei, Zauberwürfel, Karton, Jo-Jo, Staubsauger, Handheld), Sport (Wohnzimmer + Balkon),
    Küche (Kochen, Pizza, Ramen, Kaffee), Bad (Zähneputzen, Seifenblasen), Schlafzimmer (Kerze, Strecken/Gähnen,
    Meditieren), Balkon (Hängematte, Gießen, Teleskop, Angeln, Schaukel, Lagerfeuer, Schmetterling, Papierflieger,
    Fernglas, Sonnenbrille). Wetter-Reaktionen (`weather_*`) nur noch auf dem Balkon bzw. am Aussichtspunkt, nicht
    mehr drinnen. Am Aussichtspunkt laufen nur ungetaggte Verhalten + Wetter. Ohne Platz für Räume (kein Kameraloch)
    bleibt alles wie vorher, nur `room_*` fällt weg. Raum-Aktivitäten laufen zu ihrem Möbel (`furnitureFor`).
  - **Gegen Hektik:** nach Rückkehr vom Aussichtspunkt mind. 2 min zu Hause (`MIN_HOME_DWELL_MS`, auch kein Uhr-Check
    direkt danach); Raum mind. 10 min, Raumwahl nur im Idle zu Hause, höchstens alle 20 s geprüft, nie während
    Seitenwechsel/Live-Chip/Besuch; Zonen-Logik wartet, solange die Raumtür läuft; schlafendes Pet wechselt nicht.
  - **Darstellung:** Zonen-Overlay liegt jetzt UNTER dem Pet (Fenster-Reihenfolge in `PetOverlayService`), damit Möbel
    und Türen nie über dem Pet gezeichnet werden; Raum-Overlay tickt nur, wenn etwas animiert ist (Himmel, Nachtlicht,
    Schaum).
  - Testlauf-Dialog (Knopf „Testlauf (Seitenwechsel & Räume)“): „Raum: …“ für alle 5 Räume, „Zuhause: Fundstück ins
    Schatzglas“, „Zuhause: Möbel verschönern“. Tests: `RoomsTest` (10), Home-Tests angepasst, voller Lauf 146 grün.
- Auf dem Handy testen: Testlauf → „Raum: Badezimmer“ usw. (Pet läuft zur Kamera, EINE Tür links, kommt in den neuen
  Raum zurück); „Fundstück ins Schatzglas“ mehrmals → Glas füllt sich; „Möbel verschönern“ mehrmals → Möbel ändern sich.
  Danach ohne Eingriff: kein Raumwechsel vor 10 min, abends Schlafzimmer mit Nachtlicht, Lieferdienst-App → Küche.
- **Nachbesserung Maßstab & Komposition (18.12.2026, Feedback vom Handy):**
  - Maßtabelle in `RoomFurniture` (Breite/Höhe/Sitz- bzw. Liegefläche in Pet-Pixeln, Pet = 24), geprüft in
    `RoomsTest.furnitureScaleMatchesThePet`: Couch 48 × 18 (Sitz 11), Topfpflanze 12 hoch, Stehlampe 28, Bett 48
    (Matratze 10), Schrank 27, Wanne 46 (Rand 12), Kühlschrank 29, Herd 25, Tisch 12, Palme 29, Liegestuhl 7.
    Alte Teile ersetzt: Fernseher, Blumenkasten (→ Palme), Geländer jetzt Wandelement; neu: Stehlampe, Teppiche,
    Bild, Fenster, Fliesen, Badematte, Wandregal, Beistelltisch. Möbel-Upgrade-Stufen von vorne (neue Reihenfolge:
    erst die Ankermöbel aller Räume).
  - `RoomCompositions`: feste Plätze je Raum (Liste = hinten → vorne), ein Anker (breitestes Teil), Teppich unter
    Couch/Bett, 1–3 px Überlappung, ≥ 8 px Laufweg, genau ein Wandelement über Sitz-/Liegehöhe, Breite ≤ 80;
    alles per Test geprüft. Sprites werden aus Formen gebaut (keine Handraster mehr), Größe = Tabelle (Test).
  - Skalierung: Möbel nutzen die Pet-Skala; reicht die Statusleiste (Boden bis Bildschirmoberkante − 1 dp) nicht,
    schrumpfen alle Räume gemeinsam (gleiche Skala überall); ist die Zone zu schmal, erst bis 70 %, dann fallen
    links Teile weg. Die Raumtür bleibt in Pet-Größe.
  - Einstellung „Benachrichtigungen als Punkt“ (Kalibrierkarte, Prefs-Key `notifications_as_dot`): dann belegen
    Benachrichtigungen links nur 8 dp, die Zone ist nie „voll“ (kein Ausweichen nach rechts), der Raum nutzt die
    ganze linke Zone. Automatisch erkennen geht nicht ohne fremde Einstellungen/UI-Text zu lesen.
  - Tests: `RoomsTest` 14, voller Lauf 150 grün.
- **Nachbesserung 2 (18.12.2026, Feedback vom Handy):**
  - Raum verteilt sich über die ganze linke Zone (vom Benachrichtigungspunkt bis zur Kamera): `RoomSlot.group`,
    `RoomLayout.place` lässt die Lücken zwischen den Möbelgruppen um je höchstens 30 Einheiten
    (`MAX_GAP_GROWTH_UNITS`) wachsen, rechte Gruppe bleibt an der Kamera; Balkongeländer (`spans`) wächst mit
    und wird beim Zeichnen wiederholt (`ZoneFurniture.widthUnits`).
  - Bodenlinie unter dem Raum entfernt.
  - Bad: Fliesen als ruhiges Raster statt Punktlinien, blass (`faded`, Alpha 95); Handtuchständer → niedriges
    Handtuchregal (10 × 13); Waschbecken als Unterschrank, Spiegel direkt über dem Hahn auf den Fliesen.
  - Balkon: Geländer blass hinter allem, Beistelltisch kräftiger.
  - Wohnzimmer: Schatzglas steht auf einem kleinen Beistelltisch rechts neben der Couch (`JAR` = Tisch + Glas,
    10 × 22, Tischplatte 12), Stehlampe links hinter der Armlehne, Topfpflanze als eigene Gruppe in der Ecke.
  - Tests: `RoomsTest` 15, voller Lauf 151 grün.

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
| `service/` | `PetOverlayService` (Foreground-Service, besitzt Fenster + Render-Loop), `PetAccessibilityService` (App-Erkennung), `PetTileService` (Quick-Settings-Kachel) |
| `engine/` | `PetEngine` (zentrale Zustandsmaschine, ~5450 Zeilen: Position, Zustände, Reaktionen → `PetRenderSnapshot`), ausgelagert: `ZoneGeometry` (Zonen-/Bildschirm-Geometrie), `EyeController` (Blinzeln & Blickrichtung), `DustPuffSystem` (Staubwölkchen), `BehaviorDirector` (wählt Verhalten/Tageslaune), `SpriteRenderer` (Pixel → Bitmap, LRU-Cache), `PetState.kt` (alle Enums/Datenklassen: `PetAppearance`, `ZoneOverlaySnapshot`, `PetScreenBounds`, `LoopMode` …) |
| `behaviors/` | Deklarative Verhaltensdefinitionen (`BehaviorDefinition` aus Keyframes), gesammelt in `BehaviorRegistry.ALL` |
| `sprites/` | Pixel-Art als String-Raster (`BaseSprites`, `PropSprites`, `OutfitSprites`, `EmoteSprites`, `VisitorSprites` …), Farben in `PetPalette` |
| `triggers/` | Sensor-/System-Monitore (Akku, Bildschirm, Schütteln, Neigung, Licht, Bluetooth, Kamera/Taschenlampe, DND, S-Pen, Wetter …) → `TriggerEvent` |
| `state/` | `PetWorldState` (globaler Singleton mit `StateFlow`s/`SharedFlow` als Brücke zwischen den Services), `PetPreferences`, `WorldContext.kt` (`AppCategory` + `AppCategoryClassifier`), `LedgeBounds` |
| `ui/` | `MainActivity` (Einstellungen/Rechte), `WardrobeSection` (Garderobe-Karte), `PetView` (zeichnet das Pet), `StatusBarZoneOverlayView` (Effekte in der Zone), Action-Bar (`PetActionBarController` + Trampolin-Activity) |

Datenfluss: Accessibility-Service / Trigger-Monitore → `PetWorldState` bzw. `TriggerEvent` →
`PetOverlayService.observeWorldState()` → `PetEngine` (`updateAccessibilityWorld`, `onTrigger`, `tick`) →
`PetRenderSnapshot` → `applyRenderSnapshot()` → Views.

## Wie die aktive App erkannt wird

`service/PetAccessibilityService.kt` (Konfiguration: `res/xml/accessibility_service_config.xml`,
u. a. `flagRetrieveInteractiveWindows`):

1. Bei `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOWS_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED` (letzteres gedrosselt
   über `INSPECT_THROTTLE_MS`) und bei Fokus-Events läuft `inspectActiveWindows()`.
2. Diese iteriert über `windows` (`AccessibilityWindowInfo`):
   - `TYPE_APPLICATION`: Paketname aus `win.root.packageName`; das aktive/fokussierte Fenster gewinnt.
     Die eigene App wird ignoriert. Deckt es den ganzen Bildschirm ab → Kandidat für Vollbild.
   - `TYPE_INPUT_METHOD` → Tastatur-Bounds; `TYPE_SYSTEM` → Status-/Navigationsleiste sichtbar.
   - Fallback: `rootInActiveWindow.packageName`; letzter Wert bleibt in `cachedPackageName`.
3. `AppCategoryClassifier.classify(pkg)` (`state/WorldContext.kt`) ordnet per Paketlisten/Suffixen
   einer `AppCategory` zu (Browser/Reader, Hochkant-Video, Maps, Messenger, Kamera, Banking, Spiele,
   Arbeit/Mail, Fotos, Essens-Lieferdienste …). Neue Kategorien werden **hinten** geprüft, damit sie
   bestehende Zuordnungen nicht ändern. Die Zuordnung Kategorie → `BehaviorCategory` steht in
   `PetEngine.maybeTriggerAppContextReaction`, die Reaktionen in `behaviors/AppContextBehaviors.kt`.
   **Es wird nie UI-Text gelesen**, nur Paketnamen, Bounds, Fokus und `isPassword`.
4. Ergebnis geht über `PetWorldState.updateWindowInspection(...)` als `AccessibilityWorldSnapshot`
   in einen `StateFlow`; `PetOverlayService` gibt ihn an `PetEngine.updateAccessibilityWorld(...)` weiter.
   Die Engine nutzt Kategorie, Tastatur (Pet sitzt auf der Tastatur/dem Eingabefeld = „Ledge“),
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
`maxStatusBarZoneX()` (rechte Grenze per Einstellung, damit es Status-Icons nicht verdeckt).

**Render-Loop**: `refreshRenderNow()` → `petEngine.tick()` → `applyRenderSnapshot()`.
`scheduleLoopForSnapshot` wählt nach `LoopMode`: `MOVING_60_FPS` (Choreographer),
`STATIONARY_LOW_FPS` (Handler, 100–1000 ms) oder `STOPPED_0_FPS` (nur Weck-Timer).
`updateViewLayout` nur bei echten Änderungen von Position/Größe/Flags.

**Pixel-Zeichnen**:
- `SpriteRenderer.getBitmap(PetAppearance)` setzt Body + Gesicht + Props + Outfit aus den
  String-Rastern in `sprites/` zu einem 24×24-ARGB-Bitmap zusammen (gecacht).
- `PetView.onDraw` skaliert es nearest-neighbour (`isAntiAlias=false`, `isFilterBitmap=false`) ins
  Ziel-Rect, plus 1-px-Schatten, Spiegelung bei Blickrichtung links, Rotation, Emote-Bitmap daneben.
- `StatusBarZoneOverlayView.onDraw` zeichnet `ZoneOverlaySnapshot` mit `drawRect`-Pixeln:
  Wetter, Besucher, Papierflieger, Seifenblasen, Marienkäfer, Ball, Staub, Kalibrierlinie.

## Garderobe

`PetSettings.wardrobeOutfit` (`null` = automatische Rotation nach Jahreszeit) und
`wardrobeHolidayOverride` (Feiertags-Outfits schlagen das feste Outfit). Aufgelöst wird in
`SeasonAndHolidayResolver.resolveWardrobeOutfit`; eine Änderung in den Einstellungen löst in
`PetEngine.updateSettings` den Outfit-Wechsel samt Kamera-Portal aus.

## Konventionen

- UI-Texte auf Deutsch; Release-Commits als „Release vX.Y.Z: …“, `versionName` in `app/build.gradle.kts`.
- Engine-/Sprite-/Behavior-Logik ist reines Kotlin und JVM-testbar halten (in `engine/` importiert nur `SpriteRenderer` Android-Klassen).
- Datenschutz: keine Bildschirminhalte lesen, nur Paketnamen/Fenstergeometrie.
