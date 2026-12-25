package com.pouya.povia.services

/** Thin Kotlin wrapper over whisper.cpp (JNI, see app/src/main/cpp). Offline, runs on the phone CPU. */
class WhisperEngine {
    private var ptr = 0L

    fun load(path: String): Boolean {
        if (!available) return false
        free()
        ptr = nativeInit(path)
        return ptr != 0L
    }

    /** [pcm]: 16 kHz mono floats in -1..1. [lang]: "auto", "fa" or "en". Returns "" on failure. */
    fun transcribe(pcm: FloatArray, lang: String, prompt: String, threads: Int, audioCtx: Int): String {
        if (ptr == 0L) return ""
        val bytes = nativeTranscribe(ptr, pcm, lang, prompt, threads, audioCtx) ?: return ""
        return String(bytes, Charsets.UTF_8)
    }

    fun free() {
        if (ptr != 0L) {
            nativeFree(ptr)
            ptr = 0L
        }
    }

    private external fun nativeInit(path: String): Long
    private external fun nativeFree(ptr: Long)
    private external fun nativeTranscribe(
        ptr: Long, pcm: FloatArray, lang: String, prompt: String, threads: Int, audioCtx: Int
    ): ByteArray?

    companion object {
        /** false when this APK was built without whisper.cpp (the rest of the app keeps working). */
        val available: Boolean = try {
            System.loadLibrary("povia_whisper")
            true
        } catch (e: Throwable) {
            false
        }
    }
}
