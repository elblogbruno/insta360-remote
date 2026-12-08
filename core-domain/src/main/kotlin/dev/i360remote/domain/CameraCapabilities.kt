package dev.i360remote.domain

/** Qué puede hacer un transporte concreto. La UI se adapta a esto en lugar de fingir funciones. */
data class CameraCapabilities(
    /** true = comandos start/stop explícitos; false = disparador tipo toggle (mando). */
    val explicitStartStop: Boolean,
    val statusQueries: Boolean,
    val settings: Boolean,
    val powerOff: Boolean,
    val wake: Boolean,
    val gpsStreaming: Boolean,
    /** El transporte debe emitir GPS continuamente (también sin grabar y sin fix). */
    val gpsContinuous: Boolean,
    /** Intervalo mínimo entre muestras GPS que tiene sentido enviar. */
    val gpsMinIntervalMs: Long,
)

enum class Verification(val label: String) {
    VERIFIED_X3("Verificado en X3 (fuente pública)"),
    VERIFIED_OTHER("Verificado en otro modelo — validar en X3"),
    INFERRED("Deducido — requiere validación física"),
    UNSUPPORTED("No soportado por el protocolo conocido"),
}

data class FeatureSupport(val feature: String, val direct: Verification, val remote: Verification, val note: String)

/**
 * Matriz de compatibilidad para la X3. Ninguna fila se marca como verificada por haberla probado
 * en simulación: solo cuenta la evidencia sobre hardware real documentada en docs/PROTOCOL.md.
 */
object X3FeatureMatrix {
    private val V3 = Verification.VERIFIED_X3
    private val VO = Verification.VERIFIED_OTHER
    private val IN = Verification.INFERRED
    private val NO = Verification.UNSUPPORTED

    val rows = listOf(
        FeatureSupport("Iniciar/detener grabación", VO, V3, "BE80: START/STOP_CAPTURE (ONE RS, X5). CE80: botón disparador (ESP32 sobre X3), toggle"),
        FeatureSupport("Capturar foto", VO, V3, "BE80: TAKE_PICTURE (One R/X5). CE80: disparador en modo foto"),
        FeatureSupport("Cambiar modo", IN, V3, "X3: SET_OPTIONS 40/41 no cambia el modo; la app lo aplica en la orden de captura (modelo Garmin). CE80: botón modo"),
        FeatureSupport("360° / lente única", NO, NO, "SET_ACTIVE_SENSOR: X3 responde 500 (probado)"),
        FeatureSupport("Resolución y FPS", V3, NO, "SET_PHOTOGRAPHY_OPTIONS 31: aceptado y releído en X3"),
        FeatureSupport("Temporizador de foto", VO, NO, "PhotographyOptions tipo 26 (X5)"),
        FeatureSupport("Batería", VO, IN, "GET_OPTIONS 11 (ONE RS, X5). CE80: cadena de pantalla del mando"),
        FeatureSupport("Almacenamiento", VO, NO, "GET_OPTIONS 20 (ONE RS, X5)"),
        FeatureSupport("Modo actual", VO, IN, "GET_OPTIONS 40/41 + notificación 0x2053 (X5)"),
        FeatureSupport("Estado real de grabación", VO, IN, "GET_CURRENT_CAPTURE_STATUS + 0x2010 (One R, X5). CE80: temporizador 0x10 (X4)"),
        FeatureSupport("Apagar", VO, V3, "BE80: SET_SHUTDOWN 219 (X5/X6). CE80: power mantenido (ESP32 sobre X3)"),
        FeatureSupport("Encender (Wake-on-BLE)", V3, V3, "Baliza iBeacon 'ORBIT' + sufijo de serie (ESP32 sobre X3, X5)"),
        FeatureSupport("GPS en el vídeo", VO, VO, "BE80: UPLOAD_GPS 0x35 (One R vía Garmin, X5 app oficial). CE80: NMEA RMC 0x83 (X4)"),
        FeatureSupport("Sincronizar hora", VO, NO, "SET_OPTIONS LOCAL_TIME/TIME_ZONE (ONE RS)"),
    )
}
