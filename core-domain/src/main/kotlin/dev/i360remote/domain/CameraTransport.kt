package dev.i360remote.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Estado del enlace físico/lógico que reporta cada transporte. */
enum class LinkState { IDLE, ADVERTISING, DISCOVERING, CONNECTING, HANDSHAKING, READY, LOST }

/**
 * Abstracción de "un camino hasta la cámara". Implementaciones: DirectBleTransport (BE80),
 * GpsRemoteTransport (CE80), CompanionTransport (reloj → teléfono) y MockCameraTransport.
 *
 * Contrato:
 *  - [telemetry] solo contiene lo que la cámara ha comunicado; nunca valores supuestos.
 *  - [execute] no reintenta: devuelve el resultado del primer y único envío.
 */
interface CameraTransport {
    val kind: TransportKind
    val capabilities: CameraCapabilities
    val link: StateFlow<LinkState>
    val telemetry: StateFlow<CameraTelemetry>

    /** Conecta y completa el handshake; retorna con [link] == READY o lanza excepción. */
    suspend fun connect(target: CameraTarget)

    /** Cierra el enlace sin enviar ningún comando a la cámara (no detiene grabaciones). */
    suspend fun disconnect()

    suspend fun execute(command: CameraCommand): CommandResult

    /** Envía una muestra GPS real. null = "sin fix" (latido para transportes que lo requieren). */
    suspend fun sendGps(fix: GpsFix?): Boolean

    /** Wake-on-BLE (baliza "ORBIT"). */
    suspend fun wake(target: CameraTarget): CommandResult =
        CommandResult.Unsupported("Este transporte no puede despertar la cámara")
}

/** Fuente de posiciones reales (GPS del teléfono o del reloj). */
interface GpsTelemetryProvider {
    val status: StateFlow<GpsStatus>
    val fixes: Flow<GpsFix>
    fun start(intervalMs: Long)
    fun stop()
}
