# Pillion — Lightweight BLE Companion for Ather Rizta S

**Pillion** is an ultra-lightweight, open-source Android companion app for the **Ather Rizta S (DeepView LCD)**. Built with zero AndroidX/Material dependencies (< 1 MB APK), it runs smoothly alongside Spotify even on 2–3 GB RAM phones.

> **Disclaimer:** Independent community project, not affiliated with or endorsed by Ather Energy. Pillion only uses standard Bluetooth Low Energy (BLE) display packets—it does not modify scooter firmware, motor control, or riding modes.

---

## Features
- **BLE Pairing & Auto-Reconnect:** Advertises the Ather pairing/AES reconnect service with automatic fallback cycling and continuous advertising after disconnect.
- **Turn-by-Turn Navigation (No Google Maps Needed Open):**
  - **Optional TomTom Live-Traffic Routing:** Paste a free TomTom API key (2,500 req/day) for live-traffic motorcycle routes, accurate ETAs, and automatic 3-minute traffic refreshes.
  - **Built-in OSRM Fallback:** Works out of the box with no API key required.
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

## Step-by-Step Setup

### 1. Download & Install
1. Go to [**Releases**](https://github.com/VHARD6/Pillion/releases) and download the latest `Pillion-v*.apk`.
2. Tap the APK to install (allow *Install unknown apps* if prompted).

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
OSRM works out of the box with no key, but **TomTom** adds live traffic, roadblocks, and accurate ETAs (free **2,500 requests/day**, no credit card required—a 30-minute ride uses ~10 requests).
1. Sign up at **[developer.tomtom.com](https://developer.tomtom.com/)** (Freemium plan).
2. Open **Dashboard → Keys → Create key**, give it a name (e.g., `Pillion`), and check **Routing API**. *(Leave Domain whitelisting **OFF**.)*
3. Copy your key, paste it into **"TomTom API key (optional, live traffic)"** in Pillion, and tap **Save**.
4. The button will verify the key live and show **`✓ OK`** when connected.

### 6. Start Navigating
You have three ways to set a destination (and you can **close Google Maps** right after):
1. **Pick on Map (Recommended for exact gates/buildings):** Tap **Pick exact gate / building on Map**, search or pan/pinch-zoom to the exact gate, and tap **Confirm Pin**.
2. **Search or Paste:** Type a place name, coordinates, or Maps link and tap **Route**.
3. **Share from Google Maps:** In Google Maps, tap **Share → Pillion**.
4. Tap **Save** to add the current destination (or pinned gate coordinates) to your **1-tap Saved Places**. Long-press a saved chip to delete it.

---

## Building from Source
- **JDK 17**, Android SDK 35 (`minSdk = 26`, `targetSdk = 35`)
- Run:
  ```bash
  ./gradlew assembleDebug testDebugUnitTest
  ```

## License
[MIT License](LICENSE) — Copyright (c) 2026 VHARD6.
