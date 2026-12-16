#include <jni.h>
#include "pitch_core.h"

extern "C" {

JNIEXPORT jlong JNICALL
Java_id_mangantara_ubahnada_Pitch_nativeCreate(JNIEnv *, jclass, jint channels, jint sampleRate, jfloat semitones) {
    return (jlong) new PitchCore(channels, sampleRate, semitones);
}

static jfloatArray toJava(JNIEnv *env, const std::vector<float> &v) {
    jfloatArray arr = env->NewFloatArray((jsize) v.size());
    if (arr && !v.empty()) env->SetFloatArrayRegion(arr, 0, (jsize) v.size(), v.data());
    return arr;
}

JNIEXPORT jfloatArray JNICALL
Java_id_mangantara_ubahnada_Pitch_nativeProcess(JNIEnv *env, jclass, jlong h, jfloatArray input, jint frames) {
    auto *p = (PitchCore *) h;
    std::vector<float> out;
    out.reserve((size_t) frames * p->ch);
    jfloat *src = env->GetFloatArrayElements(input, nullptr);
    p->process(src, frames, out);
    env->ReleaseFloatArrayElements(input, src, JNI_ABORT);
    return toJava(env, out);
}

JNIEXPORT jfloatArray JNICALL
Java_id_mangantara_ubahnada_Pitch_nativeFinish(JNIEnv *env, jclass, jlong h) {
    auto *p = (PitchCore *) h;
    std::vector<float> out;
    p->finish(out);
    return toJava(env, out);
}

JNIEXPORT void JNICALL
Java_id_mangantara_ubahnada_Pitch_nativeDestroy(JNIEnv *, jclass, jlong h) {
    delete (PitchCore *) h;
}

}
