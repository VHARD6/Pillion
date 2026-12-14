# Pillion — Lightweight BLE Companion for Ather Rizta S

**Pillion** is an ultra-lightweight, open-source Android companion app for the **Ather Rizta S (DeepView LCD)** built with zero AndroidX/Material dependencies (< 1 MB APK) so it runs smoothly alongside Spotify even on 3 GB RAM phones.

## Features
- **Guaranteed BLE Pairing & Auto-Reconnect:** Advertises the Ather `0xFFA0` pairing/AES reconnect service data with automatic fallback cycling.
- **Standalone Offline / OSRM Turn-by-Turn Navigation:** Enter a place name, coordinates, or Google Maps link — Pillion routes via OSRM and sends live turn arrows & Ather-rounded distances over BLE, so **you do not need Google Maps open**.
- **Auto-Reroute on Wrong Turn:** Detects off-route deviations and automatically recalculates.
- **Roundabout Exit & Street Banner Fallback:** Displays roundabout exits (e.g. `EXIT 2 150M`) and upcoming street hints (`150M MG RD`) in the DeepView `t=2` Music zone, then restores your playing track.
- **1-Tap Saved Places:** Save frequent destinations for instant 1-tap navigation before riding.
- **Spotify / Media Control from Handlebar:** Syncs track info to the dash and maps handlebar joystick RX events to play/pause, next, and previous track.
- **Call Control & Decline-with-SMS (`RX=8`):** Answer or decline incoming calls from the handlebar switchgear and auto-send a customizable quick-reply SMS when declining.
- **WhatsApp Dash Alerts (`t=4`):** Forwards sanitized WhatsApp message previews to the cluster.
- **Built-in GitHub Releases Update Checker:** Notifies you when a newer release is published on [VHARD6/Pillion](https://github.com/VHARD6/Pillion/releases).

## Setup
1. **Install the APK** from [Releases](https://github.com/VHARD6/Pillion/releases).
2. **Enter your Scooter Name / 11-char BLE Pairing Key** in the app (found via the official Ather app or a BLE scanner looking for service `0xFFA0`).
3. **Grant Permissions:**
   - Bluetooth, Location, Phone/SMS permissions in the app.
   - **Notification Access** for Pillion in Android Settings *(on Android 13+, open App Info → `⋮` → **Allow restricted settings** first if sideloaded)*.
4. Tap **Start**, pair with your Rizta S, and ride.

## Building from Source
- **JDK 17**, Android SDK 35 (`minSdk = 26`, `targetSdk = 35`)
- Run:
  ```bash
  ./gradlew assembleDebug testDebugUnitTest
  ```

## Disclaimer
Independent community project, not affiliated with or endorsed by Ather Energy. Ride safely and keep your eyes on the road.
