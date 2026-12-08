# Insta360 Remote — Android & Wear OS

**English** | [Español](README.es.md)

Control an **Insta360 X3** (and compatible Insta360 cameras) over Bluetooth LE from your Android phone or Wear OS smartwatch, and embed real-time **device GPS telemetry** directly into your videos — replacing the official Insta360 GPS Smart Remote.

## Screenshots

### Wear OS (Galaxy Watch 4 Classic — Rotating Bezel Mode Dial)

| Video Mode (`REC`) | Photo Mode (`HDR`) | Telemetry |
| :---: | :---: | :---: |
| <img src="docs/screenshots/wear-video.png" alt="Wear OS Video Mode" width="220" /> | <img src="docs/screenshots/wear-main.png" alt="Wear OS Photo HDR Mode" width="220" /> | <img src="docs/screenshots/wear-telemetry.png" alt="Wear OS Telemetry" width="220" /> |

### Android Mobile App

<p align="center">
  <img src="docs/screenshots/mobile-camera.png" alt="Android Mobile Camera Screen" width="280" />
</p>

## Features

- **Camera Control:**
  - Start/stop recording with real camera state confirmation (never blindly retries an ambiguous command).
  - Capture photos with embedded GPS coordinates, switch video/photo sub-modes, lens (360° / single lens where supported), resolution & FPS, and self-timer.
  - Power off and **Wake-on-BLE** to turn the camera on remotely.
- **Live Telemetry:** Battery level, free storage, current capture mode, camera recording timer, Bluetooth RSSI, and automatic reconnection with backoff.
- **Real GNSS / GPS Streaming:**
  - Streams live GNSS fixes (`LocationManager`, with satellite count and accuracy) to the camera during recording.
  - Pre-acquires GPS lock before recording, displays signal quality, and discards stale fixes.
  - Runs reliably with the screen off via a foreground service. Exports tracks to **GPX** and **CSV**.
- **Connection Modes:**
  - **Phone Direct:** Android phone connects directly to the camera over BLE.
  - **Watch Direct:** Wear OS watch connects directly to the camera using the watch's built-in GPS.
  - **Companion Mode:** Watch controls the camera while the phone maintains the BLE link and GPS stream.
  - Seamless handoff between phone and watch without stopping an active recording.
- **Wear OS Native Experience:**
  - Round-screen OLED UI with a **perimeter mode ring** controlled by the **rotating bezel / crown** (tested on Galaxy Watch 4 Classic) with haptic ticks.
  - Adaptive shutter button (`REC` / `STOP` / `Photo`), Wear OS Tile, watch-face complication, Ongoing Activity, and burn-in-safe Ambient Mode.
- **Diagnostics & Simulation:**
  - Hex packet logs, GATT events, MTU, GPS stream rate, latencies, log export, and a raw BLE developer console.
  - Optional **Simulation Mode** (only when explicitly enabled by the user, with a persistent `SIM` indicator).

## Architecture

The app defaults to **Direct BLE control (`BE80`)** (Android as GATT central), enabling explicit commands and queryable camera state. **GPS Remote emulation (`CE80`)** is also included as an alternative transport and for Wake-on-BLE. See [docs/PROTOCOL.md](docs/PROTOCOL.md) for protocol details and references.

```
app-mobile ─┐                         ┌─ core-bluetooth  (DirectBleTransport, GpsRemoteTransport, WakeAdvertiser, CameraScanner)
            ├─ core-runtime (AppGraph,├─ core-location   (AndroidGpsTelemetryProvider)
app-wear  ──┘  foreground service)    ├─ core-storage    (Room, DataStore, GPX/CSV)
                                      ├─ core-sync       (WearSyncManager, CompanionTransport, SyncCodec)
                                      └─ core-protocol ── core-domain  (pure JVM, no Android dependency)
                                                  core-testing (MockCameraTransport)
```

- **`core-domain`:** `CameraController` (single in-flight command, no blind toggles, confirmation without blind retries), `CameraSessionManager` (explicit state machine + backoff reconnection), `TelemetryStreamer`, `RecordingSessionManager`, and `ConnectionDiagnostics`.
- **`core-protocol`:** Packet framing, hand-written protobuf codec, `CameraCommandEncoder`, `CameraResponseDecoder`, `GpsPacketEncoder`, plus `DirectProtocolSession` and `RemoteProtocolSession` fully unit-testable without Bluetooth hardware.

## Building

Requirements: **JDK 17** and **Android SDK 36** (Android Studio Narwhal or newer).

```bash
./gradlew test               # JVM unit tests (protocol, domain, sync, GPX/CSV export)
./gradlew assembleDebug      # Debug APKs for app-mobile and app-wear
./gradlew assembleRelease    # R8-minified APKs (~3–4 MB)
```

| APK | Path |
|---|---|
| Phone | `app-mobile/build/outputs/apk/{debug,release}/` |
| Watch | `app-wear/build/outputs/apk/{debug,release}/` |

Both apps share `applicationId = dev.i360remote` (required by the Wear OS Data Layer).  
Install on Wear OS via ADB:

```bash
adb -s <watch-device> install -r app-wear/build/outputs/apk/debug/app-wear-debug.apk
```

## Quick Start

1. Grant permissions: Nearby Bluetooth devices, precise location, and notifications (background location is **not** required).
2. Turn on your camera, go to **Devices → Scan**, add your `X3 XXXXXX`, and tap **Connect**.
3. On the watch, rotate the bezel/crown to switch between **Video, Video HDR, Timelapse, Bullet Time, Photo, Photo HDR, and Night**, then press the center shutter button.

## Documentation

- [PROTOCOL.md](docs/PROTOCOL.md) — BLE protocol details, sources, and architecture rationale.
- [COMPATIBILITY.md](docs/COMPATIBILITY.md) — Feature verification matrix across models.
- [VALIDATION.md](docs/VALIDATION.md) — 10-step physical hardware validation checklist.
- [DEBUGGING.md](docs/DEBUGGING.md) — BLE debugging guide.
- [LIMITATIONS.md](docs/LIMITATIONS.md) — Known protocol and hardware limitations.
