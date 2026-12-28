package ir.mmxkarimi.najva.asr

/**
 * JNI bindings to `libtinyasr.so` (`tinyasr/src/jni.rs`).
 * Keep method names in sync with `Java_ir_mmxkarimi_najva_asr_TinyAsrNative_*` exports.
 */
object TinyAsrNative {
    init {
        System.loadLibrary("tinyasr")
    }

    external fun nativeVersion(): Int
    external fun nativePinToBigCores(): Int
    external fun nativeLoadModels(asrPath: String, vadPath: String, threads: Int): Long
    external fun nativeFreeModels(modelsPtr: Long)
    external fun nativeSessionNew(modelsPtr: Long, lang: String, beam: Int, lowCpu: Boolean): Long
    external fun nativeSessionPush(sessionPtr: Long, pcm: FloatArray, length: Int): String
    external fun nativeSessionFinish(sessionPtr: Long): String
    external fun nativeSessionFree(sessionPtr: Long)
    external fun nativeLidLoadFile(lidPath: String, vadPath: String, threads: Int): Long
    external fun nativeLidDetect(lidPtr: Long, pcm: FloatArray, length: Int, candidates: String): String?
    external fun nativeLidFree(lidPtr: Long)
}
