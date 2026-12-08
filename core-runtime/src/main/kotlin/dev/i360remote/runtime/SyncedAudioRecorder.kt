package dev.i360remote.runtime

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import dev.i360remote.domain.ConnectionDiagnostics
import dev.i360remote.domain.LogKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.ln

data class MicDevice(
    val id: Int,
    val label: String,
    val typeLabel: String,
    val isBluetooth: Boolean,
)

data class AudioRecorderState(
    val recording: Boolean = false,
    val monitoring: Boolean = false,
    val activeMicName: String? = null,
    val amplitude: Float = 0f,
    val lastFileName: String? = null,
    val error: String? = null,
)

/**
 * Graba audio AAC (48 kHz, 128 kbps, .m4a) sincronizado con las sesiones de grabación de la cámara,
 * permite elegir el micrófono de entrada y ofrece monitorización en vivo del nivel de entrada.
 */
class SyncedAudioRecorder(
    private val context: Context,
    private val scope: CoroutineScope,
    private val diagnostics: ConnectionDiagnostics,
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val audioDir = File(context.filesDir, "audio").apply { mkdirs() }

    private val _mics = MutableStateFlow<List<MicDevice>>(emptyList())
    val mics: StateFlow<List<MicDevice>> = _mics.asStateFlow()

    private val _state = MutableStateFlow(AudioRecorderState())
    val state: StateFlow<AudioRecorderState> = _state.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var meterJob: Job? = null
    private var monitorJob: Job? = null
    private var monitorWanted = false
    private var monitorMicId: Int? = null
    private var usedBtComm = false
    private var currentFile: File? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) = refreshMics()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) = refreshMics()
    }

    init {
        refreshMics()
        audioManager?.registerAudioDeviceCallback(deviceCallback, null)
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun refreshMics() {
        val raw = audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS).orEmpty()
        val filtered = raw.filter { it.type in SUPPORTED_INPUT_TYPES }
        val seen = mutableSetOf<Pair<Int, String>>()
        _mics.value = filtered.mapNotNull { info ->
            val typeLabel = typeLabelOf(info.type)
            val product = info.productName?.toString()?.trim().orEmpty()
            val label = when {
                info.type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Micrófono del teléfono"
                product.isNotEmpty() && !product.equals(Build.MODEL, ignoreCase = true) -> "$typeLabel · $product"
                else -> typeLabel
            }
            if (!seen.add(info.type to label)) return@mapNotNull null
            MicDevice(
                id = info.id,
                label = label,
                typeLabel = typeLabel,
                isBluetooth = info.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && info.type == AudioDeviceInfo.TYPE_BLE_HEADSET),
            )
        }
    }

    fun fileForSession(sessionId: Long): File? =
        File(audioDir, "sesion_${sessionId}.m4a").takeIf { it.exists() && it.length() > 0L }

    fun deleteForSession(sessionId: Long) {
        File(audioDir, "sesion_${sessionId}.m4a").delete()
    }

    /** Activa la lectura en vivo del nivel del micrófono seleccionado (sin grabar a disco). */
    @Synchronized
    fun startMonitor(preferredMicId: Int?) {
        monitorWanted = true
        monitorMicId = preferredMicId
        if (recorder != null) return // Mientras graba, el nivel lo da MediaRecorder.
        launchMonitorLocked(preferredMicId)
    }

    @Synchronized
    fun stopMonitor() {
        monitorWanted = false
        stopMonitorJobLocked()
        if (recorder == null) {
            _state.value = _state.value.copy(monitoring = false, amplitude = 0f)
        }
    }

    @SuppressLint("MissingPermission")
    private fun launchMonitorLocked(preferredMicId: Int?) {
        stopMonitorJobLocked()
        if (!hasPermission()) return

        val targetInfo = preferredMicId?.let { id ->
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull { it.id == id }
        }
        val micLabel = targetInfo?.let { info ->
            _mics.value.firstOrNull { it.id == info.id }?.label ?: typeLabelOf(info.type)
        } ?: "Automático"

        monitorJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16_000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(2048)

            var ar: AudioRecord? = null
            try {
                val source = if (targetInfo?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION
                } else {
                    MediaRecorder.AudioSource.MIC
                }
                ar = AudioRecord(source, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBuf)
                if (targetInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ar.preferredDevice = targetInfo
                }
                if (ar.state != AudioRecord.STATE_INITIALIZED) return@launch
                ar.startRecording()
                _state.value = _state.value.copy(monitoring = true, activeMicName = micLabel, error = null)

                val buf = ShortArray(1024)
                var smoothed = 0f
                while (isActive) {
                    val read = ar.read(buf, 0, buf.size)
                    if (read > 0) {
                        var peak = 0
                        for (i in 0 until read) {
                            val a = abs(buf[i].toInt())
                            if (a > peak) peak = a
                        }
                        val rawLevel = if (peak <= 80) 0f else (ln(1.0 + peak) / ln(32768.0)).toFloat().coerceIn(0f, 1f)
                        smoothed = smoothed * 0.45f + rawLevel * 0.55f
                        if (recorder == null) {
                            _state.value = _state.value.copy(monitoring = true, activeMicName = micLabel, amplitude = smoothed)
                        }
                    } else {
                        delay(40)
                    }
                }
            } catch (_: Exception) {
                // Si otro proceso ocupa el micrófono, fallar silenciosamente en el monitor.
            } finally {
                runCatching { ar?.stop() }
                runCatching { ar?.release() }
            }
        }
    }

    private fun stopMonitorJobLocked() {
        monitorJob?.cancel()
        monitorJob = null
    }

    @Synchronized
    fun start(sessionId: Long?, preferredMicId: Int?) {
        if (recorder != null) return
        stopMonitorJobLocked()
        if (!hasPermission()) {
            val msg = "Falta el permiso de micrófono (RECORD_AUDIO)"
            _state.value = AudioRecorderState(error = msg)
            diagnostics.log(LogKind.ERROR, "audio", msg)
            return
        }

        val targetInfo = preferredMicId?.let { id ->
            audioManager?.getDevices(AudioManager.GET_DEVICES_INPUTS)?.firstOrNull { it.id == id }
        }
        val micLabel = targetInfo?.let { info ->
            _mics.value.firstOrNull { it.id == info.id }?.label ?: typeLabelOf(info.type)
        } ?: "Automático"

        val outFile = File(audioDir, if (sessionId != null) "sesion_${sessionId}.m4a" else "rec_${System.currentTimeMillis()}.m4a")
        currentFile = outFile

        try {
            enableBluetoothRouteIfNeeded(targetInfo)
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            val source = if (targetInfo?.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO) {
                MediaRecorder.AudioSource.VOICE_COMMUNICATION
            } else {
                MediaRecorder.AudioSource.CAMCORDER
            }
            r.setAudioSource(source)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(48_000)
            r.setAudioEncodingBitRate(128_000)
            r.setOutputFile(outFile.absolutePath)
            if (targetInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                r.setPreferredDevice(targetInfo)
            }
            r.prepare()
            r.start()
            recorder = r
            _state.value = AudioRecorderState(recording = true, monitoring = false, activeMicName = micLabel, amplitude = 0f, lastFileName = outFile.name)
            diagnostics.log(LogKind.EVENT, "audio", "Grabando audio ($micLabel) -> ${outFile.name}")

            meterJob?.cancel()
            meterJob = scope.launch {
                while (isActive) {
                    val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
                    val level = if (amp <= 0) 0f else (ln(1.0 + amp) / ln(32768.0)).toFloat().coerceIn(0f, 1f)
                    _state.value = _state.value.copy(amplitude = level)
                    delay(100)
                }
            }
        } catch (e: Exception) {
            diagnostics.log(LogKind.ERROR, "audio", "Error al iniciar grabación de audio: ${e.message}")
            cleanupRecorder(deletePartial = true)
            _state.value = AudioRecorderState(error = e.message ?: "No se pudo iniciar el micrófono")
        }
    }

    @Synchronized
    fun stop() {
        if (recorder == null) return
        val saved = currentFile
        cleanupRecorder(deletePartial = false)
        val ok = saved != null && saved.exists() && saved.length() > 0L
        if (ok) diagnostics.log(LogKind.EVENT, "audio", "Audio guardado: ${saved!!.name} (${saved.length() / 1024} KB)")
        _state.value = AudioRecorderState(recording = false, lastFileName = if (ok) saved?.name else null)
        if (monitorWanted) launchMonitorLocked(monitorMicId)
    }

    private fun enableBluetoothRouteIfNeeded(target: AudioDeviceInfo?) {
        val am = audioManager ?: return
        if (target == null) return
        val isBt = target.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && target.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        if (!isBt) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val comm = am.availableCommunicationDevices.firstOrNull {
                it.type == target.type && (it.address == target.address || it.productName == target.productName)
            } ?: am.availableCommunicationDevices.firstOrNull { it.type == target.type }
            if (comm != null && am.setCommunicationDevice(comm)) {
                usedBtComm = true
            }
        } else {
            @Suppress("DEPRECATION")
            am.startBluetoothSco()
            usedBtComm = true
        }
    }

    private fun cleanupRecorder(deletePartial: Boolean) {
        meterJob?.cancel()
        meterJob = null
        val r = recorder
        recorder = null
        if (r != null) {
            runCatching { r.stop() }
            runCatching { r.reset() }
            runCatching { r.release() }
        }
        if (usedBtComm) {
            usedBtComm = false
            val am = audioManager
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) runCatching { am.clearCommunicationDevice() }
                else @Suppress("DEPRECATION") runCatching { am.stopBluetoothSco() }
            }
        }
        if (deletePartial) {
            currentFile?.delete()
        }
        currentFile = null
    }

    companion object {
        private val SUPPORTED_INPUT_TYPES = buildSet {
            add(AudioDeviceInfo.TYPE_BUILTIN_MIC)
            add(AudioDeviceInfo.TYPE_WIRED_HEADSET)
            add(AudioDeviceInfo.TYPE_USB_DEVICE)
            add(AudioDeviceInfo.TYPE_USB_HEADSET)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            add(AudioDeviceInfo.TYPE_LINE_ANALOG)
            add(AudioDeviceInfo.TYPE_LINE_DIGITAL)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        }

        private fun typeLabelOf(type: Int): String = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "Integrado"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Cable"
            AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET -> "USB"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
            AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Línea"
            else -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET) "BLE Audio" else "Micrófono"
        }
    }
}
