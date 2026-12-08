# Insta360 Remote — Android y Wear OS

Controla una **Insta360 X3** por Bluetooth LE desde el teléfono o el reloj e incrusta en el vídeo
el **GPS del propio dispositivo**, sustituyendo al GPS Smart Remote oficial.

> **Estado:** compila y pasa las pruebas, pero **aún no se ha validado sobre una X3 física**.
> Sigue [docs/VALIDATION.md](docs/VALIDATION.md) antes de confiar en una grabación importante.

## Qué hace

- **Control:**
  - Grabar y detener con confirmación real de la cámara: nunca reenvía un comando dudoso.
  - Foto con posición, modo de vídeo y foto, lente 360° o única, resolución y FPS, temporizador.
  - Apagar, y encender por BLE (Wake-on-BLE).
- **Telemetría:** batería, almacenamiento, modo actual, tiempo de grabación de la cámara, señal BT y reconexión automática.
- **GPS:**
  - Posiciones GNSS reales (`LocationManager`, con satélites) enviadas a la cámara durante la grabación.
  - Preadquisición antes de grabar, calidad visible y descarte de posiciones obsoletas.
  - Funciona con la pantalla apagada (servicio en primer plano). Exporta GPX y CSV.
- **Modos de conexión:**
  - Teléfono directo.
  - Reloj directo.
  - Companion: el reloj manda y el teléfono mantiene BLE y GPS.
  - Traspaso entre dispositivos sin detener la grabación.
- **Wear OS:** interfaz OLED, botón REC grande, hápticos, corona giratoria, Tile, complicación, Ongoing Activity y modo ambiente.
- **Diagnóstico:** registro hex, eventos GATT, MTU, suscripciones, frecuencia GPS, latencias, exportación y consola de desarrollo.
- **Simulación:** solo si el usuario la elige, con una franja **SIMULACIÓN** permanente.

## Arquitectura

Se usa el **control directo BE80** (Android como central), con órdenes explícitas y estado
consultable. La **emulación del GPS Remote (CE80)** queda como alternativa y para el encendido.
La justificación y las fuentes están en [docs/PROTOCOL.md](docs/PROTOCOL.md).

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

Requisitos: JDK 17 y Android SDK 36 (Android Studio Narwhal o posterior).

```
./gradlew test               # 38 pruebas JVM (protocolo, dominio, sincronización, exportación)
./gradlew assembleDebug      # app-mobile y app-wear (debug)
./gradlew assembleRelease    # APK reducidos con R8 (~3–4 MB)
```

| APK | Ruta |
|---|---|
| Teléfono | `app-mobile/build/outputs/apk/{debug,release}/` |
| Reloj | `app-wear/build/outputs/apk/{debug,release}/` |

Ambas apps comparten `applicationId = dev.i360remote`, requisito de la Data Layer de Wear OS.
Instala el APK del reloj con `adb -s <reloj> install app-wear-release.apk`.

## Primer uso

1. Concede los permisos: Bluetooth cercano, ubicación precisa y notificaciones. **No** se pide ubicación en segundo plano.
2. Ve a *Dispositivos → Buscar* con la cámara encendida, añade la `X3 XXXXXX` y pulsa *Conectar*.
3. En la pestaña *Cámara*, espera la calidad GPS *Buena* y pulsa **REC**.

## Documentación

- [PROTOCOL.md](docs/PROTOCOL.md): protocolo, fuentes y elección de arquitectura.
- [COMPATIBILITY.md](docs/COMPATIBILITY.md): qué está verificado y dónde.
- [VALIDATION.md](docs/VALIDATION.md): protocolo de validación física en 10 pasos.
- [DEBUGGING.md](docs/DEBUGGING.md): depuración BLE.
- [LIMITATIONS.md](docs/LIMITATIONS.md): limitaciones conocidas.
