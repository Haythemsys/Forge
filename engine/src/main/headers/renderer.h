#pragma once

#include <jni.h>
#include <string>
#include <memory>
#include <vector>
#include <cstdint>

namespace motionforge {

// Forward declarations
struct FrameBuffer;
struct RenderLayer;
struct RenderConfig;

// Result of a frame render operation
struct FrameResult {
    bool success;
    int frameWidth;
    int frameHeight;
    int64_t timestampNs;
    const char* errorMessage;

    static FrameResult ok(int w, int h, int64_t ts) {
        return {true, w, h, ts, nullptr};
    }
    static FrameResult error(const char* msg) {
        return {false, 0, 0, 0, msg};
    }
};

// Renderer backend type
enum class RenderBackend {
    Auto,    // Try Vulkan, fall back to GLES
    Vulkan,  // Force Vulkan
    GLES     // Force OpenGL ES 3.2
};

// Frame render request
struct RenderRequest {
    int64_t timestampMs;
    int outputWidth;
    int outputHeight;
    RenderBackend preferredBackend;
};

// Initialize the renderer with a given backend
// Returns 0 on success, negative on failure
int renderer_init(RenderBackend backend);

// Get the current backend in use
RenderBackend renderer_get_backend();

// Render a composite frame from the given layers
// layers: array of RenderLayer pointers
// layerCount: number of layers
// config: render configuration
FrameResult renderer_render_frame(
    const RenderLayer* const* layers,
    int layerCount,
    const RenderConfig& config
);

// Get the last error message
const char* renderer_get_last_error();

// Release renderer resources
void renderer_shutdown();

// Check if a specific backend is supported on this device
bool renderer_is_backend_supported(RenderBackend backend);

} // namespace motionforge

// JNI exports
extern "C" {

JNIEXPORT jint JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeInit(JNIEnv* env, jobject thiz, jint backend_type);

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeGetBackend(JNIEnv* env, jobject thiz);

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeIsBackendSupported(JNIEnv* env, jobject thiz, jint backend_type);

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeGetLastError(JNIEnv* env, jobject thiz);

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_RendererJni_nativeShutdown(JNIEnv* env, jobject thiz);

}
