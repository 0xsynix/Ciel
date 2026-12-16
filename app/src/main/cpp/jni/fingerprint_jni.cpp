// JNI bridge to Chromaprint, the fingerprinter AcoustID reads.
//
// One call per recording: interleaved 16-bit PCM in, and back both forms of
// the same fingerprint, the compressed base64 string AcoustID's lookup takes
// and the raw 32-bit frames Ciel compares against songs on the phone.

#include <jni.h>
#include <cstdint>
#include <vector>
#include "chromaprint.h"

namespace {

jobject result(JNIEnv *env, ChromaprintContext *ctx) {
    char *encoded = nullptr;
    uint32_t *raw = nullptr;
    int size = 0;
    if (!chromaprint_get_fingerprint(ctx, &encoded) || !chromaprint_get_raw_fingerprint(ctx, &raw, &size)) {
        if (encoded) chromaprint_dealloc(encoded);
        return nullptr;
    }
    jstring text = env->NewStringUTF(encoded);
    jintArray frames = env->NewIntArray(size);
    env->SetIntArrayRegion(frames, 0, size, reinterpret_cast<const jint *>(raw));
    chromaprint_dealloc(encoded);
    chromaprint_dealloc(raw);
    jclass cls = env->FindClass("app/ciel/haze/recognition/Fingerprint");
    jmethodID ctor = env->GetMethodID(cls, "<init>", "(Ljava/lang/String;[I)V");
    return env->NewObject(cls, ctor, text, frames);
}

} // namespace

extern "C" JNIEXPORT jobject JNICALL
Java_app_ciel_haze_recognition_Chromaprint_nativeFingerprint(
        JNIEnv *env, jobject, jshortArray pcm, jint sampleRate, jint channels) {
    const jsize length = env->GetArrayLength(pcm);
    if (length == 0 || sampleRate <= 0 || channels <= 0) return nullptr;
    std::vector<int16_t> samples(length);
    env->GetShortArrayRegion(pcm, 0, length, reinterpret_cast<jshort *>(samples.data()));

    ChromaprintContext *ctx = chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT);
    jobject out = nullptr;
    if (chromaprint_start(ctx, sampleRate, channels) &&
        chromaprint_feed(ctx, samples.data(), length) &&
        chromaprint_finish(ctx)) {
        out = result(env, ctx);
    }
    chromaprint_free(ctx);
    return out;
}
