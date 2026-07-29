#pragma once

#include <string>
#include <vector>
#include <cstdint>
#include <jni.h>

namespace motionforge {

// Project file format version
constexpr int PROJECT_FORMAT_VERSION = 1;

// Layer types
enum class LayerType {
    Video,
    Image,
    Text,
    Shape
};

// Shape types
enum class ShapeType {
    Rectangle,
    Circle,
    Line
};

// Marker on the timeline
struct Marker {
    int64_t timestampMs;
    std::string label;
    int color; // ARGB int
};

// Layer visibility/lock state
struct LayerState {
    bool visible;
    bool locked;
};

// Abstract base for all layer types
struct Layer {
    std::string id;       // UUID
    LayerType type;
    std::string name;
    int trackIndex;       // 0 = bottom, higher = on top
    int64_t startMs;      // Start time on timeline
    int64_t durationMs;   // Duration on timeline
    LayerState state;
    std::string sourceUri; // For Video/Image layers

    // Text-specific
    std::string textContent;
    std::string fontFamily;
    float fontSize;
    int textColor;        // ARGB

    // Shape-specific
    ShapeType shapeType;
    int fillColor;        // ARGB
    int strokeColor;      // ARGB
    float strokeWidth;
    float cornerRadius;    // For rectangle

    // Common transform (Phase 2)
    // float posX, posY, scaleX, scaleY, rotation;

    Layer() : type(LayerType::Video), trackIndex(0),
              startMs(0), durationMs(0), visible(true), locked(false),
              fontSize(48.0f), textColor(0xFFFFFFFF),
              shapeType(ShapeType::Rectangle),
              fillColor(0xFF000000), strokeColor(0xFFFFFFFF), strokeWidth(0.0f),
              cornerRadius(0.0f) {}
};

// A track is a horizontal lane on the timeline
struct Track {
    std::string id;
    std::string name;
    std::vector<Layer> layers;
    bool visible;
    bool locked;
};

// Project root structure
struct Project {
    int version = PROJECT_FORMAT_VERSION;
    std::string id;           // UUID
    std::string name;
    std::string createdAt;    // ISO-8601
    std::string modifiedAt;
    int width;                // Project resolution
    int height;
    int fps;
    std::vector<Track> tracks;
    std::vector<Marker> markers;
    std::vector<std::string> assetUris; // All media assets referenced
};

// ProjectManager JNI exports
extern "C" {

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeNewProject(
    JNIEnv* env, jobject thiz,
    jstring jname, jint width, jint height, jint fps);

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeSaveProject(
    JNIEnv* env, jobject thiz,
    jstring jfilePath);

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeLoadProject(
    JNIEnv* env, jobject thiz,
    jstring jfilePath);

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeExportToJson(
    JNIEnv* env, jobject thiz);

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeClearProject(
    JNIEnv* env, jobject thiz);

}

} // namespace motionforge
