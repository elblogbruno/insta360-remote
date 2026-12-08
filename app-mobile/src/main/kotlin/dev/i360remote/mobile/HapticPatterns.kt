package dev.i360remote.mobile

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Differentiated tactile vibration patterns so riders/hikers know camera state
 * without looking at the screen (REC start vs REC stop vs unexpected disconnect).
 */
object HapticPatterns {
    private fun vibrator(context: Context): Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }

    /** 1 firm pulse: recording confirmed by camera. */
    fun recStarted(context: Context) {
        val v = vibrator(context) ?: return
        v.vibrate(VibrationEffect.createOneShot(120L, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    /** 2 short pulses: recording stopped. */
    fun recStopped(context: Context) {
        val v = vibrator(context) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 55L, 70L, 55L), -1))
    }

    /** 3 rapid alert pulses: unexpected BLE disconnect / error. */
    fun disconnectAlert(context: Context) {
        val v = vibrator(context) ?: return
        v.vibrate(VibrationEffect.createWaveform(longArrayOf(0L, 45L, 45L, 45L, 45L, 110L), -1))
    }
}
