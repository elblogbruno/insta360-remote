# Guía de depuración BLE

## En la app

En la pestaña **Diagnóstico** del teléfono:

- **Registro:** tramas TX/RX en hex, eventos GATT, transiciones y errores, con filtros por tipo. *Exportar* comparte un `.txt`.
- **Métricas:** MTU, suscripciones (BE82/CE82), posiciones GPS enviadas y fallidas, frecuencia real y latencia por comando.
- **Consola de desarrollo (solo control directo):** `<código decimal> [cuerpo protobuf en hex]`.
  - `15` → estado de captura.
  - `8 08 0b` → GET_OPTIONS batería.
  - `66` → lente activa.
  - Muestra status, seq y cuerpo de la respuesta. No envía nada que no escribas.
- *Ajustes → Registrar paquetes GPS* añade cada UPLOAD_GPS al registro. Viene desactivado para no llenar el búfer.

## Captura a nivel de sistema

1. Opciones de desarrollador → **Habilitar registro HCI de Bluetooth** y reinicia el Bluetooth.
2. Reproduce el problema.
3. Ejecuta `adb bugreport bug.zip` y abre `FS/data/misc/bluetooth/logs/btsnoop_hci.log` con Wireshark. Filtros útiles:
   - `btatt.handle` y `btatt.value` para ver escrituras en BE81 y notificaciones en BE82;
   - `btle.advertising_address` para la baliza de encendido.
4. Logcat: `adb logcat -s BluetoothGatt BtGatt.GattService`.

## Problemas típicos

| Síntoma | Causa probable | Qué mirar |
|---|---|---|
| `status 133` al conectar | Caché GATT o cámara ocupada por otra app | Cierra la app oficial de Insta360; apaga y enciende el Bluetooth |
| Conecta pero "sin respuesta" al estado de captura | La cámara no atiende BE80 todavía, o falta autorización | Registro: ¿llegan keepalives `05 00 00` de la cámara? |
| Sin notificaciones push | No se aceptó CHECK_AUTHORIZATION | La app sigue funcionando por sondeo cada 2 s |
| Estado de grabación "desconocido" | La respuesta de estado no se pudo interpretar | Copia el hex de la respuesta 15 y compáralo con `CameraResponseDecoder` |
| INSV sin GPS | Posiciones no enviadas o rechazadas | *GPS enviados* > 0 y *fallidos* = 0; prueba con 1 Hz |
| El mando emulado no se conecta | El equipo no anuncia, o la cámara no lo tiene emparejado | *Modo periférico = Sí*; vuelve a emparejar desde el menú de la cámara |
| Desconexiones con la pantalla apagada | Optimización de batería del fabricante | Excluye la app de la optimización de batería |
