# Pillion — Lightweight BLE Companion for Ather Rizta S

**Pillion** is an ultra-lightweight, open-source Android companion app for the **Ather Rizta S (DeepView LCD)**. Built with zero AndroidX/Material dependencies (< 1 MB APK), it runs smoothly alongside Spotify even on 2–3 GB RAM phones.

> **Safety & Disclaimer:** Use at your own risk. **Do not operate your phone while riding.** This is an independent, unofficial community project not affiliated with or endorsed by Ather Energy. Pillion uses standard Bluetooth Low Energy (BLE) display packets matching the Ather pairing flow and may stop working after future Ather firmware or app updates.

---

## Screenshots & Demo
*Coming soon — feel free to add photos or a short clip of the Rizta S DeepView dash showing navigation, music, and alerts!*

---

## Features
- **BLE Pairing & Auto-Reconnect:** Advertises the Ather pairing/AES reconnect service with automatic fallback cycling and continuous advertising after disconnect.
- **Turn-by-Turn Navigation (No Google Maps Needed Open):**
  - **Optional TomTom Live-Traffic Routing:** Paste a free TomTom API key (2,500 req/day) for live-traffic motorcycle routes, accurate ETAs, and automatic 3-minute traffic refreshes.
  - **OSRM Fallback (Best-Effort):** Works out of the box with no API key required. *(The public OSRM demo servers have fair-use limits and do not include live traffic.)*
  - **Lightweight Map Pin Picker:** Pure-Android Canvas map (no WebView) to zoom, pan, and drop a pin on the exact society gate or building.
  - **Smart Auto-Reroute & Arrival:** Detects missed turns and U-turns, shows `REROUTE` on the dash, and holds `DESTINATION REACHED` for 6 seconds on arrival.
  - **Roundabout Exit & Street Hints:** Flashes `EXIT <N> <DIST>` and upcoming street names in the DeepView `t=2` Music zone, then restores your playing track.
  - **Screen-Off Reliability:** Uses a lightweight wake lock while navigating so updates keep reaching the scooter in your pocket.
- **1-Tap Saved Places:** Save frequent spots (including exact map pins) for instant routing.
- **Spotify / Media Control:** Syncs track titles to the dash and maps handlebar controls to Play/Pause, Next, Previous, and Volume.
- **Call Control & Decline-with-SMS:** Answer or reject incoming calls from the handlebar switchgear and auto-send a customizable quick-reply SMS when declining.
- **WhatsApp Dash Alerts:** Sends sanitized alerts to the bottom-left Settings/Alert (`t=4`) segment (optional toggle to mirror into Music `t=2`).
- **Night Mode & Optional Ride History:** Built-in dark mode toggle, opt-in local ride history (last 15 rides), and a lightweight GitHub Releases update checker.

---

## Privacy & Network Calls
Because this is a sideloaded APK that requests sensitive permissions, here is exactly how your data is handled:
- **No analytics, no tracking, no accounts, no custom server.** Your saved places, quick-reply SMS, pairing key, TomTom API key, and optional ride history stay strictly on your phone.
- **Why each permission is requested:**
  - **Bluetooth:** Communicate with your scooter over BLE.
  - **Location:** Live GPS for turn-by-turn navigation (and required by Android for BLE).
  - **Phone / Call Log / Contacts:** Display caller ID and answer/decline calls from the handlebar.
  - **SMS:** Send your quick-reply message *only* when you decline a call with SMS.
  - **Notification Access:** Read active Spotify/media track info and WhatsApp alert previews locally to forward over BLE.
- **Only outbound network calls made by the app:**
  - **Routing:** `router.project-osrm.org` / `routing.openstreetmap.de` (best-effort fallback), or `api.tomtom.com` *(only if you add your own TomTom key)*.
  - **Place search (when you search):** `www.google.com/search?tbm=map`, `geocode.arcgis.com`, `photon.komoot.io`, `nominatim.openstreetmap.org`.
  - **Map tiles (when Map Pin Picker is open):** `tile.openstreetmap.org`.
  - **Update check (once on app open):** `api.github.com/repos/VHARD6/Pillion/releases/latest`.

---

## Tested On
- **Scooter:** Ather Rizta S (DeepView LCD).
- **Android:** Requires Android 8.0+ (`minSdk = 26`, `targetSdk = 35`), designed for low-RAM (2–3 GB) phones.

---

## Experimental / Untested Variants
These scooters share the **7-inch DeepView™ LCD** and pair through the official Ather app, so Pillion is expected to work with similar BLE behavior, **but they have not been verified on hardware yet**:
- **Ather Konarc S125 (EL platform):**
  - **Bluetooth pairing, calls & music controls** use the same DeepView/Ather app stack and have experimental name detection (`"Konarc"`) built in.
  - **Turn-by-turn navigation** requires **AtherStack™ Pro** (Pro Pack) on the scooter.
  - Newer EL-platform firmware may use slightly different handlebar button RX codes or TBT icon IDs — use **Handlebar Button Mapper** (and **Probe Dash Icons → TBT Icons**) if any button or arrow doesn't match.
- **Ather 450S (DeepView LCD):** Shares the same DeepView display class; untested.

*If you test Pillion on a Konarc S125 or 450S, please open an issue with your phone model, Android version, whether pairing succeeded, and what worked (plus any Debug log lines if something didn't).*

---

## Known Issues
- **No live traffic on OSRM:** Without an optional TomTom API key, routing uses public OSRM servers (best-effort, no live traffic or roadblocks).
- **Mute/Unmute & some handlebar codes:** Depending on scooter firmware, the dash `MUTE/UNMUTE` buttons may send different RX bytes not yet mapped (or be firmware-controlled).
- **Bluetooth auto-reconnect quirks:** Some Android devices may occasionally need **Force re-pair** if Android's Bluetooth cache gets stuck.
- **Konarc S125 & 450S untested:** Confirmed on Rizta S only (see Experimental above).

---

## Step-by-Step Setup

### 1. Download & Install
1. Go to [**Releases**](https://github.com/VHARD6/Pillion/releases) and download the latest `Pillion-v*.apk`.
2. Tap the APK to install (allow *Install unknown apps* if prompted).

**Optional APK Checksum (`Pillion-v2.1-lite.apk`):**
```text
SHA-256: A07003BDD68AF4710BAFC96ABD8499AB4E2006F7DC8E7523DA0214B5CFBEF78D
```

### 2. Grant Permissions
1. Open **Pillion** and tap **Permissions**.
2. Allow **Bluetooth**, **Location**, **Phone / Call Log / Contacts**, and **SMS** (needed for decline-with-SMS).
3. Tap **Notification access** and enable **Pillion Nav & Media**.
   - **Android 13+ users:** If the toggle is greyed out because the app was sideloaded, go to **Phone Settings → Apps → Pillion → `⋮` (top right) → Allow restricted settings**, then come back and enable Notification Access.

### 3. Find & Enter Your Pairing Key
1. Open the official **Ather app** and look at your scooter's name.
2. Enter your scooter's name in Pillion (up to **11 letters, no spaces**):
   - **If longer than 11 letters:** Example: `"Rizta Scooter"` → enter **`RiztaScoote`** (first 11 characters).
   - **If shorter than 11 letters:** Example: `"Rizta"` → just enter **`Rizta`**.
3. *(You can also tap **Token help** in the app anytime for this guide or a 1-tap clipboard paste.)*

### 4. Pair with Your Ather Rizta S
1. Make sure **Bluetooth** and **Location** are turned **ON** on your phone.
2. Force-stop the official Ather app if it is running in the background so it doesn't compete for Bluetooth advertising.
3. Select **Pairing** mode and tap **Connect scooter**.
4. Confirm the matching pairing code on both your phone and the scooter joystick.
5. After the first pairing, Pillion switches to **Reconnect** automatically whenever you turn the scooter off and back on.
   - If Android's Bluetooth cache ever gets stuck, tap **Force re-pair**.

### 5. (Optional) Add Live Traffic with a Free TomTom API Key
OSRM works out of the box with no key (best-effort), while **TomTom** adds live traffic, roadblocks, and accurate ETAs (free **2,500 requests/day**, no credit card required—a 30-minute ride uses ~10 requests).
1. Sign up at **[developer.tomtom.com](https://developer.tomtom.com/)** (Freemium plan).
2. Open **Dashboard → Keys → Create key**, give it a name (e.g., `Pillion`), and check **Routing API**. *(Leave Domain whitelisting **OFF**.)*
3. Copy your key, paste it into **"TomTom API key (optional, live traffic)"** in Pillion, and tap **Save**.
4. The button will verify the key live and show **`✓ OK`** when connected.

### 6. Start Navigating
You have **three ways** to set a destination (and you can **close Google Maps** right after):
1. **Pick on Map (Recommended for exact gates/buildings):** Tap **Pick exact gate / building on Map**, search or pan/pinch-zoom to the exact gate, and tap **Confirm Pin**.
2. **Search or Paste:** Type a place name, coordinates, or Maps link and tap **Route**.
3. **Share from Google Maps:** In Google Maps, tap **Share → Pillion**.

> **Saving Places:** Tap **Save** to add the current destination (or pinned gate coordinates) to your **1-tap Saved Places**. Long-press a saved chip to delete it.

---

## Building from Source
- **JDK 17**, Android SDK 35 (`minSdk = 26`, `targetSdk = 35`)
- Run:
  ```bash
  ./gradlew assembleDebug testDebugUnitTest
  ```

## License
[MIT License](LICENSE) — Copyright (c) 2026 VHARD6.
