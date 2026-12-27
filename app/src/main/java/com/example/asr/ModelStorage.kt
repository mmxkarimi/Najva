package com.example.asr

import android.content.Context
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

data class ModelPaths(
    val vadPath: String,
    val lidPath: String,
    val enFaAsrPath: String,
    val faAsrPath: String,
)

/**
 * Extracts and decompresses bundled offline ASR/VAD/LID weights into `noBackupFilesDir/models/`
 * so `tinyasr` can stream `.tzf` files directly from disk with minimal peak RAM usage.
 */
class ModelStorage(private val context: Context) {

    private val lock = Any()

    fun ensureExtracted(): ModelPaths = synchronized(lock) {
        val dir = File(context.noBackupFilesDir, MODELS_DIR).apply { mkdirs() }
        val stamp = File(dir, STAMP_FILE)

        val vadFile = File(dir, "silero_vad.onnx")
        val lidFile = File(dir, "tinylid.bin")
        val enFaFile = File(dir, "en-fa.tzf")
        val faFile = File(dir, "fa.tzf")

        val allPresent = stamp.isFile &&
            stamp.readText().trim() == MODEL_VERSION &&
            vadFile.isFile && vadFile.length() > 0L &&
            lidFile.isFile && lidFile.length() > 0L &&
            enFaFile.isFile && enFaFile.length() > 0L &&
            faFile.isFile && faFile.length() > 0L

        if (!allPresent) {
            extractRawAsset("models/silero_vad.onnx", vadFile)
            extractMaybeGzipAsset("models/tinylid.bin.gzip", lidFile)
            extractMaybeGzipAsset("models/en-fa.tzf.gzip", enFaFile)
            extractMaybeGzipAsset("models/fa.tzf.gzip", faFile)
            stamp.writeText(MODEL_VERSION)
        }

        ModelPaths(
            vadPath = vadFile.absolutePath,
            lidPath = lidFile.absolutePath,
            enFaAsrPath = enFaFile.absolutePath,
            faAsrPath = faFile.absolutePath,
        )
    }

    private fun extractRawAsset(assetPath: String, target: File) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            context.assets.open(assetPath).use { input ->
                BufferedOutputStream(FileOutputStream(tmp), IO_BUFFER_BYTES).use { output ->
                    input.copyTo(output, IO_BUFFER_BYTES)
                }
            }
            replaceAtomically(tmp, target)
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun extractMaybeGzipAsset(assetPath: String, target: File) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            context.assets.open(assetPath).use { raw ->
                val buffered = BufferedInputStream(raw, IO_BUFFER_BYTES)
                buffered.mark(2)
                val b0 = buffered.read()
                val b1 = buffered.read()
                buffered.reset()
                val isGzip = (b0 == 0x1F && b1 == 0x8B)
                val source = if (isGzip) {
                    GZIPInputStream(buffered, IO_BUFFER_BYTES)
                } else {
                    buffered
                }
                source.use { input ->
                    BufferedOutputStream(FileOutputStream(tmp), IO_BUFFER_BYTES).use { output ->
                        input.copyTo(output, IO_BUFFER_BYTES)
                    }
                }
            }
            replaceAtomically(tmp, target)
        } catch (t: Throwable) {
            tmp.delete()
            throw t
        }
    }

    private fun replaceAtomically(tmp: File, target: File) {
        if (!tmp.renameTo(target)) {
            if (target.exists()) {
                target.delete()
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
        }
    }

    private companion object {
        const val MODELS_DIR = "models"
        const val STAMP_FILE = ".stamp"
        const val MODEL_VERSION = "v1"
        const val IO_BUFFER_BYTES = 64 * 1024
    }
}
