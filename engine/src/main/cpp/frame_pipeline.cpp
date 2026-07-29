#include "frame_pipeline.h"
#include <android/log.h>
#include <string>
#include <vector>
#include <sstream>
#include <sys/stat.h>
#include <unistd.h>

#define LOG_TAG "MotionForge.Pipeline"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// Simple hash of source path to generate a stable proxy filename
std::string proxy_filename_from_source(const std::string& sourcePath) {
    // Use the last path component name + a simple hash
    size_t lastSlash = sourcePath.find_last_of("/\\");
    std::string name = (lastSlash == std::string::npos) ? sourcePath
                       : sourcePath.substr(lastSlash + 1);
    // Remove extension
    size_t dot = name.rfind('.');
    if (dot != std::string::npos) {
        name = name.substr(0, dot);
    }
    // Simple djb2 hash
    unsigned long hash = 5381;
    for (char c : sourcePath) {
        hash = ((hash << 5) + hash) + static_cast<unsigned long>(c);
    }
    char buf[32];
    snprintf(buf, sizeof(buf), "%lu", hash);
    return name + "_proxy_" + buf + ".mp4";
}

bool file_exists(const std::string& path) {
    struct stat st;
    return stat(path.c_str(), &st) == 0;
}

} // anonymous namespace

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeInit(
    JNIEnv* env, jobject thiz,
    jint outputWidth, jint outputHeight, jint targetFps) {
    LOGI("FramePipeline initialized: output=%dx%d @%d fps",
         outputWidth, outputHeight, targetFps);
    return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeGenerateProxy(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath, jstring joutputDir) {

    const char* sourcePath = env->GetStringUTFChars(jsourcePath, nullptr);
    const char* outputDir = env->GetStringUTFChars(joutputDir, nullptr);

    if (!sourcePath || !outputDir) {
        LOGE("Invalid null path provided to proxy generation");
        env->ReleaseStringUTFChars(jsourcePath, sourcePath);
        env->ReleaseStringUTFChars(joutputDir, outputDir);
        return env->NewStringUTF("");
    }

    LOGI("Proxy generation requested: source=%s, output=%s", sourcePath, outputDir);

    std::string proxyFileName = proxy_filename_from_source(sourcePath);
    std::string proxyPath = std::string(outputDir) + "/" + proxyFileName;

    // Check if proxy already exists
    if (file_exists(proxyPath)) {
        LOGI("Proxy already exists at %s, skipping generation", proxyPath.c_str());
        env->ReleaseStringUTFChars(jsourcePath, sourcePath);
        env->ReleaseStringUTFChars(joutputDir, outputDir);
        return env->NewStringUTF(proxyPath.c_str());
    }

    // In a real implementation, this would invoke FFmpeg via JNI or subprocess.
    // The ffmpeg-kit library provides FFmpeg.execute() for this purpose.
    // Command would be:
    // ffmpeg -i <sourcePath> -vf "scale=1280:720:force_original_aspect_ratio=decrease,pad=1280:720:(ow-iw)/2:(oh-ih)/2,setsar=1"
    //          -c:v libx264 -preset ultrafast -crf 23 -c:a aac -b:a 128k
    //          -r 60 <proxyPath>
    //
    // For now, we return the expected proxy path so the Kotlin layer can
    // implement the actual FFmpeg call and cache the result.
    LOGI("Proxy would be generated at: %s", proxyPath.c_str());

    env->ReleaseStringUTFChars(jsourcePath, sourcePath);
    env->ReleaseStringUTFChars(joutputDir, outputDir);

    return env->NewStringUTF(proxyPath.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeInvalidateProxy(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath) {
    // Invalidate the cached proxy for this source
    // Real impl: remove proxy file if it exists
    const char* sourcePath = env->GetStringUTFChars(jsourcePath, nullptr);
    LOGI("Proxy invalidation for: %s", sourcePath ? sourcePath : "(null)");
    env->ReleaseStringUTFChars(jsourcePath, sourcePath);
    return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeGetProxyPath(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath, jstring jproxyDir) {
    const char* sourcePath = env->GetStringUTFChars(jsourcePath, nullptr);
    const char* proxyDir = env->GetStringUTFChars(jproxyDir, nullptr);

    std::string proxyFileName = proxy_filename_from_source(sourcePath ? sourcePath : "");
    std::string proxyPath = std::string(proxyDir ? proxyDir : "") + "/" + proxyFileName;

    env->ReleaseStringUTFChars(jsourcePath, sourcePath);
    env->ReleaseStringUTFChars(jproxyDir, proxyDir);

    return env->NewStringUTF(proxyPath.c_str());
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeShutdown(JNIEnv* env, jobject thiz) {
    LOGI("FramePipeline shut down");
}

}
