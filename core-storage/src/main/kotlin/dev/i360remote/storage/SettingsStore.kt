package dev.i360remote.storage

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.i360remote.domain.CameraTarget
import dev.i360remote.domain.ConnectionMode
import dev.i360remote.domain.TransportKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

data class Settings(
    val connectionMode: ConnectionMode,
    /** DIRECT_BLE, GPS_REMOTE o SIMULATED (este último solo si el usuario lo elige). */
    val transport: TransportKind = TransportKind.DIRECT_BLE,
    val lastCamera: CameraTarget? = null,
    val knownCameras: List<CameraTarget> = emptyList(),
    val autoReconnect: Boolean = true,
    val gpsIntervalMs: Long = 1_000,
    val vibration: Boolean = true,
    val powerSave: Boolean = false,
    val syncCameraTime: Boolean = true,
    val requestAuthorization: Boolean = true,
    val authorizationId: String = "",
    val logGpsPackets: Boolean = false,
    val recordAudio: Boolean = false,
    val preferredMicId: Int? = null,
)

private val Context.dataStore by preferencesDataStore("settings")

class SettingsStore(private val context: Context, private val defaultMode: ConnectionMode) {
    private object K {
        val mode = stringPreferencesKey("mode")
        val transport = stringPreferencesKey("transport")
        val last = stringPreferencesKey("last_camera")
        val known = stringSetPreferencesKey("known_cameras")
        val autoReconnect = booleanPreferencesKey("auto_reconnect")
        val gpsInterval = longPreferencesKey("gps_interval")
        val vibration = booleanPreferencesKey("vibration")
        val powerSave = booleanPreferencesKey("power_save")
        val syncTime = booleanPreferencesKey("sync_time")
        val auth = booleanPreferencesKey("request_auth")
        val authId = stringPreferencesKey("auth_id")
        val logGps = booleanPreferencesKey("log_gps")
        val recordAudio = booleanPreferencesKey("record_audio")
        val preferredMicId = intPreferencesKey("preferred_mic_id")
    }

    private fun encode(t: CameraTarget) = "${t.address}|${t.name}"
    private fun decode(s: String) = s.split('|', limit = 2).takeIf { it.size == 2 }?.let { CameraTarget(it[0], it[1]) }

    val settings: Flow<Settings> = context.dataStore.data.map { p -> read(p) }

    private fun read(p: Preferences) = Settings(
        connectionMode = p[K.mode]?.let { runCatching { ConnectionMode.valueOf(it) }.getOrNull() } ?: defaultMode,
        transport = p[K.transport]?.let { runCatching { TransportKind.valueOf(it) }.getOrNull() } ?: TransportKind.DIRECT_BLE,
        lastCamera = p[K.last]?.let(::decode),
        knownCameras = p[K.known].orEmpty().mapNotNull(::decode).sortedBy { it.name },
        autoReconnect = p[K.autoReconnect] ?: true,
        gpsIntervalMs = p[K.gpsInterval] ?: 1_000,
        vibration = p[K.vibration] ?: true,
        powerSave = p[K.powerSave] ?: false,
        syncCameraTime = p[K.syncTime] ?: true,
        requestAuthorization = p[K.auth] ?: true,
        authorizationId = p[K.authId] ?: "",
        logGpsPackets = p[K.logGps] ?: false,
        recordAudio = p[K.recordAudio] ?: false,
        preferredMicId = p[K.preferredMicId],
    )

    suspend fun current(): Settings = settings.first()

    /** Identificador estable para CHECK_AUTHORIZATION: la cámara solo pregunta una vez. */
    suspend fun authorizationId(): String {
        current().authorizationId.takeIf { it.isNotEmpty() }?.let { return it }
        val id = "i360remote-" + UUID.randomUUID().toString().take(8)
        context.dataStore.edit { it[K.authId] = id }
        return id
    }

    suspend fun rememberCamera(t: CameraTarget) = context.dataStore.edit {
        it[K.known] = (it[K.known].orEmpty().filterNot { s -> s.startsWith(t.address + "|") } + encode(t)).toSet()
        it[K.last] = encode(t)
    }

    suspend fun forgetCamera(t: CameraTarget) = context.dataStore.edit {
        it[K.known] = it[K.known].orEmpty().filterNot { s -> s.startsWith(t.address + "|") }.toSet()
        if (it[K.last]?.startsWith(t.address + "|") == true) it.remove(K.last)
    }

    suspend fun update(transform: (Settings) -> Settings) = context.dataStore.edit { p ->
        val n = transform(read(p))
        p[K.mode] = n.connectionMode.name
        p[K.transport] = n.transport.name
        p[K.autoReconnect] = n.autoReconnect
        p[K.gpsInterval] = n.gpsIntervalMs
        p[K.vibration] = n.vibration
        p[K.powerSave] = n.powerSave
        p[K.syncTime] = n.syncCameraTime
        p[K.auth] = n.requestAuthorization
        p[K.logGps] = n.logGpsPackets
        p[K.recordAudio] = n.recordAudio
        if (n.preferredMicId != null) p[K.preferredMicId] = n.preferredMicId else p.remove(K.preferredMicId)
    }
}
