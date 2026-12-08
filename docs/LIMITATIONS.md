# Limitaciones conocidas

## Validación

- **Sin validación física todavía.** El protocolo directo (BE80) está verificado por terceros en ONE RS, One R y X5, no en la X3; ver [VALIDATION.md](VALIDATION.md). Las pruebas automáticas usan capturas reales y una cámara simulada, que no sustituyen al hardware.

## GPS

- `UPLOAD_GPS`: el campo de milisegundos se interpreta como ms de la hora UTC (probable, no confirmado). La altitud se envía con signo.
- Mando emulado:
  - La NMEA RMC no lleva altitud.
  - La frecuencia observada en el mando oficial es ~10 Hz (X4); la app envía a la frecuencia del GPS del dispositivo (1–5 Hz) y no inventa muestras intermedias. Falta comprobar si la X3 acepta 1 Hz.
- Las ubicaciones simuladas (*mock*) se descartan siempre.
- El GPS se usa solo en primer plano (servicio de tipo `location`); no se pide ubicación en segundo plano.

## Mando emulado (arquitectura A)

- Android no permite fijar los *flags* del anuncio: añade `02 01 06` donde el mando oficial anuncia `05`.
- Android tampoco permite fijar el nombre del anuncio sin cambiar el nombre del adaptador; la app no lo cambia.
- La dirección BLE aleatoria del teléfono puede cambiar, y la cámara podría exigir volver a emparejar.
- Muchos relojes y algunos teléfonos no admiten modo periférico; la app lo detecta y desactiva la opción.
- Iniciar y detener es un *toggle*. Si el estado es desconocido, la app no envía nada y avisa.

## Control directo (arquitectura B)

- Sin `CHECK_AUTHORIZATION` aceptada, la cámara puede no enviar notificaciones; la app sondea (2 s estado, 30 s batería) con un pequeño coste de batería.
- Los modos de vídeo HDR, Bullet Time, Loop y PureVideo dependen del firmware; si la cámara los rechaza, se informa *rechazado*.

## Companion y traspaso

- El traspaso de la sesión desconecta un dispositivo y conecta el otro (≈ 2–10 s sin control). La cámara sigue grabando.
- En modo Companion, el GPS lo aporta el teléfono.

## Otros

- Un solo dispositivo puede estar conectado a la cámara a la vez; cierra la app oficial de Insta360.
- Los APK *release* se firman con la clave de depuración para poder instalarlos; para publicar hay que usar una clave propia.
