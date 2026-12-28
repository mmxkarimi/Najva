package ir.mmxkarimi.najva.asr

import android.content.Context
import ir.mmxkarimi.najva.data.SttLanguage
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Coordinates on-device speech recognition using `tinyasr` (`fa.tzf` for Persian,
 * `en-fa.tzf` for English) and `tinylid` (`tinylid.bin` + `silero_vad.onnx`) for Auto mode.
 *
 * All native inference runs on a single dedicated thread pinned to the device's big cores so
 * `tinyasr`'s worker pool inherits big-core CPU affinity and sessions remain thread-confined.
 */
class NajvaSpeechEngine(context: Context) {

    interface Listener {
        fun onLoadingModels()
        fun onListeningStarted()
        fun onDetectedLanguage(language: SttLanguage)
        fun onAmplitude(amplitude: Float)
        fun onPartial(text: String)
        fun onCommit(text: String)
        fun onStopped()
        fun onError(message: String)
    }

    private val modelStorage = ModelStorage(context.applicationContext)
    private val audioCapture = AudioCaptureController()
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "najva-asr").apply { isDaemon = true }
    }

    private val activeGeneration = AtomicLong(0L)
    private val isActive = AtomicBoolean(false)
    private val isReleased = AtomicBoolean(false)

    // Owned exclusively by the `najva-asr` executor thread.
    private var pinned = false
    private var workerThreads = 2
    private var modelPaths: ModelPaths? = null
    private var enFaModelsPtr = 0L
    private var faModelsPtr = 0L
    private var lidPtr = 0L

    private var activeSessionPtr = 0L
    private var pendingAutoBuffer: FloatArray? = null
    private var pendingAutoLen = 0
    private var autoSpeechSamples = 0
    private var activeListener: Listener? = null

    fun start(language: SttLanguage, listener: Listener) {
        if (isReleased.get()) return
        stopInternal(flushSession = false)
        val gen = activeGeneration.incrementAndGet()
        isActive.set(true)
        activeListener = listener

        submitTask {
            if (!isCurrent(gen)) return@submitTask
            try {
                ensurePinned()
                val paths = modelPaths ?: run {
                    listener.onLoadingModels()
                    modelStorage.ensureExtracted().also { modelPaths = it }
                }
                if (!isCurrent(gen)) return@submitTask

                when (language) {
                    SttLanguage.ENGLISH -> {
                        if (enFaModelsPtr == 0L) {
                            listener.onLoadingModels()
                            enFaModelsPtr = loadAsrModel(paths.enFaAsrPath, paths.vadPath)
                        }
                        if (!isCurrent(gen)) return@submitTask
                        activeSessionPtr = createSession(enFaModelsPtr, "en")
                    }
                    SttLanguage.PERSIAN -> {
                        if (faModelsPtr == 0L) {
                            listener.onLoadingModels()
                            faModelsPtr = loadAsrModel(paths.faAsrPath, paths.vadPath)
                        }
                        if (!isCurrent(gen)) return@submitTask
                        activeSessionPtr = createSession(faModelsPtr, "fa")
                    }
                    SttLanguage.AUTO -> {
                        if (lidPtr == 0L) {
                            listener.onLoadingModels()
                            lidPtr = loadLidModel(paths.lidPath, paths.vadPath)
                        }
                        if (!isCurrent(gen)) return@submitTask
                        pendingAutoBuffer = FloatArray(AUTO_MAX_SAMPLES)
                        pendingAutoLen = 0
                        autoSpeechSamples = 0
                    }
                }

                if (!isCurrent(gen)) {
                    freeActiveSession()
                    return@submitTask
                }

                val started = audioCapture.start(
                    onAudioChunk = { samples, len, amp ->
                        if (isCurrent(gen)) {
                            listener.onAmplitude(amp)
                            submitTask {
                                if (isCurrent(gen)) {
                                    try {
                                        processAudioChunk(samples, len, amp, listener)
                                    } catch (t: Throwable) {
                                        if (isCurrent(gen)) {
                                            isActive.set(false)
                                            audioCapture.stop(joinThread = false)
                                            freeActiveSession()
                                            listener.onError(t.message ?: "Speech recognition failed")
                                            listener.onStopped()
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onError = { err ->
                        if (isCurrent(gen)) {
                            isActive.set(false)
                            listener.onError(err)
                            listener.onStopped()
                        }
                    },
                )
                if (started && isCurrent(gen)) {
                    listener.onListeningStarted()
                }
            } catch (t: Throwable) {
                if (isCurrent(gen)) {
                    isActive.set(false)
                    freeActiveSession()
                    listener.onError(t.message ?: "Failed to start speech recognition")
                    listener.onStopped()
                }
            }
        }
    }

    fun stop(flush: Boolean = true) {
        if (isReleased.get()) return
        stopInternal(flushSession = flush)
    }

    fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        isActive.set(false)
        activeGeneration.incrementAndGet()
        activeListener = null
        audioCapture.stop(joinThread = false)

        try {
            executor.execute {
                audioCapture.stop(joinThread = true)
                freeActiveSession()
                pendingAutoBuffer = null
                pendingAutoLen = 0
                autoSpeechSamples = 0
                if (enFaModelsPtr != 0L) {
                    TinyAsrNative.nativeFreeModels(enFaModelsPtr)
                    enFaModelsPtr = 0L
                }
                if (faModelsPtr != 0L) {
                    TinyAsrNative.nativeFreeModels(faModelsPtr)
                    faModelsPtr = 0L
                }
                if (lidPtr != 0L) {
                    TinyAsrNative.nativeLidFree(lidPtr)
                    lidPtr = 0L
                }
            }
        } catch (_: RejectedExecutionException) {
            // Already shut down.
        } finally {
            executor.shutdown()
        }
    }

    private fun stopInternal(flushSession: Boolean) {
        val wasActive = isActive.getAndSet(false)
        activeGeneration.incrementAndGet()
        audioCapture.stop(joinThread = false)

        val listener = activeListener
        if (!wasActive && !flushSession) return
        submitTask {
            audioCapture.stop(joinThread = true)
            try {
                if (flushSession && wasActive && listener != null && !isReleased.get()) {
                    flushPendingAutoAndSession(listener)
                } else {
                    freeActiveSession()
                }
            } catch (t: Throwable) {
                freeActiveSession()
                if (wasActive && listener != null && !isReleased.get()) {
                    listener.onError(t.message ?: "Failed to finalize speech recognition")
                }
            } finally {
                pendingAutoBuffer = null
                pendingAutoLen = 0
                autoSpeechSamples = 0
                if (wasActive && listener != null && !isReleased.get()) {
                    listener.onStopped()
                }
            }
        }
    }

    private fun submitTask(task: () -> Unit) {
        if (isReleased.get() || executor.isShutdown) return
        try {
            executor.execute(task)
        } catch (_: RejectedExecutionException) {
            // Engine was released concurrently; ignore late task.
        }
    }

    private fun processAudioChunk(
        samples: FloatArray,
        len: Int,
        amp: Float,
        listener: Listener,
    ) {
        val session = activeSessionPtr
        if (session != 0L) {
            val json = TinyAsrNative.nativeSessionPush(session, samples, len)
            dispatchEvents(json, listener)
            return
        }

        val buffer = pendingAutoBuffer ?: return
        val copyLen = minOf(len, buffer.size - pendingAutoLen)
        if (copyLen > 0) {
            System.arraycopy(samples, 0, buffer, pendingAutoLen, copyLen)
            pendingAutoLen += copyLen
        }
        if (amp >= SPEECH_AMP_THRESHOLD) {
            autoSpeechSamples += len
        }

        val enoughSpeech = autoSpeechSamples >= AUTO_MIN_SPEECH_SAMPLES &&
            pendingAutoLen >= AUTO_MIN_TOTAL_SAMPLES
        val bufferFull = pendingAutoLen >= AUTO_MAX_SAMPLES

        if (enoughSpeech || bufferFull) {
            val detected = detectAutoLanguage(buffer, pendingAutoLen)
            if (detected != null || bufferFull) {
                val chosen = detected ?: SttLanguage.PERSIAN
                activateAutoSession(chosen, buffer, pendingAutoLen, listener)
            }
        }
    }

    private fun flushPendingAutoAndSession(listener: Listener) {
        val buffer = pendingAutoBuffer
        if (activeSessionPtr == 0L && buffer != null && pendingAutoLen >= AUTO_FLUSH_MIN_SAMPLES) {
            val chosen = detectAutoLanguage(buffer, pendingAutoLen) ?: SttLanguage.PERSIAN
            activateAutoSession(chosen, buffer, pendingAutoLen, listener)
        }
        val session = activeSessionPtr
        if (session != 0L) {
            val json = TinyAsrNative.nativeSessionFinish(session)
            dispatchEvents(json, listener)
            freeActiveSession()
        }
    }

    private fun detectAutoLanguage(buffer: FloatArray, len: Int): SttLanguage? {
        if (lidPtr == 0L || len <= 0) return null
        val code = TinyAsrNative.nativeLidDetect(lidPtr, buffer, len, "en,fa") ?: return null
        return when {
            code.equals("en", ignoreCase = true) -> SttLanguage.ENGLISH
            code.equals("fa", ignoreCase = true) -> SttLanguage.PERSIAN
            else -> null
        }
    }

    private fun activateAutoSession(
        chosen: SttLanguage,
        buffer: FloatArray,
        len: Int,
        listener: Listener,
    ) {
        val paths = modelPaths ?: return
        pendingAutoBuffer = null
        pendingAutoLen = 0
        autoSpeechSamples = 0

        listener.onDetectedLanguage(chosen)
        val modelsPtr = when (chosen) {
            SttLanguage.ENGLISH -> {
                if (enFaModelsPtr == 0L) {
                    enFaModelsPtr = loadAsrModel(paths.enFaAsrPath, paths.vadPath)
                }
                enFaModelsPtr
            }
            else -> {
                if (faModelsPtr == 0L) {
                    faModelsPtr = loadAsrModel(paths.faAsrPath, paths.vadPath)
                }
                faModelsPtr
            }
        }
        val langCode = if (chosen == SttLanguage.ENGLISH) "en" else "fa"
        val session = createSession(modelsPtr, langCode)
        activeSessionPtr = session

        val json = TinyAsrNative.nativeSessionPush(session, buffer, len)
        dispatchEvents(json, listener)
    }

    private fun dispatchEvents(json: String, listener: Listener) {
        val events = TinyAsrEventParser.parse(json)
        for (event in events) {
            when (event) {
                is TinyAsrEvent.Commit -> {
                    val text = TinyAsrEventParser.formatWords(event.words)
                    if (text.isNotEmpty()) {
                        listener.onCommit(text)
                    }
                }
                is TinyAsrEvent.Replace -> {
                    val text = TinyAsrEventParser.formatWords(event.words)
                    if (text.isNotEmpty()) {
                        listener.onCommit(text)
                    }
                }
                is TinyAsrEvent.Partial -> {
                    val combined = TinyAsrEventParser.formatWords(event.open + event.tail)
                    listener.onPartial(combined)
                }
                is TinyAsrEvent.Eou -> Unit
            }
        }
    }

    private fun ensurePinned() {
        if (!pinned) {
            val bigCores = runCatching { TinyAsrNative.nativePinToBigCores() }.getOrDefault(0)
            workerThreads = if (bigCores > 0) bigCores.coerceAtMost(4) else 2
            pinned = true
        }
    }

    private fun loadAsrModel(asrPath: String, vadPath: String): Long {
        val ptr = TinyAsrNative.nativeLoadModels(asrPath, vadPath, workerThreads)
        check(ptr != 0L) { "Failed to load ASR model: $asrPath" }
        return ptr
    }

    private fun loadLidModel(lidPath: String, vadPath: String): Long {
        val ptr = TinyAsrNative.nativeLidLoadFile(lidPath, vadPath, workerThreads)
        check(ptr != 0L) { "Failed to load language detector" }
        return ptr
    }

    private fun createSession(modelsPtr: Long, lang: String): Long {
        val ptr = TinyAsrNative.nativeSessionNew(
            modelsPtr = modelsPtr,
            lang = lang,
            beam = 4,
            lowCpu = false,
        )
        check(ptr != 0L) { "Failed to start ASR session for '$lang'" }
        return ptr
    }

    private fun freeActiveSession() {
        if (activeSessionPtr != 0L) {
            TinyAsrNative.nativeSessionFree(activeSessionPtr)
            activeSessionPtr = 0L
        }
    }

    private fun isCurrent(gen: Long): Boolean =
        !isReleased.get() && isActive.get() && activeGeneration.get() == gen

    private companion object {
        const val SPEECH_AMP_THRESHOLD = 0.06f
        const val AUTO_MIN_SPEECH_SAMPLES = 12_800 // 0.8 s of speech energy
        const val AUTO_MIN_TOTAL_SAMPLES = 19_200  // 1.2 s total buffer
        const val AUTO_MAX_SAMPLES = 40_000        // 2.5 s max buffer before forcing decode
        const val AUTO_FLUSH_MIN_SAMPLES = 6_400   // 0.4 s minimum to transcribe on quick stop
    }
}
