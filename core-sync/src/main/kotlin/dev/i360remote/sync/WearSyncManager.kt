package dev.i360remote.sync

import android.content.Context
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import dev.i360remote.domain.CameraCommand
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.CommandResult
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.LogKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Sincronización reloj ↔ teléfono por la Data Layer (MessageClient, sin Internet).
 *
 * Propiedad de la sesión Bluetooth: solo un dispositivo mantiene la conexión con la cámara. Para
 * traspasarla, el que la quiere envía OWNERSHIP_REQUEST; el dueño se desconecta SIN enviar STOP (la
 * cámara sigue grabando) y responde OWNERSHIP_RELEASED; entonces el solicitante conecta.
 */
class WearSyncManager(
    context: Context,
    private val scope: CoroutineScope,
    private val diagnostics: ConnectionDiagnostics,
) : MessageClient.OnMessageReceivedListener {
    private val messages = Wearable.getMessageClient(context)
    private val nodes = Wearable.getNodeClient(context)
    private val capabilities = Wearable.getCapabilityClient(context)

    private val _remoteState = MutableStateFlow<SyncState?>(null)
    /** Último estado recibido del teléfono (lado reloj). */
    val remoteState: StateFlow<SyncState?> = _remoteState.asStateFlow()

    private val _commands = MutableSharedFlow<Pair<String, Pair<Long, CameraCommand>>>(extraBufferCapacity = 16)
    /** Órdenes recibidas del reloj (lado teléfono): (nodo, (id, orden)). */
    val commands: SharedFlow<Pair<String, Pair<Long, CameraCommand>>> = _commands.asSharedFlow()

    private val _wakeRequests = MutableSharedFlow<Pair<String, Pair<Long, CameraTarget?>>>(extraBufferCapacity = 4)
    /** Peticiones de Wake-on-BLE recibidas del reloj (lado teléfono): (nodo, (id, cámara opcional)). */
    val wakeRequests: SharedFlow<Pair<String, Pair<Long, CameraTarget?>>> = _wakeRequests.asSharedFlow()

    private val _hello = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val hello: SharedFlow<String> = _hello.asSharedFlow()

    /** Lo invoca el dueño actual al recibir una petición de traspaso; debe desconectar y volver. */
    var onOwnershipRequested: (suspend () -> Unit)? = null

    private val pendingResults = ConcurrentHashMap<Long, CompletableDeferred<CommandResult>>()
    private var pendingRelease: CompletableDeferred<Unit>? = null
    private val ids = AtomicLong(System.currentTimeMillis())

    fun start() = messages.addListener(this)
    fun stop() = messages.removeListener(this)

    override fun onMessageReceived(e: MessageEvent) {
        when (e.path) {
            SyncPaths.STATE -> _remoteState.value = runCatching { SyncCodec.decodeState(e.data) }.getOrNull()
            SyncPaths.HELLO -> _hello.tryEmit(e.sourceNodeId)
            SyncPaths.COMMAND -> SyncCodec.decodeCommand(e.data)?.let { _commands.tryEmit(e.sourceNodeId to it) }
            SyncPaths.WAKE -> SyncCodec.decodeWake(e.data)?.let { _wakeRequests.tryEmit(e.sourceNodeId to it) }
            SyncPaths.RESULT -> SyncCodec.decodeResult(e.data)?.let { (id, r) -> pendingResults.remove(id)?.complete(r) }
            SyncPaths.OWNERSHIP_REQUEST -> scope.launch {
                diagnostics.log(LogKind.EVENT, "sync", "El otro dispositivo solicita la sesión Bluetooth")
                onOwnershipRequested?.invoke()
                send(e.sourceNodeId, SyncPaths.OWNERSHIP_RELEASED, ByteArray(0))
            }
            SyncPaths.OWNERSHIP_RELEASED -> pendingRelease?.complete(Unit)
        }
    }

    suspend fun connectedNodes(): List<String> = runCatching { nodes.connectedNodes.await().map { it.id } }.getOrDefault(emptyList())

    /** Nodo del teléfono con la app instalada (declarado como capability en app-mobile). */
    suspend fun phoneNode(): String? = runCatching {
        capabilities.getCapability(SyncPaths.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE).await().nodes.firstOrNull()?.id
    }.getOrNull()

    suspend fun send(node: String, path: String, data: ByteArray): Boolean = runCatching {
        messages.sendMessage(node, path, data).await(); true
    }.getOrElse {
        diagnostics.log(LogKind.ERROR, "sync", "Envío $path fallido: ${it.message}")
        false
    }

    suspend fun broadcast(path: String, data: ByteArray) = connectedNodes().forEach { send(it, path, data) }

    /** Lado reloj: envía una orden al teléfono y espera el resultado real de la cámara. */
    suspend fun sendCommand(node: String, c: CameraCommand, timeoutMs: Long = 20_000): CommandResult {
        val id = ids.incrementAndGet()
        val d = CompletableDeferred<CommandResult>().also { pendingResults[id] = it }
        if (!send(node, SyncPaths.COMMAND, SyncCodec.encodeCommand(id, c))) {
            pendingResults.remove(id)
            return CommandResult.Failed("El teléfono no está alcanzable")
        }
        return withTimeoutOrNull(timeoutMs) { d.await() }
            ?: CommandResult.Unconfirmed("El teléfono no respondió; consulta el estado antes de repetir").also { pendingResults.remove(id) }
    }

    /** Lado reloj: pide al teléfono que encienda la cámara por Wake-on-BLE y espera el resultado. */
    suspend fun sendWake(node: String, target: CameraTarget?, timeoutMs: Long = 30_000): CommandResult {
        val id = ids.incrementAndGet()
        val d = CompletableDeferred<CommandResult>().also { pendingResults[id] = it }
        if (!send(node, SyncPaths.WAKE, SyncCodec.encodeWake(id, target))) {
            pendingResults.remove(id)
            return CommandResult.Failed("El teléfono no está alcanzable")
        }
        return withTimeoutOrNull(timeoutMs) { d.await() }
            ?: CommandResult.Unconfirmed("El teléfono no respondió al encendido").also { pendingResults.remove(id) }
    }

    /** Pide al otro dispositivo que suelte la cámara. true si la ha soltado (o no había nadie). */
    suspend fun requestOwnership(timeoutMs: Long = 1_200): Boolean {
        val targets = connectedNodes()
        if (targets.isEmpty()) return true
        val d = CompletableDeferred<Unit>().also { pendingRelease = it }
        targets.forEach { send(it, SyncPaths.OWNERSHIP_REQUEST, ByteArray(0)) }
        return withTimeoutOrNull(timeoutMs) { d.await() } != null
    }
}
