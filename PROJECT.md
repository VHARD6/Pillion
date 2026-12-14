# Project: Pillion (Ather Rizta S Companion) — R1–R5 Extension

## Architecture
Pillion is a zero-AndroidX, zero-Material Kotlin Android application (`com.custom.athercompanion`, `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`) optimized for 3 GB RAM devices and an APK ceiling of `< 1,200,000` bytes (baseline: `926,967` bytes).

```
MainActivity (android.app.Activity, alabaster/midnight/mint XML UI)
  ├── SavedPlacesStore (SharedPreferences "ather_companion" + pure-Kotlin JSON)
  ├── Quick-Reply SMS Config (SharedPreferences "ather_companion")
  ├── Runtime Permissions (incl. SEND_SMS)
  └── Triggers ──▶ OfflineNavEngine (GPS/OSRM TBT + RouteTracker auto-reroute)
                       │
                       ├──▶ DashFormatter (Ather LCD distance rounding & media cleanup)
                       ▼
AtherBleService (Foreground GATT Server, 5 services A–E, TX queue, RX 0..18)
  ▲                    ▲
  │ t=1,4,2,6          │ t=1 (call) & RX=8 (Decline + SmsManager)
  │                    │
AtherNotificationListener        CallStateReceiver
  ├── Google Maps TBT (t=6)        └── Captures incoming number on RINGING
  ├── WhatsApp Alerts (t=4 -> C)
  └── Spotify Media (t=2 -> B)
```

### Pure-JVM Testability Principle
All core business logic—distance rounding, media title/artist formatting, BLE `serviceForType` & `t=4` JSON payload formatting, off-route cross-track math & reroute cooldown state machine, WhatsApp notification filtering/extraction, and Saved Places JSON serialization—lives in pure-Kotlin types with zero `android.*` static initialization or stub-dependent calls so `gradle testDebugUnitTest` runs natively on the JVM using `junit:junit:4.13.2` without inflating `app-debug.apk`.

---

## Feature Inventory
Every requirement from `ORIGINAL_REQUEST.md` and the Phase 0 Survey is assigned to a milestone below:

| # | Feature | Description | Milestone | Source |
|---|---------|-------------|-----------|--------|
| F1 | Build & Test Toolchain Config | Configure `junit:junit:4.13.2` (`testImplementation`), `testOptions`, zero runtime/AndroidX/Material deps, preserve `< 1.2 MB` APK | M1 | survey_1 |
| F2 | Ather LCD Distance Rounding | Pure-Kotlin `roundAtherDistance(meters)` across `>1000->100m`, `300..1000->50m`, `20..300->10m`, `10..20->10m`, `<10->0m` | M1 | ORIGINAL_REQUEST R3 |
| F3 | Media Title & Artist Formatting | Pure-Kotlin cleanup (strip `(feat. ...)`, `[Remaster...]`, ` - Remastered...`, extra whitespace) & dash-safe truncation | M1 | ORIGINAL_REQUEST R3 |
| F4 | BLE `t=4` Payload & `SERVICE_C` Mapping | Pure-JVM-safe `serviceForType(4) == "9f30e471-a96f-439e-acf6-04e1811917b3"` and `t=4` WhatsApp JSON payload builder (`AtherBleProtocol`) | M1 | ORIGINAL_REQUEST R4, survey_3 |
| F5 | OSRM Polyline Geometry & Destination Retention | Fetch `overview=full&geometries=geojson` and retain `(destLat, destLon, destLabel)` + `routeGeneration` in `OfflineNavEngine` | M2 | ORIGINAL_REQUEST R1, survey_2 |
| F6 | Off-Route Detection & Cooldown Auto-Reroute | Pure-Kotlin `RouteTracker` (point-to-segment distance, accuracy gate, hysteresis, cooldown) + `OfflineNavEngine` auto-reroute | M2 | ORIGINAL_REQUEST R1, survey_2 |
| F7 | Coordinate Navigation Overload & Route Reset | `OfflineNavEngine.startNavigation(context, label, lat, lon)` + clean state reset when switching routes | M2 | ORIGINAL_REQUEST R2, survey_2 |
| F8 | WhatsApp Notification Interception (`t=4`) | Intercept `com.whatsapp` / `com.whatsapp.w4b`, filter group summaries/duplicates, format & enqueue `t=4` over `SERVICE_C` | M3 | ORIGINAL_REQUEST R4, survey_3 |
| F9 | Media & Maps TBT Formatting Integration | Wire `DashFormatter` into `AtherNotificationListener` (`t=2` Spotify + `t=6` Maps) and `OfflineNavEngine` (`t=6`) | M3 (Maps/Media) & M2 (Nav) | ORIGINAL_REQUEST R3, survey_2, survey_3 |
| F10 | `SEND_SMS` Permission, Handshake & `RX = 8` Decline-with-SMS | Declare `SEND_SMS`, pass real grant status in `t=0`, capture incoming number in `CallStateReceiver`, end call + guarded `SmsManager` on `RX = 8` | M3 | ORIGINAL_REQUEST R4, survey_3 |
| F11 | Saved Places Local Persistence | `SavedPlace` model & JSON store backed by `SharedPreferences("ather_companion")` (`"saved_places"`), surviving restarts | M4 | ORIGINAL_REQUEST R2, survey_1 |
| F12 | 1-Tap Saved Places & Quick-Reply SMS UI + `SEND_SMS` Request | Save/view/delete Saved Places & 1-tap routing in Turn-by-Turn card; configurable quick-reply SMS input & `SEND_SMS` request in `MainActivity` | M4 | ORIGINAL_REQUEST R2/R4/R5, survey_1 |
| F13 | E2E Test Suite (Tiers 1–4) & Final Verification | Opaque-box E2E test suite (`TEST_READY.md`), full Tier 1–4 pass, Tier 5 adversarial hardening, APK size `< 1.2 MB`, `testDebugUnitTest` 0 failures | E2E Track + M5 | ORIGINAL_REQUEST AC |

---

## Milestones

| # | Name | Scope | Dependencies | Status |
|---|------|-------|-------------|--------|
| M1 | Build/Test Config, Formatters & BLE `t=4` Protocol | `app/build.gradle.kts`, `DashFormatter.kt`, `AtherBleProtocol.kt`, unit tests (`unit/M1*Test.kt`) | none | DONE (APK 937,487 B; 21/21 M1 tests; Gate PASS) |
| M2 | Navigation Auto-Reroute & Coordinate Routing | `RouteMath.kt` / `RouteTracker.kt`, `OfflineNavEngine.kt`, unit tests (`unit/M2*Test.kt`) | M1 | DONE (APK 960,751 B; 14/14 M2 tests; Gate PASS) |
| M3 | WhatsApp `t=4`, Media Hook & Call Decline-with-SMS `RX=8` | `AndroidManifest.xml`, `WhatsappParser.kt`, `AtherNotificationListener.kt`, `CallStateReceiver.kt`, `AtherBleService.kt`, `CallDeclineManager.kt`, unit tests (`unit/M3*Test.kt`) | M1 | IN_PROGRESS |
| M4 | Saved Places Persistence, 1-Tap UI & `MainActivity` Permissions | `SavedPlace.kt`, `SavedPlacesStore.kt`, `MainActivity.kt`, `activity_main.xml`, `strings.xml`/drawables, unit tests (`unit/M4*Test.kt`) | M2, M3 | PLANNED |
| E2E | E2E Testing Track (Independent, Parallel) | `TEST_INFRA.md`, `app/src/test/java/com/custom/athercompanion/e2e/*`, `scripts/run_e2e.ps1`, `TEST_READY.md` | none (runs parallel) | IN_PROGRESS |
| M5 | Final Milestone: E2E Pass (Tiers 1–4) & Tier 5 Hardening | Phase 1: pass 100% E2E Tiers 1–4 + `assembleDebug` + `testDebugUnitTest`; Phase 2: Tier 5 adversarial gap hardening | M4, E2E (`TEST_READY.md`) | PLANNED |

---

## Interface Contracts

### 1. `DashFormatter` (M1 -> M2, M3)
Package: `com.custom.athercompanion` (pure Kotlin, zero `android.*` / `org.json.*`)
- `fun roundAtherDistance(meters: Int): Int`
  - `meters < 10 -> 0` (also clamp negative inputs to `0`)
  - `meters in 10 until 20 -> 10`
  - `meters in 20..300 -> ((meters + 5) / 10) * 10` (nearest 10m; e.g., `20 -> 20`, `25 -> 30`, `294 -> 290`, `300 -> 300`)
  - `meters in 301..1000 -> ((meters + 25) / 50) * 50` (nearest 50m; e.g., `325 -> 350`, `1000 -> 1000`)
  - `meters > 1000 -> ((meters + 50) / 100) * 100` (nearest 100m; e.g., `1049 -> 1000`, `1050 -> 1100`)
- `fun formatMediaTitle(raw: String?, maxLen: Int = 28): String`
  - Strips control chars, collapses whitespace, strips common Spotify noise (`(feat. ...)`, `(ft. ...)`, `(with ...)`, `[Remastered...]`, `(Remastered...)`, ` - Remastered...`, ` - Single Version`, ` - Radio Edit`, ` - Live...`), trims trailing punctuation/hyphens, truncates cleanly to `maxLen` (with `...` or `…` if > `maxLen`).
- `fun formatMediaArtist(raw: String?, maxLen: Int = 22): String`
  - Same whitespace/control cleanup and truncation to `maxLen`.
- `fun formatWhatsappText(raw: String?, maxLen: Int = 80): String`
  - Strips control chars/newlines -> single space, truncates cleanly for Rizta S dash / BLE MTU.

### 2. `AtherBleProtocol` (M1 -> M3, E2E)
Package: `com.custom.athercompanion`
- **JVM-safe initialization**: `ADV_SERVICE_DATA_UUID` MUST NOT throw `Stub!` during class initialization on JVM (use `by lazy` or separate `ParcelUuid` helper).
- `const val SERVICE_C_UUID_STR = "9f30e471-a96f-439e-acf6-04e1811917b3"`
- `fun serviceForTypeUuid(t: Int): String` (pure-JVM string UUID lookup; `serviceForType(t: Int): UUID` delegates to `UUID.fromString(serviceForTypeUuid(t))` so `serviceForType(4).toString() == "9f30e471-a96f-439e-acf6-04e1811917b3"` works on JVM!).
- `fun buildWhatsappAlertJson(sender: String, message: String, packageName: String = "com.whatsapp", timestampMs: Long = System.currentTimeMillis()): String`
  - Pure-Kotlin JSON serializer producing valid `{"t":4,"data":{"title":...,"message":...,"sender":...,"package":...,"app":"WhatsApp"},"currentTime":...}` (with JSON-escaped strings and formatted lengths via `DashFormatter`).
- `fun buildWhatsappAlertData(sender: String, message: String, packageName: String = "com.whatsapp"): Any` (for `AtherBleService.enqueue(4, ...)` at Android runtime; `wrapPayload` handles `JSONObject` or pre-serialized raw JSON string cleanly).
- `buildTbtData(...)` rounds `distanceMeters` via `DashFormatter.roundAtherDistance(distanceMeters)` (and `remainingMeters` if `> 0` or passed directly — note: `OfflineNavEngine` and `AtherNotificationListener` also use `roundAtherDistance` for UI/dedup consistency).
- `buildMediaData(...)` formats `title` and `artist` via `DashFormatter.formatMediaTitle` / `formatMediaArtist`.

### 3. `RouteTracker` & `OfflineNavEngine` (M2 -> M4, E2E)
Package: `com.custom.athercompanion`
- Pure-Kotlin `LatLon(val lat: Double, val lon: Double)` and `RouteTracker`:
  - `offRouteThresholdMeters: Double = 60.0`
  - `maxAcceptableAccuracyMeters: Float = 50f`
  - `requiredConsecutiveOffRoute: Int = 2`
  - `rerouteCooldownMs: Long = 20_000L`
  - `fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double`
  - `fun distanceToPolylineMeters(lat: Double, lon: Double, polyline: List<LatLon>): Double`
  - `fun evaluateLocation(lat: Double, lon: Double, accuracyMeters: Float?, nowMs: Long, polyline: List<LatLon>, isRerouting: Boolean): RerouteDecision` (returns `ON_ROUTE`, `IGNORED_LOW_ACCURACY`, `OFF_ROUTE_PENDING`, `TRIGGER_REROUTE`, or `COOLDOWN_ACTIVE`).
- `OfflineNavEngine`:
  - `fun startNavigation(context: Context, destinationInput: String)` (existing signature preserved)
  - `fun startNavigation(context: Context, label: String, lat: Double, lon: Double)` (new 1-tap coordinate overload)
  - `fun stopNavigation()` (clears `activeDestLat`/`Lon`/`Label`, bumps `routeGeneration`, resets `RouteTracker`)

### 4. `SavedPlacesStore` & `PrefsKeys` (M3, M4 -> E2E)
- SharedPreferences file: `"ather_companion"` (`MODE_PRIVATE`)
- Keys:
  - `"saved_places"`: JSON array of `{ "id": String, "label": String, "query": String, "lat": Double?, "lon": Double? }`
  - `"quick_reply_sms"`: `String` (default: `"Riding my Ather right now, I'll call you back soon."`)
- Pure-Kotlin `SavedPlace` + `SavedPlacesCodec` (`encode(List<SavedPlace>): String`, `decode(String?): List<SavedPlace>`, `addOrUpdate`, `removeById`) testable on JVM without `SharedPreferences` or `org.json`.

### 5. `AndroidManifest.xml` & `MainActivity` & `AtherBleService` (M3, M4)
- `AndroidManifest.xml` declares `<uses-permission android:name="android.permission.SEND_SMS" />`.
- `MainActivity.missingRuntimePermissions(context: Context): List<String>` includes `Manifest.permission.SEND_SMS`.
- `AtherBleService.hasSmsPermission(): Boolean` checks `checkSelfPermission(Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED` (never hardcoded `false`).
- `AtherBleService.handleScooterCommand(RX_CALL_DECLINE_SMS /* 8 */)`: calls `telecom?.endCall()`, checks `SEND_SMS` permission + non-blank incoming caller number before calling `SmsManager`.

---

## Code Layout
- **Pure-Kotlin Logic & Android App**: `app/src/main/java/com/custom/athercompanion/`
  - M1: `DashFormatter.kt`, `AtherBleProtocol.kt`
  - M2: `RouteTracker.kt`, `OfflineNavEngine.kt`
  - M3: `WhatsappParser.kt`, `CallDeclineManager.kt`, `AtherNotificationListener.kt`, `CallStateReceiver.kt`, `AtherBleService.kt`
  - M4: `SavedPlace.kt`, `SavedPlacesStore.kt`, `MainActivity.kt`
- **Resources & Manifest**:
  - M3: `app/src/main/AndroidManifest.xml`
  - M4: `app/src/main/res/layout/activity_main.xml`, `app/src/main/res/values/strings.xml` (if used), `app/src/main/res/drawable/` (only minimal shape XMLs matching alabaster `#F4F5F7` / midnight `#162538` / mint `#7BF1A8`)
- **Gradle Config**:
  - M1: `app/build.gradle.kts` (`testImplementation("junit:junit:4.13.2")` only; zero AndroidX/Material/runtime deps)
- **Unit Tests (Milestone-owned)**:
  - `app/src/test/java/com/custom/athercompanion/unit/` (`M1*Test.kt`, `M2*Test.kt`, `M3*Test.kt`, `M4*Test.kt`)
- **E2E Test Suite (E2E Track-owned)**:
  - `app/src/test/java/com/custom/athercompanion/e2e/` (`Tier1*Test.kt` .. `Tier4*Test.kt`, and `Tier5*Test.kt` in Final Milestone Phase 2)
  - `scripts/run_e2e.ps1` (single command runner executing `gradle.bat assembleDebug`, APK size check `< 1,200,000` bytes, `app/build.gradle.kts` dependency audit, and `gradle.bat testDebugUnitTest --tests "com.custom.athercompanion.e2e.*"`)

---

## Build & Verification Environment
- **Gradle executable**: `C:\Users\omras\.gradle\wrapper\dists\gradle-8.14.3-all\10utluxaxniiv4wxiphsi49nj\gradle-8.14.3\bin\gradle.bat`
- **APK Output**: `app\build\outputs\apk\debug\app-debug.apk` (must be `< 1,200,000` bytes)
- **Cached Offline Test Dependencies**: `junit:junit:4.13.2` (and `org.json:json:20180813` if needed, though pure-Kotlin JSON serialization avoids `android.jar` shadowing)
