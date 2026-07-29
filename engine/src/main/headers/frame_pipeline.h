#pragma once

#include <string>
#include <vector>
#include <cstdint>
#include <jni.h>

namespace motionforge {

// Represents a single frame in the pipeline
struct VideoFrame {
    uint8_t* data;        // Raw pixel data (RGBA)
    int width;
    int height;
    int64_t timestampMs;   // Presentation timestamp in milliseconds
    int byteStride;        // Row bytes

    VideoFrame() : data(nullptr), width(0), height(0), timestampMs(0), byteStride(0) {}
};

// Configuration for the frame pipeline
struct PipelineConfig {
    int inputWidth;
    int inputHeight;
    int outputWidth;   // Proxy width (e.g., 1280 for 720p)
    int outputHeight;  // Proxy height
    int targetFps;
    bool generateProxy;  // If true, scale down to proxy resolution
};

// Proxy generation result
struct ProxyResult {
    bool success;
    std::string proxyPath;
    std::string errorMessage;

    static ProxyResult ok(const std::string& path) {
        return {true, path, ""};
    }
    static ProxyResult error(const std::string& err) {
        return {false, "", err};
    }
};

// Initialize the frame pipeline
int pipeline_init(const PipelineConfig& config);

// Extract a single frame at the given timestamp (ms) from source file
VideoFrame* pipeline_extract_frame(const std::string& sourcePath, int64_t timestampMs);

// Generate a 720p proxy from a source video
ProxyResult pipeline_generate_proxy(
    const std::string& sourcePath,
    const std::string& outputDir
);

// Get proxy path for a given source path (cached)
std::string pipeline_get_proxy_path(const std::string& sourcePath, const std::string& proxyDir);

// Invalidate cached proxy when source is modified
void pipeline_invalidate_proxy(const std::string& sourcePath);

// Release a VideoFrame
void pipeline_release_frame(VideoFrame* frame);

// Shutdown the pipeline
void pipeline_shutdown();

} // namespace motionforge

// JNI exports
extern "C" {

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeGenerateProxy(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath, jstring joutputDir);

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeInvalidateProxy(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath);

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeGetProxyPath(
    JNIEnv* env, jobject thiz,
    jstring jsourcePath, jstring jproxyDir);

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeInit(
    JNIEnv* env, jobject thiz,
    jint outputWidth, jint outputHeight, jint targetFps);

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_FramePipelineJni_nativeShutdown(JNIEnv* env, jobject thiz);

}
