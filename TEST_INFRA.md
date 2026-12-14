# E2E Test Infrastructure — Pillion (Ather Rizta S Companion)

## 1. Test Philosophy
- **Opaque-Box & Requirement-Driven**: Every test in `app/src/test/java/com/custom/athercompanion/e2e/` is derived strictly from `ORIGINAL_REQUEST.md` (R1–R5 & Acceptance Criteria) and `PROJECT.md` (§ Feature Inventory F1–F13 & § Interface Contracts), independent of internal implementation details.
- **Pure-JVM Execution**: All E2E business logic, protocol serialization, off-route spatial math, distance rounding, media/WhatsApp formatting, Saved Places persistence codecs, and static build/manifest/UI contract audits execute directly on the JVM via `junit:junit:4.13.2` (`gradle testDebugUnitTest`) with zero AndroidX, Robolectric, or emulator overhead.
- **Self-Contained & Isolated**: Each test constructs its own state, uses deterministic timestamps/coordinates, relies on no execution order, and performs zero network I/O.
- **Zero-Bloat Enforcement**: The E2E runner (`scripts/run_e2e.ps1`) gates every run on dependency audits (`app/build.gradle.kts` free of AndroidX/Material/heavy UI libraries), `SEND_SMS` manifest/activity guards, successful `assembleDebug` build, and `app-debug.apk < 1,200,000` bytes.

---

## 2. Feature Inventory & Tier Mapping (N = 13 Features)

| ID | Feature | Tier 1 (Feature Coverage, >= 5) | Tier 2 (Boundary & Corner, >= 5) | Tier 3 (Cross-Feature) | Tier 4 (Real-World) |
|----|---------|----------------------------------|-----------------------------------|------------------------|---------------------|
| F1 | Build & Test Toolchain Config | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-01, T3-15 | S1, S8 |
| F2 | Ather LCD Distance Rounding | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (6 tests) | T3-02, T3-03 | S1, S2, S5 |
| F3 | Media Title & Artist Formatting | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (6 tests) | T3-04, T3-06 | S1, S4, S7 |
| F4 | BLE `t=4` Payload & `SERVICE_C` Mapping | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-05, T3-06, T3-11 | S1, S3, S7 |
| F5 | OSRM Polyline Geometry & Destination Retention | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-01, T3-02, T3-07 | S2, S5, S6 |
| F6 | Off-Route Detection & Cooldown Auto-Reroute | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (6 tests) | T3-02, T3-03, T3-07 | S1, S2, S5, S6 |
| F7 | Coordinate Navigation Overload & Route Reset | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-01, T3-08 | S1, S5, S6 |
| F8 | WhatsApp Notification Interception (`t=4`) | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-05, T3-11, T3-12 | S1, S3, S4, S7 |
| F9 | Media & Maps TBT Formatting Integration | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-03, T3-04, T3-09 | S1, S4, S5 |
| F10 | `SEND_SMS` Permission, Handshake & `RX=8` Decline-with-SMS | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-10, T3-11, T3-13 | S1, S3, S7 |
| F11 | Saved Places Local Persistence | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (6 tests) | T3-01, T3-08, T3-14 | S1, S5, S6, S8 |
| F12 | 1-Tap Saved Places & Quick-Reply SMS UI + `SEND_SMS` Request | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-08, T3-10, T3-14 | S1, S3, S6, S8 |
| F13 | E2E Test Suite & Final Verification | `Tier1FeatureCoverageTest` (5 tests) | `Tier2BoundaryCornerTest` (5 tests) | T3-12, T3-15 | S1–S8 |

### Coverage Thresholds (N = 13)
- **Tier 1 (Feature Coverage)**: Required `>= 5 * 13 = 65` tests — **65 tests implemented** (5 per feature F1–F13).
- **Tier 2 (Boundary & Corner Cases)**: Required `>= 5 * 13 = 65` tests — **69 tests implemented** (>= 5 per feature F1–F13).
- **Tier 3 (Cross-Feature Combinations)**: Required `>= 13` tests — **15 tests implemented**.
- **Tier 4 (Real-World Scenarios)**: Required `>= max(5, 13/2) = 7` scenarios — **8 scenarios implemented**.
- **Total Tiers 1–4**: **157 opaque-box E2E tests**.

---

## 3. Test Architecture
- **Package**: `com.custom.athercompanion.e2e`
- **Location**: `app/src/test/java/com/custom/athercompanion/e2e/`
  - `E2eSupport.kt`: Pure-Kotlin test support utilities — project root discovery (`settings.gradle.kts`), strict RFC-8259 JSON parser/validator (avoids `android.jar` `org.json.JSONObject` stub), XML DOM parser, and realistic GPS route polyline fixtures.
  - `Tier1FeatureCoverageTest.kt`: Representative happy-path coverage for every feature F1–F13.
  - `Tier2BoundaryCornerTest.kt`: Threshold boundaries, null/empty/unicode/escaping edge cases, degenerate geometry, GPS accuracy & cooldown boundaries, corrupt JSON recovery, permission/APK ceilings.
  - `Tier3CrossFeatureTest.kt`: Pairwise & multi-feature pipelines (Saved Place -> Route -> Off-route -> Reroute -> Ather distance rounding -> BLE `t=6`; Spotify + WhatsApp + TBT sharing BLE services A/B/C/D; `SEND_SMS` handshake & `RX=8` decline flow; route reset isolating `RouteTracker` cooldown/streaks).
  - `Tier4RealWorldScenariosTest.kt`: End-to-end rider journeys combining multiple subsystems.
- **Runner**: `scripts/run_e2e.ps1`
  - Step 1: Audit `app/build.gradle.kts` for zero AndroidX/Material/heavy UI dependencies and presence of `junit:junit:4.13.2`.
  - Step 2: Verify `app/src/main/AndroidManifest.xml` declares `android.permission.SEND_SMS` and `MainActivity.kt` handles `SEND_SMS`.
  - Step 3: Execute `gradle.bat assembleDebug` (exit code 0) and assert `app\build\outputs\apk\debug\app-debug.apk` size `< 1,200,000` bytes.
  - Step 4: Execute `gradle.bat testDebugUnitTest --tests "com.custom.athercompanion.e2e.*"` (exit code 0).

---

## 4. Real-World Scenarios (Tier 4)
1. **S1 — Morning Commute Full Stack**: Tap "Work" Saved Place -> route loaded -> rider misses turn twice (after 1 low-accuracy GPS glitch ignored) -> auto-reroute triggers -> Ather distance rounding applied across thresholds -> Spotify track cleaned -> WhatsApp `t=4` alert over `SERVICE_C` -> incoming call declined via `RX=8` with custom quick-reply SMS.
2. **S2 — Urban Multi-Turn & Cooldown Anti-Thrashing**: Dense city route with sharp turns, roundabout exit, prolonged off-route parallel service road within 20s cooldown, then valid reroute after cooldown expiry.
3. **S3 — WhatsApp Business & Denied `SEND_SMS` Fallback**: Incoming `com.whatsapp.w4b` message with newlines/emojis/quotes formatted for `t=4`, paired with `SEND_SMS` denied -> `t=0` reflects `smsPermission` accurately and `RX=8` ends call safely without crashing.
4. **S4 — Spotify Heavy Metadata + Google Maps Notification TBT**: Long `(feat. ...)` / `[2024 Remaster]` track & artist cleanup alongside parsed Maps TBT maneuvers (`km` -> `m` -> `roundAtherDistance`) dispatched across `SERVICE_B` and `SERVICE_D`.
5. **S5 — Mid-Ride Destination Switch (Route Reset)**: Active navigation to "Gym" experiences 1 off-route fix (`OFF_ROUTE_PENDING`), rider taps "Home" Saved Place -> clean reset prevents stale streak from immediately firing `TRIGGER_REROUTE` on the new route.
6. **S6 — Saved Places CRUD Persistence Lifecycle**: Add 4 places (with and without coordinates), update existing place label/coords, delete one place, serialize/deserialize through `SavedPlacesCodec`, and launch 1-tap routing on remaining place.
7. **S7 — High-Frequency BLE Queue Coexistence (`t=1, 2, 4, 6`)**: Concurrent call, media, WhatsApp (`SERVICE_C`), and TBT (`SERVICE_D`) payloads verify disjoint service UUID routing and bounded payload lengths suitable for Rizta S BLE MTU & compact LCD.
8. **S8 — Potato-Phone Footprint & Alabaster/Midnight/Mint UI Compliance**: Full verification of zero-AndroidX APK (`< 1.2 MB`), valid non-Material XML layout preserving Pillion's `#F4F5F7` / `#162538` / `#7BF1A8` aesthetic, and zero heavy runtime dependencies.
