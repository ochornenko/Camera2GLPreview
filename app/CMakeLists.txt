# For more information about using CMake with Android Studio, read the
# documentation: https://d.android.com/studio/projects/add-native-code.html

# Sets the minimum version of CMake required to build the native library.

cmake_minimum_required(VERSION 3.22.1)

set(CMAKE_CXX_STANDARD 14)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

set(SRC_DIR src/main/cpp)

# Locate glslc inside the active Android NDK
find_program(GLSLC_EXECUTABLE glslc
    HINTS
        "${ANDROID_NDK}/shader-tools/${ANDROID_HOST_TAG}"
        "${ANDROID_NDK}/shader-tools"
)

if(NOT GLSLC_EXECUTABLE)
    message(FATAL_ERROR "glslc compiler not found! Verify your NDK installation or specify its location.")
endif()

# Define the source folder and target assets folder
set(SHADER_SRC_DIR "${CMAKE_CURRENT_SOURCE_DIR}/src/main/shaders")
set(SHADER_OUT_DIR "${CMAKE_CURRENT_SOURCE_DIR}/src/main/assets/shaders")

# Create the output directory if it doesn't exist yet
file(MAKE_DIRECTORY ${SHADER_OUT_DIR})

# Find all graphics shaders in your shader directory
file(GLOB GRAPHICS_SHADERS
        "${SHADER_SRC_DIR}/*.vert"
        "${SHADER_SRC_DIR}/*.frag")

set(SPV_OUTPUT_FILES "")

# Loop through and set up a custom command for each shader
foreach(SHADER_PATH ${GRAPHICS_SHADERS})
    get_filename_component(SHADER_NAME ${SHADER_PATH} NAME)
    set(SPV_PATH "${SHADER_OUT_DIR}/${SHADER_NAME}.spv")
    # Each ABI builds in parallel into the same assets folder, so write a private
    # file and rename it into place atomically.
    set(SPV_TMP_PATH "${SPV_PATH}.${ANDROID_ABI}.tmp")

    add_custom_command(
        OUTPUT ${SPV_PATH}
        COMMAND ${GLSLC_EXECUTABLE} -O ${SHADER_PATH} -o ${SPV_TMP_PATH}
        COMMAND ${CMAKE_COMMAND} -E rename ${SPV_TMP_PATH} ${SPV_PATH}
        DEPENDS ${SHADER_PATH}
        COMMENT "Vulkan Compiling Shader: ${SHADER_NAME} -> SPIR-V"
    )
    list(APPEND SPV_OUTPUT_FILES ${SPV_PATH})
endforeach()

# Create a target for the shaders
add_custom_target(CompileShaders DEPENDS ${SPV_OUTPUT_FILES})

# Creates and names a library, sets it as either STATIC
# or SHARED, and provides the relative paths to its source code.
# You can define multiple libraries, and CMake builds them for you.
# Gradle automatically packages shared libraries with your APK.

add_library( # Sets the name of the library.
        media-lib

        # Sets the library as a shared library.
        SHARED

        # Provides a relative path to your source file(s).
        ${SRC_DIR}/VideoRenderer.cpp
        ${SRC_DIR}/VideoRendererContext.cpp
        ${SRC_DIR}/VideoRendererJNI.cpp
        ${SRC_DIR}/CommonUtils.cpp
        ${SRC_DIR}/GLUtils.cpp
        ${SRC_DIR}/GLVideoRendererYUV420.cpp
        ${SRC_DIR}/GLVideoRendererYUV420Filter.cpp
        ${SRC_DIR}/VKUtils.cpp
        ${SRC_DIR}/VKVideoRendererYUV420.cpp)

# Searches for a specified prebuilt library and stores the path as a
# variable. Because CMake includes system libraries in the search path by
# default, you only need to specify the name of the public NDK library
# you want to add. CMake verifies that the library exists before
# completing its build.

find_library( # Sets the name of the path variable.
        log-lib

        # Specifies the name of the NDK library that
        # you want CMake to locate.
        log)

find_library( # Sets the name of the path variable.
        GLESv2-lib

        # Specifies the name of the NDK library that
        # you want CMake to locate.
        GLESv2)

# Specifies libraries CMake should link to your target library. You
# can link multiple libraries, such as libraries you define in this
# build script, prebuilt third-party libraries, or system libraries.

target_link_libraries( # Specifies the target library.
        media-lib
        android
        vulkan
        ${log-lib}
        ${GLESv2-lib})

add_dependencies(media-lib CompileShaders)
