cmake_minimum_required(VERSION 3.22.1)

project(sticker_codec LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)
set(CMAKE_C_VISIBILITY_PRESET hidden)

# Debug APKs still run the codecs in real time; without optimisation the
# bundled libwebp/libopus interpreters are an order of magnitude slower.
add_compile_options(-O3)

set(THIRD_PARTY_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../../../third_party")

# --- libwebp ---------------------------------------------------------------
set(WEBP_BUILD_ANIM_UTILS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_CWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_DWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_GIF2WEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_IMG2WEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_VWEBP OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_WEBPINFO OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_EXTRAS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_WEBP_JS OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_FUZZTEST OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_WEBPMUX OFF CACHE BOOL "" FORCE)
set(WEBP_BUILD_LIBWEBPMUX ON CACHE BOOL "" FORCE)
set(WEBP_ENABLE_SIMD ON CACHE BOOL "" FORCE)

add_subdirectory(
    "${THIRD_PARTY_DIR}/libwebp"
    "${CMAKE_CURRENT_BINARY_DIR}/libwebp"
    EXCLUDE_FROM_ALL
)

# --- libopus ---------------------------------------------------------------
set(OPUS_BUILD_SHARED_LIBRARY OFF CACHE BOOL "" FORCE)
set(OPUS_BUILD_PROGRAMS OFF CACHE BOOL "" FORCE)
set(OPUS_BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(OPUS_ENABLE_FLOAT_API ON CACHE BOOL "" FORCE)
set(OPUS_INSTALL_PKG_CONFIG_MODULE OFF CACHE BOOL "" FORCE)

add_subdirectory(
    "${THIRD_PARTY_DIR}/opus"
    "${CMAKE_CURRENT_BINARY_DIR}/opus"
    EXCLUDE_FROM_ALL
)

# --- JNI bridge ------------------------------------------------------------
add_library(
    sticker_codec
    SHARED
    sticker_codec_jni.cpp
    ogg_opus_writer.cpp
    ogg_opus_writer.h
)

target_include_directories(
    sticker_codec
    PRIVATE
    "${THIRD_PARTY_DIR}/libwebp/src"
    "${THIRD_PARTY_DIR}/opus/include"
)

target_link_libraries(
    sticker_codec
    webp
    webpdemux
    libwebpmux
    opus
    android
    jnigraphics
    log
)

# Android 15+ devices may use 16 KB memory pages.
target_link_options(sticker_codec PRIVATE "-Wl,-z,max-page-size=16384")

target_compile_options(sticker_codec PRIVATE -Wall -Wextra -Wno-unused-parameter)
