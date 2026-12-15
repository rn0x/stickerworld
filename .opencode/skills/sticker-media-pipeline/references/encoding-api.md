# واجهة الترميز (JNI)

## Kotlin

```kotlin
package com.stickerworld.core.media

interface StickerImageEncoder : AutoCloseable {
    val width: Int
    val height: Int
    fun addFrame(bitmap: android.graphics.Bitmap, timestampMs: Int): Boolean
    fun assemble(): ByteArray
    override fun close()
}

interface StickerSoundEncoder : AutoCloseable {
    fun encode(pcm: ShortArray, sampleCount: Int): Int
    fun finish(): ByteArray
    override fun close()
}

object StickerCodec {
    fun animatedWebp(
        width: Int = 512,
        height: Int = 512,
        quality: Int = 80,
        lossless: Boolean = false,
        loopCount: Int = 0,
    ): StickerImageEncoder

    fun staticWebp(bitmap: android.graphics.Bitmap, quality: Int, lossless: Boolean): ByteArray

    fun opus(bitrate: Int = 32_000, sampleRate: Int = 48_000): StickerSoundEncoder

    fun decodeAnimatedWebp(bytes: ByteArray): List<DecodedFrame>
}

data class DecodedFrame(val bitmap: android.graphics.Bitmap, val durationMs: Int)
```

## JNI (C++)

```cpp
extern "C" JNIEXPORT jlong JNICALL
Java_com_stickerworld_core_media_NativeWebp_nativeCreate(
    JNIEnv*, jobject, jint width, jint height, jint quality, jboolean lossless, jint loop);

extern "C" JNIEXPORT jboolean JNICALL
Java_com_stickerworld_core_media_NativeWebp_nativeAddFrame(
    JNIEnv*, jobject, jlong handle, jobject bitmap, jint timestampMs);

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_stickerworld_core_media_NativeWebp_nativeAssemble(JNIEnv*, jobject, jlong handle);

extern "C" JNIEXPORT void JNICALL
Java_com_stickerworld_core_media_NativeWebp_nativeRelease(JNIEnv*, jobject, jlong handle);
```

- استخدم `AndroidBitmap_lockPixels` لقراءة ARGB.
- انسخ إلى `WebPPicture` مع `WebPPictureImportBGRA` (أو RGBA حسب الترتيب).
- حرّر `WebPPicture` دائمًا.
- أعد `null`/`false` عند فشل التخصيص، ولا ترمِ C++ exception عبر JNI.

## CMake

```cmake
cmake_minimum_required(VERSION 3.22)
project(stickerworld_native)

set(CMAKE_CXX_STANDARD 17)
add_subdirectory(third_party/libwebp EXCLUDE_FROM_ALL)
add_subdirectory(third_party/opus EXCLUDE_FROM_ALL)

add_library(stickerworld SHARED stickerworld.cpp)
target_link_libraries(stickerworld
    android
    log
    jnigraphics
    webp
    webpmux
    opus
)
target_link_options(stickerworld PRIVATE
    "-Wl,-z,max-page-size=16384"
)
```

## قواعد NDK

- `android { ndkVersion = "27.2.12479018" }`.
- `externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }`.
- `abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")`.
- `packaging { jniLibs { useLegacyPackaging = false } }`.
- اختبر `readelf -l` أو Play Console لصفحات 16KB.

## ملكية الذاكرة

| المورد | المالك | الإطلاق |
|---|---|---|
| Bitmap من المصدر | المستدعي | `recycle` بعد الإضافة |
| Bitmap من pool | الـ pool | يُعاد، لا يُدمر |
| مقبض encoder | Kotlin wrapper | `close()` idempotent |
| ByteArray الناتج | المستدعي | GC |
| `WebPPicture` | C++ | `WebPPictureFree` |

## إلغاء

- JNI لا يعرف coroutines. أضف `nativeCancel(handle)` يضبط `atomic<bool>`.
- `addFrame` يفحص العلامة ويعيد `false`.
- `close` بعد الإلغاء يحرّر كل شيء.

## التحقق

```kotlin
val bytes = encoder.assemble()
val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
check(opts.outWidth == 512 && opts.outHeight == 512)
check(bytes.size <= 500 * 1024)
```

> لا تعتمد على `BitmapFactory` لقراءة عدد الإطارات/المدة؛ استخدم `ImageDecoder` أو libwebp.
