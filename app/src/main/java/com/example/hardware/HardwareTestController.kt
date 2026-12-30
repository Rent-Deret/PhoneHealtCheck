package com.example.hardware

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class HardwareTestController(private val context: Context) {

    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager

    private fun findFlashCameraId(): String? {
        return try {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
    }

    fun setFlashlightEnabled(enabled: Boolean): Boolean {
        val camId = findFlashCameraId() ?: return false
        return try {
            cameraManager?.setTorchMode(camId, enabled)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun triggerVibration(durationMs: Long = 350L): Boolean {
        return try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return false

            if (!vibrator.hasVibrator()) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = VibrationEffect.createWaveform(
                    longArrayOf(0, 120, 80, durationMs),
                    intArrayOf(0, 180, 0, 255),
                    -1,
                )
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(durationMs)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun playTestTone(
        frequencyHz: Double = 440.0,
        durationMs: Int = 900,
        earpieceMode: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val sampleRate = 44100
            val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
            val samples = ShortArray(numSamples)
            val fadeSamples = (sampleRate * 0.03).toInt()
            for (i in 0 until numSamples) {
                val env = when {
                    i < fadeSamples -> i.toFloat() / fadeSamples
                    i > numSamples - fadeSamples -> (numSamples - i).toFloat() / fadeSamples
                    else -> 1f
                }
                samples[i] = (sin(2.0 * PI * frequencyHz * i / sampleRate) * Short.MAX_VALUE * 0.45 * env)
                    .toInt().toShort()
            }

            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val prevMode = audioManager?.mode
            if (earpieceMode && audioManager != null) {
                audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }

            val usage = if (earpieceMode) {
                AudioAttributes.USAGE_VOICE_COMMUNICATION
            } else {
                AudioAttributes.USAGE_MEDIA
            }
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(usage)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(samples.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(samples, 0, samples.size)
            track.play()
            kotlinx.coroutines.delay(durationMs.toLong() + 80L)
            track.stop()
            track.release()

            if (earpieceMode && audioManager != null && prevMode != null) {
                audioManager.mode = prevMode
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun observeMicrophoneLevelDb(): Flow<Float> = flow {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return@flow
        val buffer = ShortArray(minBuf)
        var recorder: AudioRecord? = null
        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return@flow
            recorder.startRecording()
            while (currentCoroutineContext().isActive) {
                val read = recorder.read(buffer, 0, buffer.size)
                if (read > 0) {
                    var sum = 0.0
                    for (i in 0 until read) {
                        val s = buffer[i].toDouble() / Short.MAX_VALUE
                        sum += s * s
                    }
                    val rms = sqrt(sum / read)
                    val db = if (rms > 1e-6) (20.0 * log10(rms) + 90.0).coerceIn(0.0, 96.0) else 0.0
                    emit(db.toFloat())
                }
                kotlinx.coroutines.delay(100)
            }
        } catch (_: Exception) {
            // Gracefully stop if mic unavailable or permission revoked
        } finally {
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }.flowOn(Dispatchers.IO)
}
