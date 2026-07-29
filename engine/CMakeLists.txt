cmake_minimum_required(VERSION 3.22.1)

project(motionforge_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Detect Vulkan
find_package(Vulkan REQUIRED)

# SHADERC for SPIR-V compilation
find_program(SHADERC_NOMC shaderc_combined
    HINTS $ENV{VULKAN_SDK}/bin $ENV{ANDROID_NDK_HOME}/../shaderc
    RESULT_VARIABLE SHADERC_FOUND)

# Sources
set(ENGINE_SOURCES
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/jni_main.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/frame_pipeline.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/renderer.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/shader_manager.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/memory_pool.cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp/project_manager.cpp
)

add_library(motionforge_engine SHARED ${ENGINE_SOURCES})

target_include_directories(motionforge_engine PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/cpp
    ${CMAKE_CURRENT_SOURCE_DIR}/src/main/headers
)

target_link_libraries(motionforge_engine
    android
    log
    EGL
    GLESv3
    vulkan
    # FFmpeg libraries (linked at app level via ffmpeg-kit)
)

# Build info
target_compile_definitions(motionforge_engine PRIVATE
    -DANDROID
    -DMOTIONFORGE_ENGINE_VERSION=1
    -DMEILI_USE_VULKAN=1
)

# Debug symbols
set_target_properties(motionforge_engine PROPERTIES
    DEBUG_POSTFIX ""
    CMAKE_BUILD_TYPE Release
)
