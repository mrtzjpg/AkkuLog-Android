# Projekt-Spezifikation: Langzeit-Akku- & App-Verbrauchs-Tracker (Android)

## Rolle & Auftrag
Du bist ein Senior Android Engineer und UI/UX-Designer. Erstelle auf Basis dieser Spezifikation ein sauberes, modulares Android-Projekt in **Kotlin + Jetpack Compose** (inkl. Unit-Tests, Datenbank-Schema, Providern, WorkManager, Notification/Tile-Komponenten und Lokalisierung). Falls eine `SPEC.md` im Workspace angelegt werden soll, speichere diese Spezifikation dort ebenfalls ab.

---

## 0. Agent-Skills & Token-/Code-Optimierung (Arbeitsweise)
Nutze die lokal installierten Skills gezielt und tokenbewusst:
* **Token-Economizer-Skill:** Falls ein Skill zur Token-/Kontext-Optimierung lokal installiert ist, wende ihn aktiv an:
  * Lies nur die jeweils benötigten Dateien, Abschnitte oder Referenzen statt ganzer Verzeichnisse oder riesiger Log-/Code-Blöcke auf einmal.
  * Nutze gezielte Suche/Filterung statt blindem Einlesen großer Dateien, halte Zwischenberichte prägnant und vermeide unnötige Wiederholungen bereits bekannter Inhalte.
* **Code-Optimierungs-Skill(s):** Falls ein oder mehrere Skills für Code-Qualität, Refactoring, Performance oder Android-/Kotlin-Optimierung lokal installiert sind, wende sie bei Implementierung und Review aktiv an:
  * Schreibe sauberen, idiomatischen Kotlin- & Compose-Code (stabile State-Typen, `remember` / `derivedStateOf`, keine unnötigen Recompositionen oder Allokationen in Loops/Composables, saubere Coroutine-Scopes/Dispatchers, SQL-Indizes/Queries ohne N+1-Abfragen).
  * Halte Optimierungen zweckmäßig und nachvollziehbar (kein Over-Engineering oder spekulatives Mikro-Tuning ohne Nutzen).
* **Material-Expressive-Skill (`asimawdah/material-expressive-skill`):** Siehe Abschnitt 2.

---

## 1. Projektziel, USPs & Vision
Entwickle eine native Android-App, die den **Akkuverbrauch (mAh und %)** sowie die **Nutzungszeit (Vordergrund- & Hintergrundzeit)** jeder installierten App **ab Installationszeitpunkt dauerhaft („für immer“)** aufzeichnet, lokal speichert und über beliebige Zeiträume auswertet.

Im Gegensatz zu nativen Android-Akku-Einstellungen (die nach Ladevorgängen zurückgesetzt werden) arbeitet die App wie ein Langzeit-Stromzähler mit **Delta-Erfassung**. Alle Daten bleiben lokal und offline auf dem Gerät (kein Cloud-Zwang, kein Abo-Modell, voller CSV/JSON-Export + lokales Backup/Restore).

### Kern-USPs gegenüber klassischen Akku-Apps
1. **Echte Langzeit-Historie & Update-Korrelation:** Speichert Verbrauchsdaten über Wochen/Monate/Jahre und verknüpft Auffälligkeiten mit App-Updates (`versionName` / `lastUpdateTime`).
2. **Nahtloser Hybrid-Modus:** Nutzt Shizuku (`dumpsys batterystats --checkin`) für exakte Vordergrund- & Hintergrund-mAh und fällt nach einem Geräteneustart (solange Shizuku noch nicht gestartet ist) automatisch auf Standard-APIs zurück.
3. **Minimaler Eigenverbrauch:** Keine permanente 1-Sekunden-Polling-Schleife im Foreground-Service, sondern periodische `WorkManager`-Snapshots + Lade-/Power-Broadcasts.
4. **Saubere Trennung „Auf Akku“ vs. „Am Ladegerät“:** Kennzeichnet Deltas mit `isCharging`, damit Laden/Navigation am Kabel die Akku-Drain-Statistik nicht verfälscht.
5. **Modernes Pixel-UX + System-Integrationen:** Material 3 Expressive, Dynamic Color, Android-16-Live-Ladebenachrichtigung (mit Fallback), Quick-Settings-Tile für die ETA-Uhrzeit und optionale Shizuku-Energieaktionen.

---

## 2. UI/UX & Design-System: Material 3 Expressive (Pixel-Stil)

### Skill-Integration (`asimawdah/material-expressive-skill`)
* **Primärer Design-Skill:** Nutze für UI-Architektur, Komponentenauswahl, Motion, Accessibility, RTL und UI-Reviews den Skill **`material-expressive-skill`** (`https://github.com/asimawdah/material-expressive-skill`).
* **Prüfung & Setup:** Prüfe zuerst (token-sparend per Verzeichnis-/Dateicheck), ob `material-expressive-skill` bereits im lokalen Agent-Skills-Verzeichnis installiert ist. Falls nicht und Shell-/Netzwerkzugriff erlaubt ist, installiere ihn (z. B. via `npx skills add asimawdah/material-expressive-skill` oder Klonen in das lokale Skills-Verzeichnis) und lies zuerst `SKILL.md` sowie nur die für **Android / Jetpack Compose** relevanten `references/`. Falls keine Installation möglich ist, wende die unten stehenden Prinzipien direkt an.
* **Verbindliche Leitplanken für den Skill:**
  * Verifiziere alle verwendeten Material-3-Compose-APIs gegen die tatsächlich aufgelösten Versionen in `libs.versions.toml` / `build.gradle.kts` (keine nicht-existenten oder experimentellen APIs ohne Check verwenden).
  * Nutze die Checklisten des Skills gezielt für **Zustände** (*Loading, Empty, Error, Disabled, Recovery*), **Reduced Motion**, **Kontraste** und **RTL-Layouts**.
  * System-spezifische Android-Features wie Android-16-Live-Updates (`Notification.ProgressStyle`) und `TileService` richten sich nach den offiziellen Android-SDK-APIs in Abschnitt 6.

### Pixel-Orientierung & visuelle Merkmale
Orientiere dich visuell eng an nativen Google-Pixel-Apps (*Pixel Einstellungen -> Akku*, *Digital Wellbeing*, *Pixel Wetter*):
* **Dynamic Color (`MaterialTheme.colorScheme`):** Unterstützung für Android Dynamic Color ab Android 12+ (Light & Dark Mode) plus optionaler AMOLED-Pitch-Black-Modus.
* **Typografie & Zahlen:** Markante Display-Zahlen für Hauptkennzahlen, `fontFeatureSettings = "tnum"` (`tabular-nums`) für saubere Spaltenausrichtung bei mAh, Zeiten und Prozenten.
* **Formen & Container:** Abgerundete Cards (`RoundedCornerShape(24.dp)` / `28.dp` für Hero-Cards, `16.dp` für Listen-Cards), Gruppierung primär über `surfaceContainerLow` / `surfaceContainer` statt harter Trennlinien.
* **Expressive Controls:** Pill-förmige Segmented Buttons für Zeiträume (`Heute`, `7 Tage`, `30 Tage`, `Gesamt`, `Benutzerdefiniert`), Filter-Chips (`Alle`, `Vordergrund`, `Hintergrund`, `WLAN`, `Mobilfunk`), fließende Motion-Übergänge und Edge-to-Edge (`WindowInsets`).

---

## 3. Kern-Architektur: Hybrid-Datenerfassung (`BatteryDataProvider`)
Definiere ein einheitliches Interface `BatteryDataProvider`, das normalisierte `AppUsageSample`- und `DevicePowerSample`-Objekte liefert:

1. **Modus `AUTO` (Empfohlen):** Bevorzugt `ShizukuBatteryProvider`, sobald verfügbar, und fällt automatisch auf `StandardApiProvider` zurück (inkl. sichtbarem Status-Badge & letztem Snapshot-Zeitstempel).
2. **Weg B – `ShizukuBatteryProvider`:**
   * Integriert `rikka.shizuku` (ohne Root-Pflicht).
   * Liest Systemdaten via `dumpsys batterystats --checkin` (mit sauberem, testbarem Parser).
   * Erfasst Vordergrund-mAh, Hintergrund-mAh, Vordergrundzeit, Hintergrundzeit, Wakelock-Zeit sowie Netzwerk-Kontext (WLAN vs. Mobilfunk) pro `packageName`.
3. **Weg A – `StandardApiProvider`:**
   * Nutzt `UsageStatsManager` (`PACKAGE_USAGE_STATS`) für Vordergrund-Nutzungszeiten.
   * Nutzt `BatteryManager` (`BATTERY_PROPERTY_CHARGE_COUNTER` in µAh, `BATTERY_PROPERTY_CURRENT_NOW`) zur Berechnung des Stromflusses im Akkubetrieb sowie für den Screen-Off-Standby-Verbrauch (während `isCharging == true` nicht als Entladung werten).
   * Markiert Einträge transparent mit `dataSource = STANDARD_API`.

---

## 4. Langzeit-Persistenz, Charging-Handling & Delta-Engine (Room / SQLite)
* **Trigger:**
  * Periodischer `WorkManager`-Job (konfigurierbar, Standard: alle 30–60 Min.).
  * `BroadcastReceiver` für `ACTION_POWER_CONNECTED`, `ACTION_POWER_DISCONNECTED`, `ACTION_BATTERY_CHANGED` (bei größeren Sprüngen / Voll-Schwelle) und `ACTION_SHUTDOWN`.
* **Charging-Logik:**
  * Sofort-Snapshot bei `ACTION_POWER_CONNECTED`, reguläre Snapshots während des Ladens und Sofort-Snapshot bei `ACTION_POWER_DISCONNECTED`, damit Resets (z. B. bei ~90–100 %) nicht verloren gehen.
  * Jedes Delta mit `isCharging` speichern (`Auf Akku` vs. `Am Ladegerät` auswertbar).
* **Delta-Algorithmus:**
  * Vergleicht aktuellen Rohwert $R_{neu}$ mit letztem gespeicherten Rohwert $R_{alt}$ in `last_snapshot`:
    * Wenn $R_{neu} \ge R_{alt}$: $\Delta = R_{neu} - R_{alt}$
    * Wenn $R_{neu} < R_{alt}$ (Android-Reset erkannt): $\Delta = R_{neu}$
  * Addiert $\Delta$ auf Tages-/Stunden-Aggregate.
* **Room-Tabellen:**
  * `daily_app_stats` (`date`, `packageName`, `appLabelCache`, `isUninstalled`, `foregroundTimeMs`, `backgroundTimeMs`, `foregroundMah`, `backgroundMah`, `chargingFgMah`, `chargingBgMah`, `wakelockTimeMs`, `wifiTimeMs`, `mobileTimeMs`, `dataSource`)
  * `hourly_device_stats` (`timestampHour`, `screenOnMs`, `screenOffMs`, `screenOnMah`, `screenOffMah`, `avgTempCelsius`, `networkType`, `isCharging`)
  * `last_snapshot` (`packageName`, `rawFgMah`, `rawBgMah`, `rawFgMs`, `rawBgMs`, `capturedAt`, `sourceType`)
  * `app_version_history` (`packageName`, `versionCode`, `versionName`, `detectedAt`, `lastUpdateTime`)
  * `charging_sessions` & `battery_health_log` (`startTime`, `endTime`, `startLevel`, `endLevel`, `chargedMah`, `estimatedFullCapacityMah`, `maxTempCelsius`, `chargerType`)

---

## 5. Baseline-, Effizienz- & Anomalie-Erkennung
* **Eigene Langzeit-Baseline (lokal):** Rollierender Median (z. B. 30 Tage) für `fgMahPerHour` (getrennt nach WLAN und Mobilfunk) und `bgMahPerDay` pro App.
* **Kategorie-Benchmarks ab Tag 1:** Nutzt `ApplicationInfo.category` als grobe Einordnung, solange wenig eigene Historie existiert.
* **Update-Korrelation & Ausreißer-Erkennung:** Erkennt Abweichungen gegenüber der eigenen Baseline, verknüpft Sprünge mit `PackageInfo.lastUpdateTime` / `versionName` (*„+X % seit Update auf v…“*) und bietet optionale lokale Anomalie-Benachrichtigungen.

---

## 6. Akku-Restlaufzeit (ETA), Live-Ladebenachrichtigung & Quick-Settings-Tile
1. **ETA-Engine:**
   * **Entladen:** Berechnet aus aktuellem Ladestand (`%`), geschätzter Restkapazität (`mAh`) und Verbrauchsraten: (a) *Live-Trend* (letzte 30–60 Min.), (b) *Persönlicher Alltagsmix* (eigene Screen-On- und Screen-Off-Raten + typische Bildschirmzeit -> inkl. voraussichtlicher Uhrzeit), (c) *Reiner Standby*.
   * **Laden:** Berechnet aus Ladestrom/Ladekurve Restdauer & voraussichtliche Uhrzeit bis **80 %** und **100 %**.
   * Teilt den aktuellen ETA-Stand über einen schnellen Cache mit Dashboard, Notification und Quick-Settings-Tile.
2. **Live-Benachrichtigung beim Laden:**
   * Zeigt beim Laden Fortschritt (`%`), ETA bis 80 % / 100 %, Temperatur und Ladeleistung/Strom.
   * Ab **Android 16 (API 36)** *Live Updates* (`Notification.ProgressStyle`, `setRequestPromotedOngoing(true)`) mit Drosselung (z. B. alle 30–60 s oder bei Prozentänderungen) nutzen; darunter Fallback auf normale Ongoing-Notification.
3. **Quick-Settings-Tile (`TileService`):**
   * Zeigt im Subtitle (`Tile.setSubtitle(...)` ab API 29) die ETA-Uhrzeit an (z. B. `Bis ~23:40` oder `80 % ~16:15`), aktualisiert bei `onStartListening()` und bei ETA-Updates, und öffnet beim Tippen die App (oder wechselt den ETA-Modus).

---

## 7. Shizuku-Energieaktionen (Optionales Modul / Best-Effort)
* Gezielte App-Bremse aus der Verbrauchsliste heraus (*force-stop*, *Standby-Bucket* `rare`/`restricted`, Hintergrund-Execution einschränken) sowie konfigurierbare Profile (z. B. *Akku sparen unterwegs* mit Helligkeits-Limit, optionalem Netzwerk-Modus-Wechsel und ausgewählten Hintergrund-Apps).
* **Capability-Check:** Prüft vorab, ob ein Befehl auf dem Gerät/Android-Stand wirkt und nicht überschrieben wird; kennzeichnet nicht unterstützte Optionen klar und setzt keinen Root-Zugriff (keine direkten Kernel-Governor-Eingriffe) voraus.

---

## 8. Screens, Navigation & Export
4 Hauptbereiche (Material 3 Navigation Bar) + App-Detailansicht:
1. **Übersicht:** ETA-Card, Hero-Card (mAh/%, SOT, Screen-Off-Drain, Provider-Status), Zeitraum-Pills, Verlaufs-Chart, Top-Apps-Liste (sortierbar, Baseline-/Anomalie-Badges, Schnellaktion).
2. **App-Detailansicht:** Gesamtverbrauch seit Installation, `mAh/h`, Hintergrund-Anteil, WLAN/Mobilfunk, Update-Historie, Langzeit-Verlauf, Baseline-/Kategorie-Vergleich, ggf. `Deinstalliert`-Badge.
3. **Akku & Gesundheit:** Geschätzte Restkapazität (`mAh` & `%`), Ladezyklen, Temperaturverlauf, Ladevorgänge (inkl. Trennung `Auf Akku` vs. `Am Ladegerät`).
4. **Aktionen, Einstellungen & Daten:** Shizuku-Energieaktionen & Profile, Live-Ladebenachrichtigung & QS-Tile-Setup, Datenquellen-Wahl, Anomalie-Alarme, **CSV-/JSON-Export**, **lokales Backup & Restore** sowie **Sprachauswahl (Per-App Locale)**.

---

## 9. Internationalisierung (Top 10 Sprachen)
Unterstütze `values` / `values-en`, `values-zh-rCN`, `values-hi`, `values-es`, `values-fr`, `values-ar` (mit `android:supportsRtl="true"` und `start`/`end`-Layouts), `values-bn`, `values-pt` (bzw. `values-pt-rBR`), `values-ru` und `values-de`. Nutze `stringResource(...)` und `pluralStringResource(...)` (`<plurals>`) konsequent ohne hartcodierte UI-Strings.

---

## 10. Empfohlenes Vorgehen
Arbeite in klaren Schritten (unter Beachtung der Token-Economizer-, Code-Optimierungs- und Material-Expressive-Skills):
1. **Skills prüfen, Theme, i18n & UI-Gerüst:** Installierte Skills (Token-Economizer, Code-Optimierung, `material-expressive-skill`) gezielt laden, Material 3 Expressive Theme + Top-10-Sprachen + Navigation + Screens mit Mock-Daten und vollständigen UI-States (*Loading/Empty/Error*) aufbauen.
2. **Datenbank & Engines:** Room-DB + Delta-/Charging-/Baseline-/ETA-Engine inkl. Unit-Tests.
3. **Data Provider:** `StandardApiProvider` und `ShizukuBatteryProvider` (`dumpsys batterystats --checkin` Parser).
4. **System-Integration:** `WorkManager`, Lade-Receiver, Android-16-Live-Charging-Notification (mit Fallback) & Quick-Settings-Tile.
5. **Aktionen, Export & Audits:** Capability-geprüfte Shizuku-Aktionen, Anomalie-Alarme, CSV/JSON-Export + Backup/Restore sowie Code-Optimierungs- und UI-Review anhand der Skills.
