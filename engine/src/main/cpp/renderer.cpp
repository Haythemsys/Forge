#include "renderer.h"
#include <android/log.h>
#include <string>
#include <memory>

#define LOG_TAG "MotionForge.Renderer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace motionforge {

static RenderBackend s_currentBackend = RenderBackend::Auto;
static bool s_initialized = false;
static std::string s_lastError;

bool init_vulkan() {
    // Vulkan init would go here
    // For now, we fall back to GLES
    LOGI("Vulkan init requested but not available, falling back to GLES");
    return false;
}

bool init_gles() {
    LOGI("Initializing OpenGL ES 3.2 backend");
    s_currentBackend = RenderBackend::GLES;
    s_initialized = true;
    return true;
}

} // namespace motionforge

extern "C" {

JNIEXPORT jint JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeInit(JNIEnv* env, jobject thiz, jint backend_type) {
    using namespace motionforge;

    RenderBackend backend = static_cast<RenderBackend>(backend_type);
    bool success = false;

    if (backend == RenderBackend::Auto || backend == RenderBackend::Vulkan) {
        success = init_vulkan();
        if (!success && backend == RenderBackend::Vulkan) {
            s_lastError = "Vulkan requested but not available on this device";
            return -1;
        }
    }

    if (!s_initialized) {
        success = init_gles();
        if (!success) {
            s_lastError = "Failed to initialize GLES backend";
            return -2;
        }
    }

    LOGI("Renderer initialized with backend: %d", static_cast<int>(s_currentBackend));
    return 0;
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeGetBackend(JNIEnv* env, jobject thiz) {
    using namespace motionforge;
    const char* backendStr = "unknown";
    switch (s_currentBackend) {
        case RenderBackend::Vulkan: backendStr = "vulkan"; break;
        case RenderBackend::GLES:   backendStr = "gles"; break;
        default:                     backendStr = "auto"; break;
    }
    return env->NewStringUTF(backendStr);
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeIsBackendSupported(JNIEnv* env, jobject thiz, jint backend_type) {
    // In a real implementation, this would query the device capabilities
    // For now, GLES 3.2 is always "supported" as we have a fallback
    return backend_type == static_cast<jint>(motionforge::RenderBackend::GLES) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeGetLastError(JNIEnv* env, jobject thiz) {
    return env->NewStringUTF(motionforge::s_lastError.c_str());
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeShutdown(JNIEnv* env, jobject thiz) {
    motionforge::s_initialized = false;
    LOGI("Renderer shut down");
}

}
