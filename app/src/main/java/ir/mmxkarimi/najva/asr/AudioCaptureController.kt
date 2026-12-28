package ir.mmxkarimi.najva.asr

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.sqrt

/**
 * Captures 16 kHz mono PCM16 audio on a high-priority thread and delivers normalized
 * float frames in [-1, 1] along with smoothed RMS amplitude for the live waveform.
 */
class AudioCaptureController {

    private val running = AtomicBoolean(false)
    private val recorderLock = Any()
    @Volatile
    private var recordThread: Thread? = null
    @Volatile
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(
        onAudioChunk: (samples: FloatArray, length: Int, amplitude: Float) -> Unit,
        onError: (String) -> Unit,
    ): Boolean {
        if (!running.compareAndSet(false, true)) {
            return true
        }

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) {
            running.set(false)
            onError("AudioRecord buffer size unavailable")
            return false
        }

        val bufferBytes = maxOf(minBuf * 2, CHUNK_SAMPLES * 2 * 4)
        val recorder = createRecorder(bufferBytes)
        if (recorder == null) {
            running.set(false)
            onError("Could not initialize microphone")
            return false
        }

        audioRecord = recorder
        val thread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            val pcm16 = ShortArray(CHUNK_SAMPLES)
            var smoothedAmp = 0f
            try {
                recorder.startRecording()
                while (running.get()) {
                    val read = recorder.read(pcm16, 0, pcm16.size)
                    if (read > 0) {
                        val floats = FloatArray(read)
                        var sumSq = 0.0
                        for (i in 0 until read) {
                            val v = pcm16[i] / 32768f
                            floats[i] = v
                            sumSq += (v * v).toDouble()
                        }
                        val rms = sqrt(sumSq / read).toFloat()
                        val normalized = (rms * 5.5f).coerceIn(0f, 1f)
                        smoothedAmp = smoothedAmp * 0.45f + normalized * 0.55f
                        onAudioChunk(floats, read, smoothedAmp)
                    } else if (read < 0) {
                        break
                    }
                }
            } catch (t: Throwable) {
                if (running.get()) {
                    onError(t.message ?: "Microphone capture failed")
                }
            } finally {
                synchronized(recorderLock) {
                    if (audioRecord === recorder) {
                        audioRecord = null
                    }
                    runCatching {
                        if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                            recorder.stop()
                        }
                    }
                    runCatching { recorder.release() }
                }
                running.set(false)
            }
        }, "najva-audio")
        recordThread = thread
        thread.start()
        return true
    }

    fun stop(joinThread: Boolean = false) {
        running.set(false)
        synchronized(recorderLock) {
            val recorder = audioRecord
            if (recorder != null) {
                runCatching {
                    if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
            }
        }
        val thread = recordThread
        if (joinThread && thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(350) }
            if (recordThread === thread) {
                recordThread = null
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createRecorder(bufferBytes: Int): AudioRecord? {
        val sources = intArrayOf(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC,
        )
        for (source in sources) {
            val candidate = runCatching {
                AudioRecord(
                    source,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                )
            }.getOrNull()
            if (candidate != null && candidate.state == AudioRecord.STATE_INITIALIZED) {
                return candidate
            }
            candidate?.release()
        }
        return null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHUNK_SAMPLES = 1_600 // 100 ms at 16 kHz
    }
}
