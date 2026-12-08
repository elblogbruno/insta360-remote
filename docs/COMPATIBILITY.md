# Matriz de compatibilidad (Insta360 X3)

Leyenda:

- **X3**: verificado sobre una X3 real por una fuente pública.
- **Otro**: verificado en otro modelo (ONE RS, One R, X4 o X5); hay que validarlo en la X3.
- **Deducido**: requiere validación física.
- **No**: no soportado por ese canal.

**Esta app no se ha probado todavía sobre una X3 física.** Las pruebas automáticas usan capturas
reales de las fuentes y una cámara simulada; ninguna fila se marca como verificada por eso. La misma
matriz aparece en la pestaña *Dispositivos* (`X3FeatureMatrix`).

| Función | Directo (BE80) | Mando (CE80) | Notas / fuente |
|---|---|---|---|
| Iniciar/detener grabación | Otro | X3 | BE80 START/STOP (ONE RS, X5). En CE80 es un *toggle* del disparador (ESP32 sobre X3) |
| Foto | Otro | X3 | TAKE_PICTURE (One R/X5) |
| Cambiar modo | Deducido | X3 | En la X3, SET_OPTIONS 40/41 no cambia el modo; la app aplica el modo en la orden de captura (modelo Garmin X3). En CE80, el botón de modo es cíclico |
| 360° / lente única | **No (X3: 500)** | No | SET_ACTIVE_SENSOR funciona en X5; la X3 lo rechaza |
| Resolución y FPS | X3 (relectura) | No | PhotographyOptions 31: la X3 acepta el valor y lo devuelve al releerlo |
| Temporizador | Otro | No | PhotographyOptions 26 |
| Batería | Otro | Deducido | GET_OPTIONS 11 |
| Almacenamiento | Otro | No | GET_OPTIONS 20 |
| Modo actual | Otro | Deducido | GET_OPTIONS 40/41, notificación 0x2053 |
| Estado real de grabación | Otro | Deducido | GET_CURRENT_CAPTURE_STATUS / 0x2010; en CE80 se usa el texto 0x10 |
| Apagar | Otro | X3 | SET_SHUTDOWN 219; en CE80, power mantenido |
| Encender (Wake-on-BLE) | X3 | X3 | Baliza ORBIT |
| GPS en el vídeo | Otro | Otro | UPLOAD_GPS (One R vía Garmin, X5); NMEA 0x83 (X4) |
| Sincronizar hora | Otro | No | SET_OPTIONS hora y zona |

## Dispositivos Android

| Requisito | Directo | Mando emulado | Companion |
|---|---|---|---|
| BLE central | Sí | — | El teléfono |
| Modo periférico (`BluetoothLeAdvertiser`) | Solo para encender | **Obligatorio** | El teléfono |
| Android / Wear OS | 11+ (minSdk 30) | 11+ | Wear OS 3+ con la app en el teléfono |

La pestaña *Dispositivos* y los ajustes del reloj muestran si el equipo admite modo periférico.
