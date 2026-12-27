# Architektur – Pixel-Pet

Ausgelagert aus `CLAUDE.md`. Nur lesen, wenn die Aufgabe diese Teile betrifft.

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
