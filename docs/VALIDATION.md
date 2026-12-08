# Protocolo de validación física (X3 real)

Hay que hacerlo antes de dar cualquier función por verificada. En cada paso, exporta el registro
desde *Diagnóstico → Exportar* y anota el resultado en [COMPATIBILITY.md](COMPATIBILITY.md).
**Material:** X3 con firmware actualizado y tarjeta con espacio, teléfono Android 11+, y opcionalmente un reloj Wear OS 3+.

1. **Descubrimiento.** Enciende la X3 y activa su Bluetooth. En *Dispositivos → Buscar* debe aparecer `X3 XXXXXX`. Añádela.
2. **Handshake BE80.** Pulsa Conectar con *Control directo*.
   - Esperado: estado *Lista*; en Diagnóstico aparecen MTU, `BE82=sí` y respuestas `status=200` a SYNC, estado de captura y GET_OPTIONS.
   - Si la cámara pregunta por la autorización, acéptala.
3. **Telemetría.** Comprueba que batería, almacenamiento, modo y resolución coinciden con la pantalla de la cámara. Cambia el modo en la cámara y verifica que la app lo refleja en ≤ 2 s.
4. **Grabar y detener.**
   - Pulsa REC. La cámara debe grabar, y la app solo pasa a *GRABANDO* cuando la cámara lo confirma.
   - Pulsa STOP. Repite 5 veces.
   - Inicia y detén también desde la propia cámara: la app debe seguir el estado real sin enviar nada.
5. **Sin reenvíos.** Durante una grabación, aleja el teléfono hasta perder el enlace.
   - Esperado: *Reconectando*; la cámara sigue grabando; al volver, *GRABANDO* otra vez y el cronómetro cuadra con la cámara.
   - El registro no debe contener ningún START/STOP no pulsado.
6. **GPS en el vídeo (prioritario).**
   - Al aire libre, espera la calidad GPS *Buena* y graba 3 min caminando.
   - En Diagnóstico, *GPS enviados* debe crecer a la frecuencia elegida y *fallidos* debe quedarse en 0.
   - Importa el INSV en Insta360 Studio: el panel de datos GPS / dashboard debe mostrar la ruta.
   - Compárala con el GPX exportado desde *Historial*.
7. **Pantalla apagada.** Repite el paso 6 con la pantalla del teléfono apagada todo el tiempo: la notificación persistente debe seguir y la ruta debe estar completa.
8. **Ajustes.** Cambia la resolución (5.7K30 → 4K30), la lente (360 → frontal) y el temporizador. Cada cambio se confirma con una relectura; si la cámara lo rechaza debe aparecer *rechazado*, nunca *OK*.
9. **Apagar y encender.**
   - *Apagar cámara* (con la cámara sin grabar).
   - Activa en la cámara el encendido por Bluetooth y pulsa *Encender (BLE)*: la cámara debe arrancar en ≤ 20 s.
10. **Mando emulado y reloj.**
    - (a) Con *Emular GPS Remote*, empareja el "mando" desde el menú Bluetooth de la cámara. Comprueba el disparador, el modo, la pantalla 0x10 y que el INSV contiene GPS.
    - (b) En el reloj: modo directo (REC/STOP, GPS del reloj) y modo Companion (el reloj manda y el teléfono conecta).
    - (c) Traspaso: con la cámara grabando, conecta desde el otro dispositivo; la grabación no debe detenerse.

Un paso cuenta como **verificado en X3** solo si se ha superado sobre hardware real y su registro está guardado.
