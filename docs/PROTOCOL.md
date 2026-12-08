# Protocolo BLE de la Insta360 X3 (tal como lo implementa esta app)

Nada de este documento es invención: cada dato indica su fuente. **Ninguna fuente pública
documenta el protocolo completo sobre una X3 real**; donde la fuente es otro modelo, se indica y
queda pendiente la validación física ([VALIDATION.md](VALIDATION.md)).

## Fuentes

| Id | Fuente | Modelo probado | Aporta |
|----|--------|----------------|--------|
| S1 | [samhaa/insta360-ble-api](https://github.com/samhaa/insta360-ble-api) | ONE RS | Tramas BE80, códigos de mensaje, keepalive, SYNC, opciones |
| S2 | [arsfabula/Insta360-Remote-CIQ](https://github.com/arsfabula/Insta360-Remote-CIQ) (app Garmin + `x5-protocol.md`) | One R/X3 (legado), X5 | `UPLOAD_GPS`, foto con GPS, `SET_PHOTOGRAPHY_OPTIONS`, notificaciones, estados de captura |
| S3 | [pchwalek/insta360_ble_esp32](https://github.com/pchwalek/insta360_ble_esp32) | **X3** | Emulación del GPS Remote (CE80, D0FF), botones, apagado, baliza de encendido |
| S4 | [TheAngryRaven/insta360-ble-gps-spec](https://github.com/TheAngryRaven/insta360-ble-gps-spec) | X4 | GPS del mando: tramas 0x83 con NMEA RMC, pantalla 0x10 |
| S5 | [xaionaro-go/insta360ctl](https://github.com/xaionaro-go/insta360ctl), [soul667/insta360-x5-toolkit](https://github.com/soul667/insta360-x5-toolkit), [iliakonnov/insta360-nas](https://github.com/iliakonnov/insta360-nas) | varios | Descriptores protobuf (enums de opciones, resoluciones, submodos) |
| S6 | [Insta360Develop/Android-SDK](https://github.com/Insta360Develop/Android-SDK) | — | Confirma la existencia del canal BLE; el SDK oficial requiere licencia y no se usa |

Las 20 pruebas de `ProtocolCodecTest` comparan byte a byte con capturas de estas fuentes.

## Arquitectura elegida

| | A — Emular GPS Remote (CE80) | B — Control directo (BE80) |
|---|---|---|
| Rol del Android | Periférico / servidor GATT | Central / cliente GATT |
| Iniciar/detener | Solo *toggle* del disparador | Órdenes explícitas `START`/`STOP` |
| Estado real | Inferido del texto de pantalla (0x10) | Consulta `GET_CURRENT_CAPTURE_STATUS` y notificaciones |
| Ajustes | No | Sí |
| GPS | NMEA a ~10 Hz (S4, X4) | `UPLOAD_GPS` (S2) |
| Requisitos | Modo periférico (no todos los relojes), emparejar en el menú de la cámara | Ninguno especial |

**Decisión:** B es el camino principal (órdenes explícitas, estado consultable, funciona en cualquier
teléfono o reloj). A queda como alternativa de GPS/mando y para el encendido Wake-on-BLE.

## B — Servicio directo BE80

- Servicio `0000be80-0000-1000-8000-00805f9b34fb`; escritura `BE81`, notificación `BE82` (S1, S2).
- Trama: `[u32 LE longitud total, incluidos los 4 bytes][payload]`. Se trocea a MTU-3 sin intercalar tramas.
- Payloads (S1):
  - `04` MENSAJE: `04 00 00 | código u16 LE | 02 | seq u24 LE | flags (0x80 petición) | 00 00 | protobuf`
  - `05 00 00` KEEPALIVE, cada 2 s.
  - `06 00 00` + `syNceNdinS` SYNC.
- Respuesta: mismo `seq`; el campo código lleva el estado (200 OK, 400, 500, 501). Error = `{1: código, 2: mensaje}`.
- Notificaciones de la cámara: código ≥ 0x2000.

### Mensajes usados

| Código | Nombre | Cuerpo | Fuente |
|---|---|---|---|
| 3 | TAKE_PICTURE | vacío, o `extra_metadata` con GPS; X4/X5 `20 03 30 03` | S2 |
| 4 | START_CAPTURE | `08 01` | S1, S2 |
| 5 | STOP_CAPTURE | vacío | S1, S2 |
| 7 | SET_OPTIONS | submodo vídeo `08 29 12 03 c8 02 n`, foto `08 28 12 03 c0 02 n`; hora local/zona (12/13) | S2, S1 |
| 8 | GET_OPTIONS | tipos sin empaquetar: 11 batería, 20 almacenamiento, 30 fw, 15 serie, 48 tipo, 40/41 submodos | S1, S2 |
| 9 / 10 | SET/GET_PHOTOGRAPHY_OPTIONS | p. ej. `0a 01 1f 12 03 f8 01 <res> 18 07` (resolución); 26 temporizador | S2 |
| 15 | GET_CURRENT_CAPTURE_STATUS | vacío | S1, S2 |
| 22 / 23 | START/STOP_TIMELAPSE | `{1: 1 vídeo / 2 intervalo / 5 starlapse}` | S2 |
| 39 | CHECK_AUTHORIZATION | `{1: id, 2: 2}` | S2 |
| 53 | UPLOAD_GPS | `{1: bytes}` con la estructura de abajo | S2 |
| 65 / 66 | SET/GET_ACTIVE_SENSOR | `{1: 1 frontal / 2 trasera / 3 ambas}` | S2 |
| 219 | SET_SHUTDOWN | vacío | S2 |

Notificaciones: 0x2003 batería, 0x2006 almacenamiento, 0x2009 captura detenida, 0x2010 estado
de captura, 0x2011 autorización, 0x2040 ventana de grabación, 0x2053 cambio de submodo.
Estados de captura que significan "grabando": 1, 2, 3, 7, 9, 12, 13, 17–24 (S2).

Resolución de vídeo 360 en la X3 (enum VideoResolution, S2/S5): 5.7K30=10, 5.7K25=19,
5.7K24=20, 4K50=12, 4K30=0, 4K25=98, 4K24=97, 3K100=13.

### GPS: UPLOAD_GPS (S2, función `sendPosition` de la app Garmin)

Estructura de 53 bytes, little-endian:

```
int64  segundos epoch UTC
uint16 milisegundos            (interpretación probable)
char   'A'
double |latitud|   char 'N'/'S'
double |longitud|  char 'E'/'W'
double velocidad m/s
double rumbo grados
double altitud m
```

Se envuelve en `UploadGps{1: bytes}` y en un mensaje 53. La trama completa mide 0x47 bytes.
Es *fire-and-forget*: no se espera respuesta para no frenar el flujo.

Foto con posición: `extra_metadata` campo 2 = `{11: 24 bytes lat/lon/alt}` más el relleno
literal de S2 `6a 02 30 01 9a 01 00 aa 01 00 ba 01 00 d2 01 00 e2 02 00`.

### Handshake de la app

SYNC → KEEPALIVE → `GET_CURRENT_CAPTURE_STATUS` (si no hay respuesta, la conexión falla) →
`SET_OPTIONS` con la hora (opcional) → `CHECK_AUTHORIZATION` (opcional) → lectura de batería,
almacenamiento, modo y resolución.

Sin autorización la cámara puede no enviar notificaciones. Por eso la app consulta el estado de
captura cada 2 s y la batería y el almacenamiento cada 30 s.

## A — GPS Remote emulado (CE80)

- Servicio `0000ce80-…`: CE81 (la cámara escribe), CE82 (notificamos), CE83 (lectura `01 02`) (S3).
- Servicio secundario `0000d0ff-3c17-d293-8e48-14fe2e4da212`: ffd1..ffd5, ffd8, fff1, fff2, ffe0.
  ffd3 = `01 90 1e 30`, ffd4 = `01 20 00 18` (S3, sobre X3).
- Botón: `FC EF FE 86 SN 03 01 BTN ESTADO`.
  - BTN: 2 disparador, 1 modo, 0 encendido.
  - ESTADO: 0 clic, 3 mantenido.
  - SN avanza +2 por evento y se reinicia al suscribirse (S3).
- Apagar: power mantenido, repetido cada ~20 ms durante ~2 s (S3).
- GPS: `FC EF FE 83 00 LEN` + `,26.7,\x07,` + NMEA RMC.
  - Rarezas reproducidas tal cual: longitud con signo, siempre 'E', 'V' final.
  - Sin fix se envía una RMC con estado V y campos vacíos (latido, nunca una posición inventada) (S4, X4).
- La cámara escribe en CE81 `FE EF FE tipo b4 len payload`:
  - 0x07 = número de serie.
  - 0x10 = texto de pantalla. `.HH:MM:SS` indica que graba; un modo o `13h09m` indica reposo (S3/S4).

## Wake-on-BLE (S3 sobre X3)

Anuncio legacy conectable a ~100 ms con datos de fabricante Apple 0x004C:

```
02 15 09 'O' 'R' 'B' 'I' 'T' 09 FF 0F 00 <6 caracteres del sufijo de serie> 00 00 00 00 E4 01
```

El sufijo son los 6 últimos caracteres del nombre BLE ("X3 XXXXXX"). La cámara debe tener
activado el encendido por Bluetooth.

## Observado en una X3 real (2026-12-08)

Primeras pruebas con hardware, en control directo BE80:

| Petición | Respuesta de la X3 | Consecuencia |
|---|---|---|
| Handshake, `GET_CURRENT_CAPTURE_STATUS`, `GET_OPTIONS` (batería, almacenamiento) | 200 | Funciona |
| `SET_OPTIONS` 40/41 (submodo) | 200, y la relectura devuelve el valor | **No cambia el modo activo**: solo guarda el valor |
| `SET_PHOTOGRAPHY_OPTIONS` resolución (función 7) | 200, y la relectura devuelve el valor | Funciona |
| `SET_ACTIVE_SENSOR` (65) | 500 «msg execute err.» | Cambio de lente no disponible por BLE |
| `GET/SET_SYNC_CAPTURE_MODE` (55/54) | 400 «unknown msg code.» | No existen en la X3 |
| `GET_SUBMODE_OPTIONS` (43) | 500 | Existe, pero su mensaje no tiene definición pública |
| Toma de foto | La cámara deja de responder durante el procesado | La app ya no cuenta esos *timeouts* como enlace caído |

Por eso, en la X3 los modos siguen el modelo de la app Garmin (columna X3/X2/ONE X): la app elige
el modo y lo aplica en la orden de captura.

- **Vídeo HDR:** `SET_PHOTOGRAPHY_OPTIONS` con resolución 21 y función 7, y después `START_CAPTURE{1: 3}` / `STOP_CAPTURE{2: 3}`.
- **Bullet Time:** resolución 13 y función 4, y después `START_CAPTURE{1: 2}` / `STOP_CAPTURE{2: 2}`.
- **Timelapse:** resolución 10 y función 2, y después `START_TIMELAPSE{1: 1}`.
- **Foto HDR:** `TAKE_PICTURE{1: AEB, 3: 27 00 4e}`.
- **Foto de noche:** `TAKE_PICTURE{1: AEB_NIGHT}`.

Pendiente de comprobar en la X3: que estas capturas salgan realmente en el modo pedido.
