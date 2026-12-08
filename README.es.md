# Insta360 Remote — Android y Wear OS

[English](README.md) | **Español**

Controla una **Insta360 X3** (y cámaras Insta360 compatibles) por Bluetooth LE desde el teléfono o el reloj e incrusta en el vídeo el **GPS del propio dispositivo**, sustituyendo al GPS Smart Remote oficial.

## Capturas de pantalla

### Wear OS (Galaxy Watch 4 Classic — Dial de modos con bisel giratorio)

| Modo Vídeo (`REC`) | Modo Foto (`HDR`) | Telemetría |
| :---: | :---: | :---: |
| <img src="docs/screenshots/wear-video.png" alt="Wear OS Modo Vídeo" width="220" /> | <img src="docs/screenshots/wear-main.png" alt="Wear OS Modo Foto HDR" width="220" /> | <img src="docs/screenshots/wear-telemetry.png" alt="Wear OS Telemetría" width="220" /> |

### App móvil Android

<p align="center">
  <img src="docs/screenshots/mobile-camera.png" alt="Pantalla de cámara en Android" width="280" />
</p>

## Qué hace

- **Control:**
  - Grabar y detener con confirmación real de la cámara: nunca reenvía un comando dudoso.
  - Foto con posición GPS, modos de vídeo y foto, lente 360° o única (en modelos compatibles), resolución y FPS, y temporizador.
  - Apagar y encender por BLE (**Wake-on-BLE**).
- **Telemetría:** batería, almacenamiento libre, modo actual, tiempo de grabación de la cámara, señal BT y reconexión automática.
- **GPS:**
  - Posiciones GNSS reales (`LocationManager`, con satélites y precisión) enviadas a la cámara durante la grabación.
  - Preadquisición antes de grabar, calidad visible y descarte de posiciones obsoletas.
  - Funciona con la pantalla apagada (servicio en primer plano). Exporta rutas a **GPX** y **CSV**.
- **Modos de conexión:**
  - **Teléfono directo:** el móvil se conecta directamente a la cámara por BLE.
  - **Reloj directo:** el reloj se conecta directamente usando su propio GPS integrado.
  - **Companion:** el reloj controla la cámara mientras el teléfono mantiene el enlace BLE y el GPS.
  - Traspaso entre dispositivos sin detener la grabación.
- **Wear OS:** interfaz OLED circular, **anillo perimetral de modos con el bisel/corona giratoria** (probado en Galaxy Watch 4 Classic), botón disparador adaptable (`REC` / `STOP` / `Foto`), vibración háptica, Tile, complicación, Ongoing Activity y modo ambiente.
- **Diagnóstico:** registro hex, eventos GATT, MTU, suscripciones, frecuencia GPS, latencias, exportación y consola de desarrollo.
- **Simulación:** solo si el usuario la elige, con un indicador **SIM** permanente.

## Arquitectura

Se usa el **control directo BE80** (Android como central), con órdenes explícitas y estado consultable. La **emulación del GPS Remote (CE80)** queda como alternativa y para el encendido. La justificación y las fuentes están en [docs/PROTOCOL.md](docs/PROTOCOL.md).

```
app-mobile ─┐                         ┌─ core-bluetooth  (DirectBleTransport, GpsRemoteTransport, WakeAdvertiser, CameraScanner)
            ├─ core-runtime (AppGraph,├─ core-location   (AndroidGpsTelemetryProvider)
app-wear  ──┘  servicio en 1er plano) ├─ core-storage    (Room, DataStore, GPX/CSV)
                                      ├─ core-sync       (WearSyncManager, CompanionTransport, SyncCodec)
                                      └─ core-protocol ── core-domain  (JVM puro, sin Android)
                                                  core-testing (MockCameraTransport)
```

- **`core-domain`:** `CameraController` (un comando en vuelo, sin *toggles* a ciegas, confirmación sin reenvío), `CameraSessionManager` (máquina de estados y reconexión con *backoff*), `TelemetryStreamer`, `RecordingSessionManager` y `ConnectionDiagnostics`.
- **`core-protocol`:** tramas, protobuf a mano, `CameraCommandEncoder`, `CameraResponseDecoder` y `GpsPacketEncoder`, más las sesiones `DirectProtocolSession` y `RemoteProtocolSession`, que se pueden probar sin Bluetooth.

## Compilar

Requisitos: **JDK 17** y **Android SDK 36** (Android Studio Narwhal o posterior).

```bash
./gradlew test               # Pruebas JVM (protocolo, dominio, sincronización, exportación)
./gradlew assembleDebug      # app-mobile y app-wear (debug)
./gradlew assembleRelease    # APK reducidos con R8 (~3–4 MB)
```

| APK | Ruta |
|---|---|
| Teléfono | `app-mobile/build/outputs/apk/{debug,release}/` |
| Reloj | `app-wear/build/outputs/apk/{debug,release}/` |

Ambas apps comparten `applicationId = dev.i360remote`, requisito de la Data Layer de Wear OS.  
Instala el APK del reloj con:

```bash
adb -s <reloj> install -r app-wear/build/outputs/apk/debug/app-wear-debug.apk
```

## Primer uso

1. Concede los permisos: Bluetooth cercano, ubicación precisa y notificaciones. **No** se pide ubicación en segundo plano.
2. Ve a *Dispositivos → Buscar* con la cámara encendida, añade la `X3 XXXXXX` y pulsa *Conectar*.
3. En el reloj, gira el bisel o corona para elegir modo (**Vídeo, Vídeo HDR, Timelapse, Bullet Time, Foto, Foto HDR, Noche**) y pulsa el botón central.

## Documentación

- [PROTOCOL.md](docs/PROTOCOL.md): protocolo, fuentes y elección de arquitectura.
- [COMPATIBILITY.md](docs/COMPATIBILITY.md): qué está verificado y dónde.
- [VALIDATION.md](docs/VALIDATION.md): protocolo de validación física en 10 pasos.
- [DEBUGGING.md](docs/DEBUGGING.md): depuración BLE.
- [LIMITATIONS.md](docs/LIMITATIONS.md): limitaciones conocidas.
