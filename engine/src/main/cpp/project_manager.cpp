#include "project_manager.h"
#include <android/log.h>
#include <string>
#include <sstream>
#include <fstream>
#include <cstring>

#define LOG_TAG "MotionForge.Project"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace motionforge {

static Project s_currentProject;
static std::string s_projectPath;

// Generate a simple UUID-like string
std::string generate_id() {
    static const char* hex = "0123456789abcdef";
    std::string id;
    id.reserve(36);
    for (int i = 0; i < 36; i++) {
        if (i == 8 || i == 13 || i == 18 || i == 23) {
            id += '-';
        } else if (i == 14) {
            id += '4'; // Version 4
        } else if (i == 19) {
            id += hex[(rand() % 4) + 8]; // Variant
        } else {
            id += hex[rand() % 16];
        }
    }
    return id;
}

std::string get_current_iso_time() {
    time_t now = time(nullptr);
    char buf[32];
    strftime(buf, sizeof(buf), "%Y-%m-%dT%H:%M:%SZ", gmtime(&now));
    return std::string(buf);
}

} // namespace motionforge

extern "C" {

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeNewProject(
    JNIEnv* env, jobject thiz,
    jstring jname, jint width, jint height, jint fps) {

    using namespace motionforge;

    const char* name = env->GetStringUTFChars(jname, nullptr);

    s_currentProject = Project();
    s_currentProject.id = generate_id();
    s_currentProject.name = name ? std::string(name) : "Untitled";
    s_currentProject.width = static_cast<int>(width);
    s_currentProject.height = static_cast<int>(height);
    s_currentProject.fps = static_cast<int>(fps);
    s_currentProject.createdAt = get_current_iso_time();
    s_currentProject.modifiedAt = s_currentProject.createdAt;

    // Add a default track
    Track defaultTrack;
    defaultTrack.id = generate_id();
    defaultTrack.name = "Track 1";
    defaultTrack.visible = true;
    defaultTrack.locked = false;
    s_currentProject.tracks.push_back(defaultTrack);

    env->ReleaseStringUTFChars(jname, name);

    LOGI("Created new project: id=%s, name=%s, %dx%d @%d fps",
         s_currentProject.id.c_str(),
         s_currentProject.name.c_str(),
         s_currentProject.width,
         s_currentProject.height,
         s_currentProject.fps);

    return env->NewStringUTF(s_currentProject.id.c_str());
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeSaveProject(
    JNIEnv* env, jobject thiz,
    jstring jfilePath) {

    const char* filePath = env->GetStringUTFChars(jfilePath, nullptr);
    if (!filePath) {
        return env->NewStringUTF("ERROR: null file path");
    }

    LOGI("Saving project to: %s", filePath);

    // Serialize to JSON manually (no external JSON library dependency)
    // In production, use kotlinx.serialization via JNI call to Kotlin
    std::ostringstream json;
    json << "{";
    json << "\"version\":" << s_currentProject.version << ",";
    json << "\"id\":\"" << s_currentProject.id << "\",";
    json << "\"name\":\"" << s_currentProject.name << "\",";
    json << "\"width\":" << s_currentProject.width << ",";
    json << "\"height\":" << s_currentProject.height << ",";
    json << "\"fps\":" << s_currentProject.fps << ",";
    json << "\"createdAt\":\"" << s_currentProject.createdAt << "\",";
    json << "\"modifiedAt\":\"" << get_current_iso_time() << "\",";
    json << "\"trackCount\":" << s_currentProject.tracks.size() << ",";
    json << "\"markerCount\":" << s_currentProject.markers.size();
    json << "}";

    std::ofstream ofs(filePath);
    if (!ofs.is_open()) {
        LOGE("Failed to open file for writing: %s", filePath);
        env->ReleaseStringUTFChars(jfilePath, filePath);
        return env->NewStringUTF("ERROR: cannot write file");
    }

    ofs << json.str();
    ofs.close();

    s_projectPath = filePath;
    env->ReleaseStringUTFChars(jfilePath, filePath);

    LOGI("Project saved successfully");
    return env->NewStringUTF(s_projectPath.c_str());
}

JNIEXPORT jboolean JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeLoadProject(
    JNIEnv* env, jobject thiz,
    jstring jfilePath) {

    const char* filePath = env->GetStringUTFChars(jfilePath, nullptr);
    if (!filePath) {
        return JNI_FALSE;
    }

    LOGI("Loading project from: %s", filePath);

    std::ifstream ifs(filePath);
    if (!ifs.is_open()) {
        LOGE("Failed to open file: %s", filePath);
        env->ReleaseStringUTFChars(jfilePath, filePath);
        return JNI_FALSE;
    }

    std::stringstream buffer;
    buffer << ifs.rdbuf();
    std::string content = buffer.str();
    ifs.close();

    // In production, parse JSON here using a proper JSON library or
    // delegate to Kotlin's kotlinx.serialization via JNI callback.
    // For now, we just validate it's valid-looking JSON.
    if (content.find("\"version\"") == std::string::npos) {
        LOGE("Invalid project file format");
        env->ReleaseStringUTFChars(jfilePath, filePath);
        return JNI_FALSE;
    }

    s_projectPath = filePath;
    env->ReleaseStringUTFChars(jfilePath, filePath);

    LOGI("Project loaded successfully");
    return JNI_TRUE;
}

JNIEXPORT jstring JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeExportToJson(
    JNIEnv* env, jobject thiz) {

    std::ostringstream json;
    json << "{";
    json << "\"version\":" << s_currentProject.version << ",";
    json << "\"id\":\"" << s_currentProject.id << "\",";
    json << "\"name\":\"" << s_currentProject.name << "\",";
    json << "\"width\":" << s_currentProject.width << ",";
    json << "\"height\":" << s_currentProject.height << ",";
    json << "\"fps\":" << s_currentProject.fps;
    json << "}";

    return env->NewStringUTF(json.str().c_str());
}

JNIEXPORT void JNICALL
Java_com_motionforge_core_1engine_ProjectManagerJni_nativeClearProject(
    JNIEnv* env, jobject thiz) {
    s_currentProject = Project();
    s_projectPath.clear();
    LOGI("Project cleared");
}

}
