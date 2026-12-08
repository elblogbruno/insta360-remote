<p align="center">
  <a href="https://instaremote.app">
    <img src="docs/screenshots/hero-banner.png" alt="InstaRemote — Todo conectado. Nada en tu camino." width="100%" />
  </a>
</p>

<h1 align="center">InstaRemote — Android y Wear OS</h1>

<p align="center">
  <strong>Todo conectado. Nada en tu camino.</strong><br/>
  Mando remoto Bluetooth LE con GPS, Wake-on-BLE y grabador de audio externo sincronizado para <strong>Insta360 X3</strong>.
</p>

<p align="center">
  <a href="https://instaremote.app"><img src="https://img.shields.io/badge/Web-instaremote.app-FFD600?style=for-the-badge&logo=googlechrome&logoColor=08090B" alt="Web" /></a>
  <a href="https://github.com/elblogbruno/insta360-remote/releases/latest"><img src="https://img.shields.io/badge/Descargar-Último%20APK-FF3B30?style=for-the-badge&logo=android&logoColor=FFFFFF" alt="Descargar APK" /></a>
  <a href="https://ko-fi.com/brunomoya"><img src="https://img.shields.io/badge/Apoyar-Ko--fi-181A1E?style=for-the-badge&logo=kofi&logoColor=FFD600" alt="Apoyar en Ko-fi" /></a>
</p>

<p align="center">
  <a href="README.md">English</a> · <strong>Español</strong> · <a href="https://instaremote.app">Experiencia 3D interactiva</a>
</p>

---

## Capturas de pantalla

### Wear OS — Compatible con cualquier smartwatch Wear OS 3+
*(Controles táctiles `<` `>` en pantalla + soporte nativo para bisel giratorio o corona en Samsung Galaxy Watch4 Classic y relojes compatibles)*

| Modo Vídeo (`REC`) | Modo Foto HDR | Telemetría en vivo |
| :---: | :---: | :---: |
| <img src="docs/screenshots/wear-video.png" alt="Wear OS Modo Vídeo" width="210" /> | <img src="docs/screenshots/wear-main.png" alt="Wear OS Modo Foto HDR" width="210" /> | <img src="docs/screenshots/wear-telemetry.png" alt="Wear OS Telemetría" width="210" /> |

### App móvil Android

| Cámara, Wake-on-BLE y vúmetro | Actividad GNSS | Equipos y audio sincronizado |
| :---: | :---: | :---: |
| <img src="docs/screenshots/mobile-camera-v2.png" alt="Pantalla de cámara en Android" width="230" /> | <img src="docs/screenshots/mobile-activity.png" alt="Pantalla de actividad GNSS en Android" width="230" /> | <img src="docs/screenshots/mobile-devices.png" alt="Pantalla de equipos y audio en Android" width="230" /> |

---

## Capacidades principales

- **Control de cámara:**
  - Grabar y detener con confirmación real de la cámara (nunca reenvía a ciegas comandos ambiguos).
  - Fotografías con GPS incrustado, 7 modos de captura (`Vídeo`, `Vídeo HDR`, `Timelapse`, `Bullet Time`, `Foto`, `Foto HDR`, `Noche`), resolución y FPS, y temporizador.
- **Wake-on-BLE (Baliza `ORBIT` — Verificado en X3):**
  - Mantén tu Insta360 X3 apagada en el casco, manillar o palo selfie para ahorrar batería y enciéndela a distancia por BLE con un solo toque.
- **Telemetría GNSS en tiempo real y exportación GPX/CSV:**
  - Envía posiciones GNSS reales (`LocationManager`, con satélites y precisión) a la cámara durante la grabación incluso con la pantalla apagada.
  - Guarda cada sesión en el historial y exporta las rutas en **GPX** y **CSV**.
- **Audio sincronizado con cualquier micrófono del móvil (`.m4a`):**
  - Graba audio **AAC 48 kHz · 128 kbps** con el micrófono integrado del teléfono, un **micrófono USB-C / de solapa** o un **intercomunicador / auriculares Bluetooth**, sincronizado automáticamente con el inicio y parada de la cámara, con vúmetro en vivo y guardado en el Historial.
- **Tres modos de conexión:**
  - **Teléfono directo:** el móvil conecta directamente a la cámara por BLE y envía el GPS.
  - **Reloj directo:** deja el móvil atrás — tu reloj Wear OS 3+ conecta directamente a la X3 usando su propio GPS integrado.
  - **Modo Companion:** controla desde tu muñeca mientras el teléfono mantiene el enlace BLE y el flujo GPS.
- **Cualquier smartwatch Wear OS 3+:**
  - Interfaz circular OLED con anillo perimetral de 7 modos, flechas táctiles en pantalla para relojes sin bisel ni corona, soporte nativo de bisel giratorio/corona con respuesta háptica, Tile, complicación, Ongoing Activity y modo Ambient seguro contra quemados.

---

## Descarga e instalación

Descarga los APK listos para instalar desde [**GitHub Releases**](https://github.com/elblogbruno/insta360-remote/releases/latest):

| Dispositivo | APK | Requisito |
|---|---|---|
| **Teléfono Android** | `app-mobile-release.apk` (~3 MB) | Android 11+ (`minSdk 30`) |
| **Reloj Wear OS** | `app-wear-release.apk` (~4 MB) | Cualquier reloj Wear OS 3+ |

Instalar en Wear OS por ADB (o Wear Installer):

```bash
adb -s <watch-device> install -r app-wear-release.apk
```

### Inicio rápido

1. Concede los permisos: Bluetooth cercano, ubicación precisa y notificaciones (micrófono opcional para audio sincronizado; **no** se pide ubicación en segundo plano).
2. Enciende tu cámara (o despiértala con **Wake-on-BLE**), ve a **Equipos → Buscar**, añade tu `X3 XXXXXX` y pulsa **Conectar**.
3. En el reloj, gira el bisel/corona o toca `<` / `>` para elegir modo y pulsa el botón central.

---

## Arquitectura y compilación

Por defecto usa **Control directo BLE (`BE80`)** con **emulación de mando GPS (`CE80`)** como transporte alternativo y para Wake-on-BLE. La landing page 3D interactiva vive separada en [`web/`](web/).

```text
app-mobile ─┐                         ┌─ core-bluetooth  (DirectBleTransport, GpsRemoteTransport, WakeAdvertiser, CameraScanner)
            ├─ core-runtime (AppGraph,├─ core-location   (AndroidGpsTelemetryProvider)
app-wear  ──┘  SyncedAudioRecorder)   ├─ core-storage    (Room, DataStore, GPX/CSV)
                                      ├─ core-sync       (WearSyncManager, CompanionTransport, SyncCodec)
                                      └─ core-protocol ── core-domain  (JVM puro, sin Android)
                                                  core-testing (MockCameraTransport)
```

Requisitos: **JDK 17** y **Android SDK 36**.

```bash
./gradlew test               # Tests unitarios JVM (protocolo, dominio, sync, exportación GPX/CSV)
./gradlew assembleDebug      # APKs debug para app-mobile y app-wear
./gradlew assembleRelease    # APKs release minificados con R8 (~3–4 MB)
```

---

## Documentación

- [PROTOCOL.md](docs/PROTOCOL.md) — protocolo BLE, fuentes y elección de arquitectura.
- [COMPATIBILITY.md](docs/COMPATIBILITY.md) — matriz transparente de compatibilidad verificada.
- [VALIDATION.md](docs/VALIDATION.md) — protocolo de validación física en 10 pasos.
- [DEBUGGING.md](docs/DEBUGGING.md) — guía de depuración BLE.
- [LIMITATIONS.md](docs/LIMITATIONS.md) — limitaciones conocidas del protocolo y hardware.

---

## Apoya el proyecto y aviso

Si InstaRemote te resulta útil en tus rutas o grabaciones, puedes apoyar su desarrollo en [**Ko-fi**](https://ko-fi.com/brunomoya).

> InstaRemote es una aplicación independiente de código abierto y no está afiliada, respaldada ni asociada oficialmente con Insta360 ni con Samsung.  
> Creada con ♥ por [Bruno Moya](https://brunomoya.com).
