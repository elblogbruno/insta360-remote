package dev.i360remote.domain

import dev.i360remote.domain.ConnectionState.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Máquina de estados explícita. Las transiciones no listadas se rechazan (y se registran),
 * de modo que un evento tardío (p. ej. un "READY" después de un "DISCONNECTED" pedido por el
 * usuario) no puede resucitar una sesión.
 */
class ConnectionStateMachine(
    initial: ConnectionState = DISCONNECTED,
    private val onRejected: (from: ConnectionState, to: ConnectionState) -> Unit = { _, _ -> },
) {
    private val _state = MutableStateFlow(initial)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    @Synchronized
    fun transition(to: ConnectionState): Boolean {
        val from = _state.value
        if (from == to) return true
        if (to !in ALLOWED.getValue(from)) {
            onRejected(from, to)
            return false
        }
        _state.value = to
        return true
    }

    companion object {
        val ALLOWED: Map<ConnectionState, Set<ConnectionState>> = mapOf(
            DISCONNECTED to setOf(ADVERTISING, DISCOVERING, CONNECTING, ERROR),
            ADVERTISING to setOf(CONNECTING, HANDSHAKING, DISCONNECTED, RECONNECTING, ERROR),
            DISCOVERING to setOf(CONNECTING, ADVERTISING, DISCONNECTED, RECONNECTING, ERROR),
            CONNECTING to setOf(HANDSHAKING, DISCONNECTED, RECONNECTING, ERROR),
            HANDSHAKING to setOf(READY, RECORDING, DISCONNECTED, RECONNECTING, ERROR),
            READY to setOf(RECORDING, DISCONNECTED, RECONNECTING, ERROR),
            RECORDING to setOf(READY, DISCONNECTED, RECONNECTING, ERROR),
            RECONNECTING to setOf(ADVERTISING, DISCOVERING, CONNECTING, HANDSHAKING, DISCONNECTED, ERROR),
            ERROR to setOf(DISCONNECTED, RECONNECTING, ADVERTISING, DISCOVERING, CONNECTING),
        )
    }
}
