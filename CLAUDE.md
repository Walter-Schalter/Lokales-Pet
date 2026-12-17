# CLAUDE.md – Pixel-Pet (Lokales-Pet)

Android-App (Kotlin, klassische Views, Netzwerk nur für Live-Wetter in `WeatherTrigger`): ein 24×24-Pixel-Haustier lebt
als Overlay in der Statusleiste und reagiert auf die gerade offene App, Sensoren und Systemereignisse.
Package: `com.pixelpet.companion`, minSdk 26, target/compileSdk 37, Java 17.

## Build & Tests

- `gradle testDebugUnitTest` – JVM-Unit-Tests (`app/src/test/...`: PetEngine, SpriteRenderer, BehaviorDirector, Triggers)
- `gradle assembleRelease` – signiert nur, wenn `KEYSTORE_FILE` & Co. gesetzt sind
- CI: `.github/workflows/build.yml` (Push auf `main` → Tests, signiertes APK, GitHub-Release `latest`)
- Kein Gradle-Wrapper im Repo; CI nutzt Gradle 9.3.1. Lokal braucht der Build das Android-SDK
  (Platform `android-37.0`, Build-Tools 36.0.0) über `ANDROID_HOME` oder `local.properties`.

## Aufbau (`app/src/main/java/com/pixelpet/companion/`)

| Paket | Inhalt |
|---|---|
| `service/` | `PetOverlayService` (Foreground-Service, besitzt Fenster + Render-Loop), `PetAccessibilityService` (App-Erkennung), `PetTileService` (Quick-Settings-Kachel) |
| `engine/` | `PetEngine` (zentrale Zustandsmaschine, ~3850 Zeilen: Position, Zustände, Reaktionen → `PetRenderSnapshot`), ausgelagert: `ZoneGeometry` (Zonen-/Bildschirm-Geometrie), `EyeController` (Blinzeln & Blickrichtung), `DustPuffSystem` (Staubwölkchen), `BehaviorDirector` (wählt Verhalten/Tageslaune), `SpriteRenderer` (Pixel → Bitmap, LRU-Cache), `PetState.kt` (alle Enums/Datenklassen: `PetAppearance`, `ZoneOverlaySnapshot`, `PetScreenBounds`, `LoopMode` …) |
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
