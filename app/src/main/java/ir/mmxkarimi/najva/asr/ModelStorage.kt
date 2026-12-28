package ir.mmxkarimi.najva.asr

import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

data class ModelPaths(
    val vadPath: String,
    val lidPath: String,
    val enFaAsrPath: String,
    val faAsrPath: String,
)

/**
 * Extracts bundled offline ASR/VAD/LID weights into `noBackupFilesDir/models/` so `tinyasr` can
 * stream `.tzf` files directly from disk with minimal peak RAM usage.
 *
 * AAPT2 automatically decompresses `.gz` assets and strips the `.gz` suffix during APK packaging,
 * so the packaged assets are read as uncompressed `silero_vad.onnx`, `tinylid.bin`, `en-fa.tzf`,
 * and `fa.tzf`.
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
            extractAsset("models/silero_vad.onnx", vadFile)
            extractAsset("models/tinylid.bin", lidFile)
            extractAsset("models/en-fa.tzf", enFaFile)
            extractAsset("models/fa.tzf", faFile)
            stamp.writeText(MODEL_VERSION)
        }

        ModelPaths(
            vadPath = vadFile.absolutePath,
            lidPath = lidFile.absolutePath,
            enFaAsrPath = enFaFile.absolutePath,
            faAsrPath = faFile.absolutePath,
        )
    }

    private fun extractAsset(assetPath: String, target: File) {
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
