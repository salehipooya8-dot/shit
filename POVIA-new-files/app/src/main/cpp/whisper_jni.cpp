#include <jni.h>
#include <string>
#include <cstring>
#include "whisper.h"

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_pouya_povia_services_WhisperEngine_nativeInit(JNIEnv *env, jobject, jstring path) {
    const char *p = env->GetStringUTFChars(path, nullptr);
    whisper_context_params cp = whisper_context_default_params();
    cp.use_gpu = false;
    whisper_context *ctx = whisper_init_from_file_with_params(p, cp);
    env->ReleaseStringUTFChars(path, p);
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_pouya_povia_services_WhisperEngine_nativeFree(JNIEnv *, jobject, jlong ptr) {
    if (ptr != 0) whisper_free(reinterpret_cast<whisper_context *>(ptr));
}

JNIEXPORT jbyteArray JNICALL
Java_com_pouya_povia_services_WhisperEngine_nativeTranscribe(JNIEnv *env, jobject, jlong ptr,
                                                              jfloatArray pcm, jstring lang,
                                                              jstring prompt, jint threads,
                                                              jint audioCtx) {
    auto *ctx = reinterpret_cast<whisper_context *>(ptr);
    if (ctx == nullptr) return nullptr;

    const jsize n = env->GetArrayLength(pcm);
    jfloat *data = env->GetFloatArrayElements(pcm, nullptr);
    const char *l = env->GetStringUTFChars(lang, nullptr);
    const char *pr = env->GetStringUTFChars(prompt, nullptr);
    const std::string language(l);
    const std::string promptText(pr);
    env->ReleaseStringUTFChars(lang, l);
    env->ReleaseStringUTFChars(prompt, pr);

    auto run = [&](const char *lg) -> int {
        whisper_full_params wp = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
        wp.print_realtime = false;
        wp.print_progress = false;
        wp.print_timestamps = false;
        wp.print_special = false;
        wp.translate = false;
        wp.language = lg;
        wp.n_threads = threads;
        wp.offset_ms = 0;
        wp.no_context = true;
        wp.single_segment = true;
        wp.initial_prompt = promptText.empty() ? nullptr : promptText.c_str();
        if (audioCtx > 0) wp.audio_ctx = audioCtx;
        return whisper_full(ctx, wp, data, n);
    };

    int rc = run(language.c_str());
    if (rc == 0 && language == "auto") {
        // only Persian and English are expected: if detection picked something else, force Persian
        const int id = whisper_full_lang_id(ctx);
        const char *detected = id >= 0 ? whisper_lang_str(id) : nullptr;
        if (detected == nullptr || (strcmp(detected, "fa") != 0 && strcmp(detected, "en") != 0)) {
            rc = run("fa");
        }
    }

    std::string out;
    if (rc == 0) {
        const int segments = whisper_full_n_segments(ctx);
        for (int i = 0; i < segments; i++) {
            const char *t = whisper_full_get_segment_text(ctx, i);
            if (t != nullptr) out += t;
        }
    }
    env->ReleaseFloatArrayElements(pcm, data, JNI_ABORT);

    // returned as bytes and decoded in Kotlin: partial UTF-8 from whisper must never reach NewStringUTF
    jbyteArray arr = env->NewByteArray(static_cast<jsize>(out.size()));
    env->SetByteArrayRegion(arr, 0, static_cast<jsize>(out.size()),
                            reinterpret_cast<const jbyte *>(out.data()));
    return arr;
}

}  // extern "C"
