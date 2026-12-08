<p align="center">
  <a href="https://instaremote.app">
    <img src="docs/screenshots/hero-banner.png" alt="InstaRemote — Everything connected. Nothing in your way." width="100%" />
  </a>
</p>

<h1 align="center">InstaRemote — Android &amp; Wear OS</h1>

<p align="center">
  <strong>Everything connected. Nothing in your way.</strong><br/>
  Independent Bluetooth LE GPS remote, Wake-on-BLE trigger, and synced external mic audio recorder for <strong>Insta360 X3</strong>.
</p>

<p align="center">
  <a href="https://instaremote.app"><img src="https://img.shields.io/badge/Website-instaremote.app-FFD600?style=for-the-badge&logo=googlechrome&logoColor=08090B" alt="Website" /></a>
  <a href="https://github.com/elblogbruno/insta360-remote/releases/latest"><img src="https://img.shields.io/badge/Download-Latest%20APK-FF3B30?style=for-the-badge&logo=android&logoColor=FFFFFF" alt="Download APK" /></a>
  <a href="https://ko-fi.com/brunomoya"><img src="https://img.shields.io/badge/Support-Ko--fi-181A1E?style=for-the-badge&logo=kofi&logoColor=FFD600" alt="Support on Ko-fi" /></a>
</p>

<p align="center">
  <strong>English</strong> · <a href="README.es.md">Español</a> · <a href="https://instaremote.app">Interactive 3D Product Tour</a>
</p>

---

## Screenshots

### Wear OS — Works on Any Wear OS 3+ Smartwatch
*(Full on-screen touch controls `<` `>` + native rotating bezel / crown support on Samsung Galaxy Watch4 Classic & compatible watches)*

| Video Mode (`REC`) | Photo HDR Mode | Live Telemetry |
| :---: | :---: | :---: |
| <img src="docs/screenshots/wear-video.png" alt="Wear OS Video Mode" width="210" /> | <img src="docs/screenshots/wear-main.png" alt="Wear OS Photo HDR Mode" width="210" /> | <img src="docs/screenshots/wear-telemetry.png" alt="Wear OS Telemetry" width="210" /> |

### Android Mobile App

| Camera, Wake-on-BLE &amp; Live Mic VU | GNSS Activity | Devices &amp; Synced Audio |
| :---: | :---: | :---: |
| <img src="docs/screenshots/mobile-camera-v2.png" alt="Android Mobile Camera Screen" width="230" /> | <img src="docs/screenshots/mobile-activity.png" alt="Android Mobile GNSS Activity Screen" width="230" /> | <img src="docs/screenshots/mobile-devices.png" alt="Android Mobile Devices and Audio Screen" width="230" /> |

---

## Key Capabilities

- **Camera Control:**
  - Start/stop recording with real camera state confirmation (never blindly retries an ambiguous command).
  - Capture photos with embedded GPS coordinates, switch video/photo sub-modes (`Video`, `Video HDR`, `Timelapse`, `Bullet Time`, `Photo`, `Photo HDR`, `Night`), resolution & FPS, and self-timer.
- **Wake-on-BLE (`ORBIT` Beacon — Verified on X3):**
  - Keep your Insta360 X3 powered off on your helmet, handlebar, or carbon pole to save battery, and wake it remotely over Bluetooth LE with one tap.
- **Real-Time GNSS Telemetry &amp; GPX/CSV Export:**
  - Streams live GNSS fixes (`LocationManager`, with satellite count and accuracy) to the camera during recording via a screen-off foreground service.
  - Saves every session locally and exports tracks to **GPX** and **CSV**.
- **Synchronized External &amp; Phone Microphone Audio (`.m4a`):**
  - Record **AAC 48 kHz · 128 kbps** audio from your phone's built-in mic, a **USB-C / wired lavalier**, or a **Bluetooth headset / helmet intercom** — automatically started and stopped in lockstep with camera recording confirmation, with a live on-screen VU meter and History export.
- **Three Connection Topologies:**
  - **Phone Direct:** Android phone connects directly to the camera over BLE and streams GNSS.
  - **Watch Direct:** Leave your phone behind — your Wear OS 3+ watch connects directly to the X3 using its own built-in GPS.
  - **Companion Mode:** Control from your wrist while your phone maintains the BLE link and GPS stream (with seamless handoff without stopping an active recording).
- **Any Wear OS 3+ Smartwatch:**
  - Round OLED UI with a 7-segment perimeter mode ring, touch arrows (`<` / `>`) for watches without a rotating bezel or crown, native rotary bezel/crown support with haptic ticks, Wear OS Tile, watch-face complication, Ongoing Activity, and burn-in-safe Ambient Mode.

---

## Download &amp; Install

Download the pre-built APKs from [**GitHub Releases**](https://github.com/elblogbruno/insta360-remote/releases/latest):

| Target | APK | Requirement |
|---|---|---|
| **Android Phone** | `app-mobile-release.apk` (~3 MB) | Android 11+ (`minSdk 30`) |
| **Wear OS Watch** | `app-wear-release.apk` (~4 MB) | Any Wear OS 3+ smartwatch |

Install on Wear OS via ADB (or Wear Installer):

```bash
adb -s <watch-device> install -r app-wear-release.apk
```

### Quick Start

1. Grant permissions: Nearby Bluetooth devices, precise location, and notifications (microphone optional for synced audio; background location is **not** required).
2. Turn on your camera (or wake it with **Wake-on-BLE**), go to **Devices → Scan**, add your `X3 XXXXXX`, and tap **Connect**.
3. On your watch, rotate the bezel/crown or tap `<` / `>` to switch modes, then press the center shutter button.

---

## Architecture &amp; Building

The app defaults to **Direct BLE control (`BE80`)** (Android as GATT central) with **GPS Remote emulation (`CE80`)** as an alternative transport and for Wake-on-BLE. The interactive 3D landing page lives separately in [`web/`](web/).

```text
app-mobile ─┐                         ┌─ core-bluetooth  (DirectBleTransport, GpsRemoteTransport, WakeAdvertiser, CameraScanner)
            ├─ core-runtime (AppGraph,├─ core-location   (AndroidGpsTelemetryProvider)
app-wear  ──┘  SyncedAudioRecorder)   ├─ core-storage    (Room, DataStore, GPX/CSV)
                                      ├─ core-sync       (WearSyncManager, CompanionTransport, SyncCodec)
                                      └─ core-protocol ── core-domain  (pure JVM, no Android dependency)
                                                  core-testing (MockCameraTransport)
```

Requirements: **JDK 17** and **Android SDK 36**.

```bash
./gradlew test               # JVM unit tests (protocol, domain, sync, GPX/CSV export)
./gradlew assembleDebug      # Debug APKs for app-mobile and app-wear
./gradlew assembleRelease    # R8-minified APKs (~3–4 MB)
```

---

## Documentation

- [PROTOCOL.md](docs/PROTOCOL.md) — BLE protocol details, sources, and architecture rationale.
- [COMPATIBILITY.md](docs/COMPATIBILITY.md) — Transparent feature verification matrix across models.
- [VALIDATION.md](docs/VALIDATION.md) — 10-step physical hardware validation checklist.
- [DEBUGGING.md](docs/DEBUGGING.md) — BLE debugging guide.
- [LIMITATIONS.md](docs/LIMITATIONS.md) — Known protocol and hardware limitations.

---

## Support &amp; Disclaimer

If InstaRemote is useful for your rides or adventures, you can support its development on [**Ko-fi**](https://ko-fi.com/brunomoya).

> InstaRemote is an independent open-source project and is not affiliated with, endorsed by, or officially connected to Insta360 or Samsung.  
> Crafted with ♥ by [Bruno Moya](https://brunomoya.com).
