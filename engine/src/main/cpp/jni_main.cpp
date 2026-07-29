#include <jni.h>
#include <android/log.h>
#include <string>
#include <memory>
#include <new>

#include "renderer.h"
#include "frame_pipeline.h"
#include "project_manager.h"
#include "shader_manager.h"
#include "memory_pool.h"

#define LOG_TAG "MotionForge.JNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

// Global references to Java objects (held in native code)
namespace {
    std::unique_ptr<motionforge::Renderer> g_renderer;
    std::unique_ptr<motionforge::FramePipeline> g_pipeline;
    std::unique_ptr<motionforge::ProjectManager> g_projectManager;
    std::unique_ptr<motionforge::ShaderManager> g_shaderManager;
    std::unique_ptr<motionforge::MemoryPool> g_memoryPool;
}

extern "C" {

// ===================== Renderer JNI =====================

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_Renderer_nativeInit(JNIEnv* env, jobject thiz) {
    LOGI("JNI: Renderer_nativeInit");
    try {
        auto renderer = std::make_unique<motionforge::Renderer>();
        g_renderer = std::move(renderer);
        return reinterpret_cast<jlong>(g_renderer.get());
    } catch (const std::bad_alloc& e) {
        LOGE("JNI: Renderer init OOM");
        return 0;
    } catch (const std::exception& e) {
        LOGE("JNI: Renderer init error: %s", e.what());
        return 0;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_1engine_Renderer_nativeInitializeGraphics(JNIEnv* env, jobject thiz, jlong nativePtr, jint sdkVersion) {
    if (!nativePtr) return JNI_FALSE;
    auto* renderer = reinterpret_cast<motionforge::Renderer*>(nativePtr);
    bool result = renderer->initializeGraphics(sdkVersion);
    LOGI("JNI: Renderer_initGraphics result=%d", result);
    return result ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_1engine_Renderer_nativeIsVulkanSupported(JNIEnv* env, jobject thiz) {
    bool supported = motionforge::Renderer::isVulkanSupported();
    return supported ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_Renderer_nativeRenderFrame(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* renderer = reinterpret_cast<motionforge::Renderer*>(nativePtr);
    renderer->renderFrame();
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_Renderer_nativeShutdown(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* renderer = reinterpret_cast<motionforge::Renderer*>(nativePtr);
    renderer->shutdown();
    g_renderer.reset();
    LOGI("JNI: Renderer shutdown complete");
}

// ===================== FramePipeline JNI =====================

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_FramePipeline_nativeInit(JNIEnv* env, jobject thiz) {
    LOGI("JNI: FramePipeline_nativeInit");
    try {
        auto pipeline = std::make_unique<motionforge::FramePipeline>();
        g_pipeline = std::move(pipeline);
        return reinterpret_cast<jlong>(g_pipeline.get());
    } catch (const std::bad_alloc& e) {
        LOGE("JNI: FramePipeline OOM");
        return 0;
    }
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_1engine_FramePipeline_nativeGenerateProxy(JNIEnv* env, jobject thiz, jlong nativePtr, jstring jInputUri, jstring jOutputDir) {
    if (!nativePtr) return env->NewStringUTF("");
    auto* pipeline = reinterpret_cast<motionforge::FramePipeline*>(nativePtr);

    const char* inputUri = env->GetStringUTFChars(jInputUri, nullptr);
    const char* outputDir = env->GetStringUTFChars(jOutputDir, nullptr);

    std::string result = pipeline->generateProxy(inputUri, outputDir);

    env->ReleaseStringUTFChars(jInputUri, inputUri);
    env->ReleaseStringUTFChars(jOutputDir, outputDir);

    return env->NewStringUTF(result.c_str());
}

JNIEXPORT jfloat JNICALL
Java_com_motionforge_1engine_FramePipeline_nativeGetProgress(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return 0.0f;
    auto* pipeline = reinterpret_cast<motionforge::FramePipeline*>(nativePtr);
    return pipeline->getProgress();
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_FramePipeline_nativeShutdown(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* pipeline = reinterpret_cast<motionforge::FramePipeline*>(nativePtr);
    pipeline->shutdown();
    g_pipeline.reset();
    LOGI("JNI: FramePipeline shutdown complete");
}

// ===================== ProjectManager JNI =====================

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_ProjectManager_nativeInit(JNIEnv* env, jobject thiz) {
    LOGI("JNI: ProjectManager_nativeInit");
    try {
        auto manager = std::make_unique<motionforge::ProjectManager>();
        g_projectManager = std::move(manager);
        return reinterpret_cast<jlong>(g_projectManager.get());
    } catch (const std::bad_alloc& e) {
        LOGE("JNI: ProjectManager OOM");
        return 0;
    }
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_1engine_ProjectManager_nativeSerialize(JNIEnv* env, jobject thiz, jlong nativePtr, jstring jProjectPath) {
    if (!nativePtr) return env->NewStringUTF("");
    auto* manager = reinterpret_cast<motionforge::ProjectManager*>(nativePtr);
    const char* projectPath = env->GetStringUTFChars(jProjectPath, nullptr);
    std::string result = manager->serializeToFile(projectPath);
    env->ReleaseStringUTFChars(jProjectPath, projectPath);
    return env->NewStringUTF(result.c_str());
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_ProjectManager_nativeDeserialize(JNIEnv* env, jobject thiz, jlong nativePtr, jstring jProjectPath) {
    if (!nativePtr) return 0;
    auto* manager = reinterpret_cast<motionforge::ProjectManager*>(nativePtr);
    const char* projectPath = env->GetStringUTFChars(jProjectPath, nullptr);
    motionforge::ProjectHandle handle = manager->deserializeFromFile(projectPath);
    env->ReleaseStringUTFChars(jProjectPath, projectPath);
    return static_cast<jlong>(handle);
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_ProjectManager_nativeFree(JNIEnv* env, jobject thiz, jlong nativePtr, jlong handle) {
    if (!nativePtr || !handle) return;
    auto* manager = reinterpret_cast<motionforge::ProjectManager*>(nativePtr);
    manager->freeProject(reinterpret_cast<motionforge::ProjectHandle>(handle));
    LOGI("JNI: ProjectManager_free handle=%ld", handle);
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_ProjectManager_nativeShutdown(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* manager = reinterpret_cast<motionforge::ProjectManager*>(nativePtr);
    manager->shutdown();
    g_projectManager.reset();
    LOGI("JNI: ProjectManager shutdown complete");
}

// ===================== ShaderManager JNI =====================

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_ShaderManager_nativeInit(JNIEnv* env, jobject thiz) {
    LOGI("JNI: ShaderManager_nativeInit");
    try {
        auto manager = std::make_unique<motionforge::ShaderManager>();
        g_shaderManager = std::move(manager);
        return reinterpret_cast<jlong>(g_shaderManager.get());
    } catch (const std::bad_alloc& e) {
        LOGE("JNI: ShaderManager OOM");
        return 0;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_1engine_ShaderManager_nativeCompileShader(JNIEnv* env, jobject thiz, jlong nativePtr, jstring jName, jstring jVertexSrc, jstring jFragmentSrc) {
    if (!nativePtr) return JNI_FALSE;
    auto* manager = reinterpret_cast<motionforge::ShaderManager*>(nativePtr);
    const char* name = env->GetStringUTFChars(jName, nullptr);
    const char* vertexSrc = env->GetStringUTFChars(jVertexSrc, nullptr);
    const char* fragmentSrc = env->GetStringUTFChars(jFragmentSrc, nullptr);
    bool result = manager->compileShader(name, vertexSrc, fragmentSrc);
    env->ReleaseStringUTFChars(jName, name);
    env->ReleaseStringUTFChars(jVertexSrc, vertexSrc);
    env->ReleaseStringUTFChars(jFragmentSrc, fragmentSrc);
    return result ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_ShaderManager_nativeShutdown(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* manager = reinterpret_cast<motionforge::ShaderManager*>(nativePtr);
    manager->shutdown();
    g_shaderManager.reset();
    LOGI("JNI: ShaderManager shutdown complete");
}

// ===================== MemoryPool JNI =====================

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_MemoryPool_nativeInit(JNIEnv* env, jobject thiz, jlong maxBytes) {
    LOGI("JNI: MemoryPool_nativeInit maxBytes=%ld", maxBytes);
    try {
        auto pool = std::make_unique<motionforge::MemoryPool>(static_cast<size_t>(maxBytes));
        g_memoryPool = std::move(pool);
        return reinterpret_cast<jlong>(g_memoryPool.get());
    } catch (const std::bad_alloc& e) {
        LOGE("JNI: MemoryPool OOM");
        return 0;
    }
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_1engine_MemoryPool_nativeAllocate(JNIEnv* env, jobject thiz, jlong nativePtr, jlong sizeBytes) {
    if (!nativePtr) return 0;
    auto* pool = reinterpret_cast<motionforge::MemoryPool*>(nativePtr);
    return static_cast<jlong>(pool->allocate(static_cast<size_t>(sizeBytes)));
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_MemoryPool_nativeFree(JNIEnv* env, jobject thiz, jlong nativePtr, jlong handle) {
    if (!nativePtr || !handle) return;
    auto* pool = reinterpret_cast<motionforge::MemoryPool*>(nativePtr);
    pool->free(reinterpret_cast<void*>(static_cast<uintptr_t>(handle)));
}

JNIEXPORT void JNICALL
Java_com_motionforge_1engine_MemoryPool_nativeShutdown(JNIEnv* env, jobject thiz, jlong nativePtr) {
    if (!nativePtr) return;
    auto* pool = reinterpret_cast<motionforge::MemoryPool*>(nativePtr);
    pool->shutdown();
    g_memoryPool.reset();
    LOGI("JNI: MemoryPool shutdown complete");
}

// ===================== JNI_OnLoad =====================

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM* vm, void* reserved) {
    LOGI("MotionForge JNI library loaded — JNI_VERSION_1_6");
    return JNI_VERSION_1_6;
}

} // extern "C"
