cmake_minimum_required(VERSION 3.18.1)

project("motionforge_gpu")

# Require NDK r29+ for Vulkan 1.3 support
set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# Source files
set(GPU_SOURCES
    gpu_renderer.cpp
)

add_library(motionforge_gpu SHARED ${GPU_SOURCES})

# Link Vulkan on API 29+ (Android 10+)
if(ANDROID_PLATFORM_LEVEL GREATER_EQUAL 29)
    find_library(vulkan_lib vulkan)
    if(vulkan_lib)
        target_link_libraries(motionforge_gpu ${vulkan_lib})
    endif()
endif()

# Link EGL and GLES for fallback renderer
find_library(egl_lib EGL)
find_library(gles_lib GLESv3)
if(egl_lib AND gles_lib)
    target_link_libraries(motionforge_gpu ${egl_lib} ${gles_lib})
endif()

# Link log library
target_link_libraries(motionforge_gpu log)

# Include paths
target_include_directories(motionforge_gpu PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}
)
