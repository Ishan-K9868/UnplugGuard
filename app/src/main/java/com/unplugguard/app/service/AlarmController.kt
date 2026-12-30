package com.unplugguard.app.service

import android.content.Context
import android.database.ContentObserver
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

class AlarmController(private val context: Context) {

    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val powerManager = context.getSystemService(PowerManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mainHandler = Handler(Looper.getMainLooper())

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaPlayer: MediaPlayer? = null
    private var audioTrack: AudioTrack? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var strobeJob: Job? = null
    private var savedAlarmVolume: Int? = null
    private var volumeObserver: ContentObserver? = null
    private var torchCameraId: String? = null
    private var isRunning = false

    val isActive: Boolean
        get() = isRunning

    var onAlarmVolumeSaved: ((Int?) -> Unit)? = null

    private val alarmAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(settings: GuardSettings, initialSavedVolume: Int? = null) {
        if (isRunning) return
        isRunning = true

        acquireWakeLock()
        lockAlarmVolumeToMax(initialSavedVolume)
        registerVolumeObserver()
        requestAlarmAudioFocus()
        startAlarmAudio(settings.toneUri)

        if (settings.vibrate) {
            startVibration()
        }
        if (settings.strobe) {
            startTorchStrobe()
        }
    }

    fun stop() {
        if (!isRunning) return
        isRunning = false

        unregisterVolumeObserver()
        stopTorchStrobe()
        stopVibration()
        stopAudio()
        abandonAlarmAudioFocus()
        restoreAlarmVolume()
        releaseWakeLock()
    }

    fun restoreAlarmVolumeIfNeeded(savedVolume: Int) {
        if (isRunning || savedVolume < 0) return
        val manager = audioManager ?: return
        try {
            manager.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0)
        } catch (_: Exception) {
        }
    }

    fun enforceMaxAlarmVolume() {
        if (!isRunning) return
        val manager = audioManager ?: return
        try {
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val current = manager.getStreamVolume(AudioManager.STREAM_ALARM)
            if (current < max) {
                manager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
            }
        } catch (_: SecurityException) {
            // Some restricted profiles may deny volume adjustment; keep ringing anyway.
        } catch (_: Exception) {
        }
    }

    fun playGracePulse() {
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            vibrateWithAlarmUsage(v, VibrationEffect.createOneShot(180L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                wakeLock = powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "UnplugGuard:AlarmWakeLock"
                )?.apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire(30 * 60 * 1000L) // 30-minute safety cap
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        }
    }

    private fun lockAlarmVolumeToMax(initialSavedVolume: Int?) {
        val manager = audioManager ?: return
        try {
            if (savedAlarmVolume == null) {
                savedAlarmVolume = initialSavedVolume?.takeIf { it >= 0 }
                    ?: manager.getStreamVolume(AudioManager.STREAM_ALARM)
                onAlarmVolumeSaved?.invoke(savedAlarmVolume)
            }
            val max = manager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            manager.setStreamVolume(AudioManager.STREAM_ALARM, max, 0)
        } catch (_: Exception) {
        }
    }

    private fun restoreAlarmVolume() {
        val manager = audioManager ?: return
        val previous = savedAlarmVolume ?: return
        savedAlarmVolume = null
        try {
            manager.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
        } catch (_: Exception) {
        } finally {
            onAlarmVolumeSaved?.invoke(null)
        }
    }

    private fun registerVolumeObserver() {
        if (volumeObserver != null) return
        val observer = object : ContentObserver(mainHandler) {
            override fun onChange(selfChange: Boolean) {
                enforceMaxAlarmVolume()
            }
        }
        try {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer
            )
            volumeObserver = observer
        } catch (_: Exception) {
        }
    }

    private fun unregisterVolumeObserver() {
        val observer = volumeObserver ?: return
        volumeObserver = null
        try {
            context.contentResolver.unregisterContentObserver(observer)
        } catch (_: Exception) {
        }
    }

    private fun startAlarmAudio(tonePref: String) {
        if (tonePref == GuardPreferences.TONE_BUILTIN_SIREN) {
            startDualToneSiren()
            return
        }

        val resolvedUri: Uri? = if (tonePref.isNotBlank()) {
            Uri.parse(tonePref)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        }

        if (resolvedUri == null) {
            startDualToneSiren()
            return
        }

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAudioAttributes)
                setDataSource(context, resolvedUri)
                isLooping = true
                setVolume(1.0f, 1.0f)
                setOnErrorListener { _, _, _ ->
                    if (isRunning) {
                        stopMediaPlayer()
                        startDualToneSiren()
                    }
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player
        } catch (_: Exception) {
            stopMediaPlayer()
            startDualToneSiren()
        }
    }

    /**
     * Programmatic dual-tone siren fallback using AudioTrack with zero external audio assets.
     */
    private fun startDualToneSiren() {
        stopAudioTrack()
        val sampleRate = 44100
        val durationSec = 1.0
        val numSamples = (sampleRate * durationSec).toInt()
        val pcm = ShortArray(numSamples)
        val half = numSamples / 2

        var phase = 0.0
        val fadeSamples = 64
        for (i in 0 until numSamples) {
            // Alternating crisp high-visibility anti-theft dual tone (960 Hz <-> 1480 Hz)
            val freq = if (i < half) {
                val t = i.toDouble() / half
                920.0 + 180.0 * t
            } else {
                val t = (i - half).toDouble() / (numSamples - half)
                1480.0 - 140.0 * t
            }
            phase += 2.0 * PI * freq / sampleRate
            // Blend fundamental with slight 3rd harmonic for extra piercing audibility
            val raw = 0.78 * sin(phase) + 0.22 * sin(3.0 * phase)
            val env = when {
                i < fadeSamples -> i.toDouble() / fadeSamples
                i >= numSamples - fadeSamples -> (numSamples - 1 - i).toDouble() / fadeSamples
                else -> 1.0
            }
            pcm[i] = (raw * env * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        try {
            val bufferBytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(alarmAudioAttributes)
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bufferBytes)
                .build()

            track.write(pcm, 0, pcm.size)
            track.setLoopPoints(0, pcm.size, -1)
            track.setVolume(AudioTrack.getMaxVolume())
            track.play()
            audioTrack = track
        } catch (_: Exception) {
        }
    }

    private fun requestAlarmAudioFocus() {
        val manager = audioManager ?: return
        try {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(alarmAudioAttributes)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener {}
                .build()
            manager.requestAudioFocus(req)
            audioFocusRequest = req
        } catch (_: Exception) {
        }
    }

    private fun abandonAlarmAudioFocus() {
        val req = audioFocusRequest ?: return
        audioFocusRequest = null
        try {
            audioManager?.abandonAudioFocusRequest(req)
        } catch (_: Exception) {
        }
    }

    private fun vibrateWithAlarmUsage(v: Vibrator, effect: VibrationEffect) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            v.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            v.vibrate(effect, alarmAudioAttributes)
        }
    }

    private fun stopAudio() {
        stopMediaPlayer()
        stopAudioTrack()
    }

    private fun stopMediaPlayer() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        try {
            if (player.isPlaying) player.stop()
        } catch (_: Exception) {
        }
        try {
            player.release()
        } catch (_: Exception) {
        }
    }

    private fun stopAudioTrack() {
        val track = audioTrack ?: return
        audioTrack = null
        try {
            track.pause()
            track.flush()
            track.stop()
        } catch (_: Exception) {
        }
        try {
            track.release()
        } catch (_: Exception) {
        }
    }

    private fun startVibration() {
        val v = vibrator ?: return
        try {
            if (!v.hasVibrator()) return
            val pattern = longArrayOf(0L, 500L, 150L, 500L, 150L)
            vibrateWithAlarmUsage(v, VibrationEffect.createWaveform(pattern, 0))
        } catch (_: Exception) {
        }
    }

    private fun stopVibration() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
    }

    private fun startTorchStrobe() {
        val camId = findFlashCameraId() ?: return
        torchCameraId = camId
        strobeJob?.cancel()
        strobeJob = scope.launch {
            var on = false
            while (isActive && isRunning) {
                on = !on
                setTorchSafely(camId, on)
                delay(180L)
            }
            setTorchSafely(camId, false)
        }
    }

    private fun stopTorchStrobe() {
        strobeJob?.cancel()
        strobeJob = null
        torchCameraId?.let { setTorchSafely(it, false) }
        torchCameraId = null
    }

    private fun findFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return try {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun setTorchSafely(cameraId: String, enabled: Boolean) {
        try {
            cameraManager?.setTorchMode(cameraId, enabled)
        } catch (_: Exception) {
            // Gracefully ignore devices without torch or camera temporarily in use.
        }
    }
}
