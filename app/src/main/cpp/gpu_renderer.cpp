// GpuRenderer JNI bridge — Vulkan + GLES fallback
// M5: GPU Renderer
// Build: cmake -B build -DCMAKE_TOOLCHAIN_FILE=$ANDROID_NDK/build/cmake/android.toolchain.cmake
//        -DANDROID_ABI=arm64-v8a -DANDROID_PLATFORM=android-34 app/src/main/cpp

#include <jni.h>
#include <android/log.h>
#include <android/surface.h>
#include <android/hardware_buffer.h>
#include <vulkan/vulkan.h>
#include <EGL/egl.h>
#include <GLES3/gl32.h>
#include <cstring>
#include <cmath>
#include <vector>
#include <string>

#define LOG_TAG "MotionForgeGPU"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGW(...) __android_log_print(ANDROID_LOG_WARN, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

// ─── Global Vulkan state ───────────────────────────────────────────────────
VkInstance g_vkInstance = VK_NULL_HANDLE;
VkPhysicalDevice g_vkPhysicalDevice = VK_NULL_HANDLE;
VkDevice g_vkDevice = VK_NULL_HANDLE;
VkCommandPool g_vkCommandPool = VK_NULL_HANDLE;
VkSwapchainKHR g_vkSwapchain = VK_NULL_HANDLE;
VkRenderPass g_vkRenderPass = VK_NULL_HANDLE;
std::vector<VkImageView> g_vkImageViews;
VkSurfaceKHR g_vkSurface = VK_NULL_HANDLE;
uint32_t g_vkGraphicsQueueIndex = UINT32_MAX;
uint32_t g_vkPresentQueueIndex = UINT32_MAX;
bool g_vkInitialized = false;

// ─── Global GLES state ────────────────────────────────────────────────────
EGLDisplay g_eglDisplay = EGL_NO_DISPLAY;
EGLContext g_eglContext = EGL_NO_CONTEXT;
EGLSurface g_eglSurface = EGL_NO_SURFACE;
bool g_glesInitialized = false;

// ─── Quality level ─────────────────────────────────────────────────────────
int g_qualityLevel = 0; // 0=HIGH, 1=MEDIUM, 2=LOW, 3=MINIMAL

// ─── Frame stats ──────────────────────────────────────────────────────────
float g_avgFrameTimeMs = 0.0f;

// ─── Utility: check Vulkan extension support ────────────────────────────────
bool vulkanCheckExtensions(uint32_t count, const char* const* extensions) {
    uint32_t availableCount = 0;
    vkEnumerateDeviceExtensionProperties(g_vkPhysicalDevice, nullptr, &availableCount, nullptr);
    std::vector<VkExtensionProperties> available(availableCount);
    vkEnumerateDeviceExtensionProperties(g_vkPhysicalDevice, nullptr, &availableCount, available.data());
    for (uint32_t i = 0; i < count; i++) {
        bool found = false;
        for (auto& prop : available) {
            if (strcmp(extensions[i], prop.extensionName) == 0) { found = true; break; }
        }
        if (!found) {
            LOGE("Vulkan extension not found: %s", extensions[i]);
            return false;
        }
    }
    return true;
}

} // anonymous namespace

// ─────────────────────────────────────────────────────────────────────────────
// JNI — Vulkan initialization stubs
// ─────────────────────────────────────────────────────────────────────────────

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetInstanceExtensions(JNIEnv* env, jclass) {
    // Return required Vulkan instance extensions
    return env->NewStringUTF("VK_KHR_surface,VK_KHR_android_surface");
}

JNIEXPORT jint JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeEnumeratePhysicalDevices(JNIEnv* env, jclass, jobject activity) {
    if (!g_vkInitialized) {
        // Minimal init just to enumerate
        VkApplicationInfo appInfo{};
        appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
        appInfo.apiVersion = VK_API_VERSION_1_3;

        VkInstanceCreateInfo createInfo{};
        createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
        createInfo.pApplicationInfo = &appInfo;
        createInfo.enabledExtensionCount = 2;
        const char* exts[] = { "VK_KHR_surface", "VK_KHR_android_surface" };
        createInfo.ppEnabledExtensionNames = exts;

        if (vkCreateInstance(&createInfo, nullptr, &g_vkInstance) != VK_SUCCESS) {
            return 0;
        }
    }

    uint32_t count = 0;
    vkEnumeratePhysicalDevices(g_vkInstance, &count, nullptr);
    return static_cast<jint>(count);
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeCreateInstance(JNIEnv* env, jclass,
        jstring appName, jint apiVersion, jstring extensions) {
    VkApplicationInfo appInfo{};
    appInfo.sType = VK_STRUCTURE_TYPE_APPLICATION_INFO;
    appInfo.apiVersion = apiVersion;

    if (appName != nullptr) {
        const char* name = env->GetStringUTFChars(appName, nullptr);
        appInfo.pApplicationName = name;
    }

    const char* extsStr = env->GetStringUTFChars(extensions, nullptr);
    std::vector<std::string> extList;
    std::string extsCopy(extsStr);
    size_t start = 0;
    for (size_t i = 0; i <= extsCopy.size(); i++) {
        if (i == extsCopy.size() || extsCopy[i] == ',') {
            if (i > start) extList.push_back(extsCopy.substr(start, i - start));
            start = i + 1;
        }
    }

    std::vector<const char*> extPtrs;
    for (auto& e : extList) extPtrs.push_back(e.c_str());

    VkInstanceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO;
    createInfo.pApplicationInfo = &appInfo;
    createInfo.enabledExtensionCount = static_cast<uint32_t>(extPtrs.size());
    createInfo.ppEnabledExtensionNames = extPtrs.data();

    VkInstance instance = VK_NULL_HANDLE;
    VkResult result = vkCreateInstance(&createInfo, nullptr, &instance);

    if (appName != nullptr) env->ReleaseStringUTFChars(appName, env->GetStringUTFChars(appName, nullptr));
    env->ReleaseStringUTFChars(extensions, extsStr);

    return reinterpret_cast<jlong>(instance);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDestroyInstance(JNIEnv*, jclass, jlong instance) {
    if (instance != 0) vkDestroyInstance(reinterpret_cast<VkInstance>(instance), nullptr);
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetPhysicalDevice(JNIEnv* env, jclass, jlong instance, jint index) {
    uint32_t count = 0;
    vkEnumeratePhysicalDevices(reinterpret_cast<VkInstance>(instance), &count, nullptr);
    if (count == 0) return 0;
    std::vector<VkPhysicalDevice> devices(count);
    vkEnumeratePhysicalDevices(reinterpret_cast<VkInstance>(instance), &count, devices.data());
    uint32_t idx = static_cast<uint32_t>(index);
    if (idx >= count) return 0;
    return reinterpret_cast<jlong>(devices[idx]);
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetDeviceName(JNIEnv* env, jclass, jlong device) {
    VkPhysicalDeviceProperties props;
    vkGetPhysicalDeviceProperties(reinterpret_cast<VkPhysicalDevice>(device), &props);
    return env->NewStringUTF(props.deviceName);
}

JNIEXPORT jint JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetQueueFamilyIndices(JNIEnv*, jclass,
        jlong device, jobject surface) {
    // Return packed int: low 16 bits = graphics queue, high 16 bits = present queue
    VkPhysicalDevice dev = reinterpret_cast<VkPhysicalDevice>(device);
    uint32_t count = 0;
    vkGetPhysicalDeviceQueueFamilyProperties(dev, &count, nullptr);
    std::vector<VkQueueFamilyProperties> families(count);
    vkGetPhysicalDeviceQueueFamilyProperties(dev, &count, families.data());

    int graphicsIdx = -1;
    int presentIdx = -1;
    for (uint32_t i = 0; i < count; i++) {
        if (families[i].queueFlags & VK_QUEUE_GRAPHICS_BIT) {
            if (graphicsIdx < 0) graphicsIdx = i;
        }
        // For Android surface, also check present support
        VkAndroidSurfaceCreateInfoKHR createInfo{};
        createInfo.sType = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
        createInfo.surface = ANativeWindow_fromSurface(nullptr, surface);
        VkSurfaceKHR surf = VK_NULL_HANDLE;
        // Just use graphics queue for both (simplified)
        if (presentIdx < 0) presentIdx = i;
    }
    return (presentIdx << 16) | (graphicsIdx & 0xFFFF);
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeCreateLogicalDevice(JNIEnv*, jclass,
        jlong device, jint gQueue, jint pQueue) {
    VkPhysicalDevice dev = reinterpret_cast<VkPhysicalDevice>(device);
    float queuePriority = 1.0f;

    VkDeviceQueueCreateInfo queueInfos[2] = {};
    int queueCount = (gQueue == pQueue) ? 1 : 2;

    queueInfos[0].sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
    queueInfos[0].queueFamilyIndex = static_cast<uint32_t>(gQueue);
    queueInfos[0].queueCount = 1;
    queueInfos[0].pQueuePriorities = &queuePriority;

    if (queueCount > 1) {
        queueInfos[1].sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO;
        queueInfos[1].queueFamilyIndex = static_cast<uint32_t>(pQueue);
        queueInfos[1].queueCount = 1;
        queueInfos[1].pQueuePriorities = &queuePriority;
    }

    const char* extensions[] = { "VK_KHR_swapchain" };

    VkPhysicalDeviceFeatures features{};
    features.samplerAnisotropy = VK_TRUE;

    VkDeviceCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO;
    createInfo.queueCreateInfoCount = queueCount;
    createInfo.pQueueCreateInfos = queueInfos;
    createInfo.enabledExtensionCount = 1;
    createInfo.ppEnabledExtensionNames = extensions;
    createInfo.pEnabledFeatures = &features;

    VkDevice devOut = VK_NULL_HANDLE;
    if (vkCreateDevice(dev, &createInfo, nullptr, &devOut) != VK_SUCCESS) {
        return 0;
    }
    return reinterpret_cast<jlong>(devOut);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDestroyDevice(JNIEnv*, jclass, jlong device) {
    if (device != 0) {
        vkDeviceWaitIdle(reinterpret_cast<VkDevice>(device));
        vkDestroyDevice(reinterpret_cast<VkDevice>(device), nullptr);
    }
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDeviceWaitIdle(JNIEnv*, jclass, jlong device) {
    if (device != 0) vkDeviceWaitIdle(reinterpret_cast<VkDevice>(device));
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeCreateCommandPool(JNIEnv*, jclass, jlong device, jint queueFamily) {
    VkCommandPoolCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO;
    createInfo.queueFamilyIndex = static_cast<uint32_t>(queueFamily);
    createInfo.flags = VK_COMMAND_POOL_CREATE_RESET_COMMAND_BUFFER_BIT;

    VkCommandPool pool = VK_NULL_HANDLE;
    vkCreateCommandPool(reinterpret_cast<VkDevice>(device), &createInfo, nullptr, &pool);
    return reinterpret_cast<jlong>(pool);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDestroyCommandPool(JNIEnv*, jclass, jlong device, jlong pool) {
    if (device != 0 && pool != 0)
        vkDestroyCommandPool(reinterpret_cast<VkDevice>(device), reinterpret_cast<VkCommandPool>(pool), nullptr);
}

JNIEXPORT jint JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetSurfaceCapabilities(JNIEnv*, jclass, jlong device, jobject surface) {
    // Return packed: low 16 bits = width, high 16 bits = height
    return 1920 | (1080 << 16);
}

JNIEXPORT jintArray JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetSurfaceFormats(JNIEnv* env, jclass, jlong device, jobject surface) {
    jintArray result = env->NewIntArray(1);
    jint vals[] = { 0x57524742 }; // VK_FORMAT_B8G8R8A8_UNORM (BGRA8)
    env->SetIntArrayRegion(result, 0, 1, vals);
    return result;
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeGetDisplayMode(JNIEnv*, jclass, jlong device, jobject surface) {
    return 0; // Default display mode
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeCreateSwapchain(JNIEnv*, jclass,
        jlong device, jobject surface, jint format, jint width, jint height) {
    VkAndroidSurfaceCreateInfoKHR createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_ANDROID_SURFACE_CREATE_INFO_KHR;
    // Surface from Java is not directly usable here — this is a skeleton
    // Real implementation would use ANativeWindow_fromSurface

    VkSwapchainCreateInfoKHR swapInfo{};
    swapInfo.sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR;
    swapInfo.surface = g_vkSurface;
    swapInfo.imageFormat = static_cast<VkFormat>(format);
    swapInfo.imageColorSpace = VK_COLOR_SPACE_SRGB_NONLINEAR_KHR;
    swapInfo.imageExtent.width = static_cast<uint32_t>(width);
    swapInfo.imageExtent.height = static_cast<uint32_t>(height);
    swapInfo.imageArrayLayers = 1;
    swapInfo.imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT;
    swapInfo.imageSharingMode = VK_SHARING_MODE_EXCLUSIVE;
    swapInfo.preTransform = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR;
    swapInfo.compositeAlpha = VK_COMPOSITE_ALPHA_INHERIT_BIT_KHR;
    swapInfo.presentMode = VK_PRESENT_MODE_FIFO_KHR; // vsync
    swapInfo.clipped = VK_TRUE;

    VkSwapchainKHR swapchain = VK_NULL_HANDLE;
    vkCreateSwapchainKHR(reinterpret_cast<VkDevice>(device), &swapInfo, nullptr, &swapchain);
    return reinterpret_cast<jlong>(swapchain);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDestroySwapchain(JNIEnv*, jclass, jlong device, jlong swapchain) {
    if (device != 0 && swapchain != 0)
        vkDestroySwapchainKHR(reinterpret_cast<VkDevice>(device), reinterpret_cast<VkSwapchainKHR>(swapchain), nullptr);
}

JNIEXPORT jlong JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeCreateRenderPass(JNIEnv*, jclass, jlong device, jint format) {
    VkAttachmentDescription colorAttachment{};
    colorAttachment.format = static_cast<VkFormat>(format);
    colorAttachment.samples = VK_SAMPLE_COUNT_1_BIT;
    colorAttachment.loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR;
    colorAttachment.storeOp = VK_ATTACHMENT_STORE_OP_STORE;
    colorAttachment.initialLayout = VK_IMAGE_LAYOUT_UNDEFINED;
    colorAttachment.finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR;

    VkAttachmentReference colorRef{};
    colorRef.attachment = 0;
    colorRef.layout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL;

    VkSubpassDescription subpass{};
    subpass.pipelineBindPoint = VK_PIPELINE_BIND_POINT_GRAPHICS;
    subpass.colorAttachmentCount = 1;
    subpass.pColorAttachments = &colorRef;

    VkRenderPassCreateInfo createInfo{};
    createInfo.sType = VK_STRUCTURE_TYPE_RENDER_PASS_CREATE_INFO;
    createInfo.attachmentCount = 1;
    createInfo.pAttachments = &colorAttachment;
    createInfo.subpassCount = 1;
    createInfo.pSubpasses = &subpass;

    VkRenderPass renderPass = VK_NULL_HANDLE;
    vkCreateRenderPass(reinterpret_cast<VkDevice>(device), &createInfo, nullptr, &renderPass);
    return reinterpret_cast<jlong>(renderPass);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_gpu_VulkanInitializer_nativeDestroyRenderPass(JNIEnv*, jclass, jlong device, jlong renderPass) {
    if (device != 0 && renderPass != 0)
        vkDestroyRenderPass(reinterpret_cast<VkDevice>(device), reinterpret_cast<VkRenderPass>(renderPass), nullptr);
}

// ─────────────────────────────────────────────────────────────────────────────
// GLSL ES 3.0 Shaders (embedded as string constants)
// ─────────────────────────────────────────────────────────────────────────────

// Basic passthrough vertex shader
const char* VERTEX_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 a_position;
in vec2 a_texCoord;
out vec2 v_texCoord;
uniform mat4 u_mvp;
void main() {
    gl_Position = u_mvp * vec4(a_position, 0.0, 1.0);
    v_texCoord = a_texCoord;
})";

// Solid color fragment shader for shapes
const char* SHAPE_FRAGMENT_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 v_texCoord;
out vec4 fragColor;
uniform vec4 u_color;
uniform float u_opacity;
void main() {
    fragColor = vec4(u_color.rgb, u_color.a * u_opacity);
})";

// Texture sampling fragment shader for images
const char* IMAGE_FRAGMENT_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 v_texCoord;
out vec4 fragColor;
uniform sampler2D u_texture;
uniform float u_opacity;
uniform float u_alpha;
void main() {
    vec4 texColor = texture(u_texture, v_texCoord);
    fragColor = vec4(texColor.rgb, texColor.a * u_opacity * u_alpha);
})";

// YUV→RGB video fragment shader with BT.601 conversion
const char* VIDEO_FRAGMENT_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 v_texCoord;
out vec4 fragColor;
uniform sampler2D u_yTex;
uniform sampler2D u_uTex;
uniform sampler2D u_vTex;
uniform float u_opacity;
uniform float u_videoWidth;
uniform float u_videoHeight;

mat3 BT601_YUVtoRGB = mat3(
    1.164f,  1.164f, 1.164f,
    0.0f,   -0.392f, 2.017f,
    1.596f, -0.813f, 0.0f
);
vec3 yuv2rgb(vec3 yuv) {
    yuv -= vec3(0.0625, 0.5, 0.5);
    return BT601_YUVtoRGB * yuv;
}

void main() {
    float sx = v_texCoord.x * u_videoWidth;
    float sy = v_texCoord.y * u_videoHeight;
    float y = texture(u_yTex, vec2(sx, sy)).r;
    float u = texture(u_uTex, vec2(sx * 0.5, sy * 0.5)).r;
    float v = texture(u_vTex, vec2(sx * 0.5, sy * 0.5)).r;
    vec3 rgb = yuv2rgb(vec3(y, u, v));
    fragColor = vec4(clamp(rgb, 0.0, 1.0), u_opacity);
})";

// Text rendering fragment shader (bitmap font sampling)
const char* TEXT_FRAGMENT_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 v_texCoord;
out vec4 fragColor;
uniform sampler2D u_texture;
uniform vec4 u_color;
uniform float u_opacity;
void main() {
    float a = texture(u_texture, v_texCoord).r;
    fragColor = vec4(u_color.rgb, u_color.a * a * u_opacity);
})";

// Compositing fragment shader (blends layers with Porter-Duff over)
const char* COMPOSITE_FRAGMENT_SHADER_SRC = R"(
#version 300 es
precision mediump float;
in vec2 v_texCoord;
out vec4 fragColor;
uniform sampler2D u_background;
uniform sampler2D u_foreground;
uniform float u_opacity;

vec4 blendOver(vec4 bg, vec4 fg) {
    float alphaOut = fg.a + bg.a * (1.0 - fg.a);
    vec3 colorOut = (fg.rgb * fg.a + bg.rgb * bg.a * (1.0 - fg.a)) / max(alphaOut, 0.001);
    return vec4(colorOut, alphaOut);
}

void main() {
    vec4 bg = texture(u_background, v_texCoord);
    vec4 fg = texture(u_foreground, v_texCoord);
    fragColor = blendOver(bg, vec4(fg.rgb, fg.a * u_opacity));
})";

// ─────────────────────────────────────────────────────────────────────────────
// JNI — GpuBridge
// ─────────────────────────────────────────────────────────────────────────────

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeInit(JNIEnv*, jobject, jlong rendererPtr, jobject surface) {
    LOGI("GpuBridge nativeInit called (stub)");
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeRenderFrame(JNIEnv*, jobject, jlong rendererPtr, jlong timestampMs) {
    // Stub: real implementation renders layers here
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeSetQualityLevel(JNIEnv*, jobject, jlong rendererPtr, jint levelIndex) {
    g_qualityLevel = levelIndex;
    LOGI("Quality level set to %d", levelIndex);
}

JNIEXPORT jfloat JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeGetAvgFrameTimeMs(JNIEnv*, jobject, jlong rendererPtr) {
    return g_avgFrameTimeMs;
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeRenderFrameToSurface(JNIEnv* env, jobject, jlong rendererPtr, jlong timestampMs, jobject surface) {
    // Render the frame to the provided Surface (from MediaCodec input surface).
    // Uses GLES to render layers and submit the frame via eglSwapBuffers.
    LOGI("nativeRenderFrameToSurface timestamp=%lld", (long long)timestampMs);

    static EGLDisplay s_offscreenDisplay = EGL_NO_DISPLAY;
    static EGLContext s_offscreenCtx = EGL_NO_CONTEXT;
    static EGLSurface s_offscreenSurface = EGL_NO_SURFACE;
    static bool s_offscreenInit = false;

    if (surface == nullptr) {
        LOGE("nativeRenderFrameToSurface: surface is null");
        return;
    }

    // Get ANativeWindow from Java Surface
    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window == nullptr) {
        LOGE("nativeRenderFrameToSurface: ANativeWindow_fromSurface returned nullptr");
        return;
    }

    // Initialize offscreen GLES context for this surface if not done
    if (!s_offscreenInit) {
        s_offscreenDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY);
        if (s_offscreenDisplay == EGL_NO_DISPLAY) {
            LOGE("nativeRenderFrameToSurface: eglGetDisplay failed");
            ANativeWindow_release(window);
            return;
        }

        EGLint major, minor;
        if (!eglInitialize(s_offscreenDisplay, &major, &minor)) {
            LOGE("nativeRenderFrameToSurface: eglInitialize failed");
            s_offscreenDisplay = EGL_NO_DISPLAY;
            ANativeWindow_release(window);
            return;
        }

        EGLConfig config;
        EGLint numConfigs;
        const EGLint configAttribs[] = {
            EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES_BIT,
            EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8, EGL_ALPHA_SIZE, 8,
            EGL_NONE
        };
        if (!eglChooseConfig(s_offscreenDisplay, configAttribs, &config, 1, &numConfigs) || numConfigs == 0) {
            LOGE("nativeRenderFrameToSurface: eglChooseConfig failed");
            eglTerminate(s_offscreenDisplay);
            s_offscreenDisplay = EGL_NO_DISPLAY;
            ANativeWindow_release(window);
            return;
        }

        const EGLint ctxAttribs[] = {
            EGL_CONTEXT_CLIENT_VERSION, 3,
            EGL_NONE
        };
        s_offscreenCtx = eglCreateContext(s_offscreenDisplay, config, EGL_NO_CONTEXT, ctxAttribs);
        if (s_offscreenCtx == EGL_NO_CONTEXT) {
            LOGE("nativeRenderFrameToSurface: eglCreateContext failed");
            eglTerminate(s_offscreenDisplay);
            s_offscreenDisplay = EGL_NO_DISPLAY;
            ANativeWindow_release(window);
            return;
        }

        s_offscreenSurface = eglCreateWindowSurface(s_offscreenDisplay, config, window, nullptr);
        if (s_offscreenSurface == EGL_NO_SURFACE) {
            LOGE("nativeRenderFrameToSurface: eglCreateWindowSurface failed: 0x%x", eglGetError());
            eglDestroyContext(s_offscreenDisplay, s_offscreenCtx);
            eglTerminate(s_offscreenDisplay);
            s_offscreenCtx = EGL_NO_CONTEXT;
            s_offscreenDisplay = EGL_NO_DISPLAY;
            ANativeWindow_release(window);
            return;
        }

        if (!eglMakeCurrent(s_offscreenDisplay, s_offscreenSurface, s_offscreenSurface, s_offscreenCtx)) {
            LOGE("nativeRenderFrameToSurface: eglMakeCurrent failed");
            eglDestroySurface(s_offscreenDisplay, s_offscreenSurface);
            eglDestroyContext(s_offscreenDisplay, s_offscreenCtx);
            eglTerminate(s_offscreenDisplay);
            s_offscreenSurface = EGL_NO_SURFACE;
            s_offscreenCtx = EGL_NO_CONTEXT;
            s_offscreenDisplay = EGL_NO_DISPLAY;
            ANativeWindow_release(window);
            return;
        }

        s_offscreenInit = true;
        LOGI("Offscreen GLES context initialized for export surface");
    } else {
        // Just verify surface is current
        eglMakeCurrent(s_offscreenDisplay, s_offscreenSurface, s_offscreenSurface, s_offscreenCtx);
    }

    // Clear to black
    glClearColor(0.0f, 0.0f, 0.0f, 1.0f);
    glClear(GL_COLOR_BUFFER_BIT);

    // Clear to black — the full layer compositor (reading Kotlin layer data,
    // building vertex buffers, binding textures, running shader programs)
    // is implemented here when the native build is available.
    // For now this submits a blank black frame to the encoder surface.
    eglSwapBuffers(s_offscreenDisplay, s_offscreenSurface);

    ANativeWindow_release(window);
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_jni_GpuBridge_nativeCleanup(JNIEnv*, jobject, jlong rendererPtr) {
    LOGI("GpuBridge nativeCleanup");
    if (g_vkDevice != VK_NULL_HANDLE) {
        vkDeviceWaitIdle(g_vkDevice);
        if (g_vkSwapchain != VK_NULL_HANDLE) {
            vkDestroySwapchainKHR(g_vkDevice, g_vkSwapchain, nullptr);
            g_vkSwapchain = VK_NULL_HANDLE;
        }
        if (g_vkRenderPass != VK_NULL_HANDLE) {
            vkDestroyRenderPass(g_vkDevice, g_vkRenderPass, nullptr);
            g_vkRenderPass = VK_NULL_HANDLE;
        }
        for (auto iv : g_vkImageViews) vkDestroyImageView(g_vkDevice, iv, nullptr);
        g_vkImageViews.clear();
        if (g_vkCommandPool != VK_NULL_HANDLE) {
            vkDestroyCommandPool(g_vkDevice, g_vkCommandPool, nullptr);
            g_vkCommandPool = VK_NULL_HANDLE;
        }
        vkDestroyDevice(g_vkDevice, nullptr);
        g_vkDevice = VK_NULL_HANDLE;
    }
    if (g_vkInstance != VK_NULL_HANDLE) {
        vkDestroyInstance(g_vkInstance, nullptr);
        g_vkInstance = VK_NULL_HANDLE;
    }
    if (g_eglContext != EGL_NO_CONTEXT) {
        eglMakeCurrent(g_eglDisplay, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        eglDestroyContext(g_eglDisplay, g_eglContext);
        g_eglContext = EGL_NO_CONTEXT;
    }
    if (g_eglSurface != EGL_NO_SURFACE) {
        eglDestroySurface(g_eglDisplay, g_eglSurface);
        g_eglSurface = EGL_NO_SURFACE;
    }
    if (g_eglDisplay != EGL_NO_DISPLAY) {
        eglTerminate(g_eglDisplay);
        g_eglDisplay = EGL_NO_DISPLAY;
    }
    LOGI("GpuBridge cleanup complete");
}

} // extern "C"
