#include <jni.h>

#include <android/bitmap.h>
#include <android/log.h>
#include <webp/decode.h>
#include <webp/demux.h>
#include <webp/encode.h>
#include <webp/mux.h>
#include <opus.h>

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <cstring>
#include <vector>

#include "ogg_opus_writer.h"

namespace {

constexpr const char* kLogTag = "StickerCodec";
constexpr int kOpusSampleRate = 48000;
constexpr int kOpusFrameSamples = 960;  // 20 ms
constexpr int kMaxSoundSamples = kOpusSampleRate * 10;
constexpr int kMaxPacketBytes = 4000;

struct AnimationEncoderHandle {
    WebPAnimEncoder* encoder;
    WebPConfig config;
    int64_t last_timestamp_ms;
    int64_t last_duration_ms;
    bool has_frames;
    bool assembled;
};

void logError(const char* message) {
    __android_log_print(ANDROID_LOG_ERROR, kLogTag, "%s", message);
}

bool lockBitmap(JNIEnv* env, jobject bitmap, AndroidBitmapInfo* info, void** pixels) {
    if (AndroidBitmap_getInfo(env, bitmap, info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        logError("AndroidBitmap_getInfo failed");
        return false;
    }
    if (info->format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
        logError("Bitmap must be RGBA_8888");
        return false;
    }
    if (AndroidBitmap_lockPixels(env, bitmap, pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        logError("AndroidBitmap_lockPixels failed");
        return false;
    }
    return true;
}

jbyteArray toByteArray(JNIEnv* env, const uint8_t* data, size_t size) {
    if (data == nullptr || size == 0 || size > static_cast<size_t>(INT32_MAX)) {
        return nullptr;
    }
    jbyteArray result = env->NewByteArray(static_cast<jsize>(size));
    if (result != nullptr) {
        env->SetByteArrayRegion(
            result,
            0,
            static_cast<jsize>(size),
            reinterpret_cast<const jbyte*>(data)
        );
    }
    return result;
}

jintArray toIntArray(JNIEnv* env, const std::vector<int32_t>& values) {
    jintArray result = env->NewIntArray(static_cast<jsize>(values.size()));
    if (result != nullptr) {
        env->SetIntArrayRegion(
            result,
            0,
            static_cast<jsize>(values.size()),
            reinterpret_cast<const jint*>(values.data())
        );
    }
    return result;
}

}  // namespace

extern "C" {

JNIEXPORT jbyteArray JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_encodeStaticWebp(
    JNIEnv* env,
    jclass,
    jobject bitmap,
    jint quality,
    jboolean lossless
) {
    AndroidBitmapInfo info;
    void* pixels = nullptr;
    if (!lockBitmap(env, bitmap, &info, &pixels)) {
        return nullptr;
    }

    WebPConfig config;
    if (!WebPConfigInit(&config)) {
        AndroidBitmap_unlockPixels(env, bitmap);
        logError("WebPConfigInit failed");
        return nullptr;
    }
    config.lossless = lossless == JNI_TRUE ? 1 : 0;
    config.quality = static_cast<float>(std::clamp(static_cast<int>(quality), 0, 100));
    config.method = 6;
    config.use_sharp_yuv = 1;
    config.alpha_quality = 100;
    config.alpha_filtering = 2;
    config.alpha_compression = 1;

    WebPPicture picture;
    if (!WebPPictureInit(&picture)) {
        AndroidBitmap_unlockPixels(env, bitmap);
        logError("WebPPictureInit failed");
        return nullptr;
    }
    picture.width = static_cast<int>(info.width);
    picture.height = static_cast<int>(info.height);
    picture.use_argb = 1;
    const int imported = WebPPictureImportRGBA(
        &picture,
        static_cast<const uint8_t*>(pixels),
        static_cast<int>(info.stride)
    );
    AndroidBitmap_unlockPixels(env, bitmap);
    if (!imported) {
        WebPPictureFree(&picture);
        logError("WebPPictureImportRGBA failed");
        return nullptr;
    }

    WebPMemoryWriter writer;
    WebPMemoryWriterInit(&writer);
    picture.writer = WebPMemoryWrite;
    picture.custom_ptr = &writer;

    const int encoded = WebPEncode(&config, &picture);
    WebPPictureFree(&picture);
    if (!encoded || writer.size == 0) {
        WebPMemoryWriterClear(&writer);
        logError("WebP static encoding failed");
        return nullptr;
    }

    jbyteArray result = toByteArray(env, writer.mem, writer.size);
    WebPMemoryWriterClear(&writer);
    return result;
}

JNIEXPORT jintArray JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_getWebpInfo(
    JNIEnv* env,
    jclass,
    jbyteArray data
) {
    const jsize length = env->GetArrayLength(data);
    if (length <= 0) {
        return nullptr;
    }
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) {
        return nullptr;
    }

    std::vector<int32_t> info(6, 0);
    int width = 0;
    int height = 0;
    if (!WebPGetInfo(reinterpret_cast<const uint8_t*>(bytes), static_cast<size_t>(length), &width, &height)) {
        env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
        return nullptr;
    }
    info[0] = width;
    info[1] = height;
    info[2] = 1;

    WebPData webp_data;
    webp_data.bytes = reinterpret_cast<const uint8_t*>(bytes);
    webp_data.size = static_cast<size_t>(length);
    WebPDemuxer* demux = WebPDemux(&webp_data);
    if (demux != nullptr) {
        const int frame_count = static_cast<int>(WebPDemuxGetI(demux, WEBP_FF_FRAME_COUNT));
        const int canvas_width = static_cast<int>(WebPDemuxGetI(demux, WEBP_FF_CANVAS_WIDTH));
        const int canvas_height = static_cast<int>(WebPDemuxGetI(demux, WEBP_FF_CANVAS_HEIGHT));
        const int loop_count = static_cast<int>(WebPDemuxGetI(demux, WEBP_FF_LOOP_COUNT));

        if (canvas_width > 0 && canvas_height > 0) {
            info[0] = canvas_width;
            info[1] = canvas_height;
        }
        info[2] = std::max(frame_count, 1);
        info[3] = loop_count;

        if (frame_count > 1) {
            int64_t duration = 0;
            int32_t min_duration = INT32_MAX;
            WebPIterator iterator;
            if (WebPDemuxGetFrame(demux, 1, &iterator)) {
                do {
                    duration += iterator.duration;
                    min_duration = std::min(min_duration, iterator.duration);
                } while (WebPDemuxNextFrame(&iterator));
                WebPDemuxReleaseIterator(&iterator);
                info[4] = static_cast<int32_t>(duration);
                info[5] = min_duration == INT32_MAX ? 0 : min_duration;
            }
        }
        WebPDemuxDelete(demux);
    }

    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return toIntArray(env, info);
}

JNIEXPORT jboolean JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_decodeStaticToBitmap(
    JNIEnv* env,
    jclass,
    jbyteArray data,
    jobject bitmap
) {
    const jsize length = env->GetArrayLength(data);
    if (length <= 0) {
        return JNI_FALSE;
    }
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) {
        return JNI_FALSE;
    }

    AndroidBitmapInfo info;
    void* pixels = nullptr;
    if (!lockBitmap(env, bitmap, &info, &pixels)) {
        env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
        return JNI_FALSE;
    }

    const uint8_t* decoded = WebPDecodeRGBAInto(
        reinterpret_cast<const uint8_t*>(bytes),
        static_cast<size_t>(length),
        static_cast<uint8_t*>(pixels),
        info.height * info.stride,
        static_cast<int>(info.stride)
    );

    AndroidBitmap_unlockPixels(env, bitmap);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return decoded != nullptr ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_createAnimEncoder(
    JNIEnv*,
    jclass,
    jint width,
    jint height,
    jint loop_count,
    jboolean minimize_size,
    jint quality,
    jint method
) {
    if (width <= 0 || height <= 0) {
        return 0;
    }

    WebPAnimEncoderOptions options;
    if (!WebPAnimEncoderOptionsInit(&options)) {
        logError("WebPAnimEncoderOptionsInit failed");
        return 0;
    }
    options.minimize_size = minimize_size == JNI_TRUE ? 1 : 0;
    options.anim_params.loop_count = loop_count;
    options.anim_params.bgcolor = 0x00000000;  // transparent

    WebPConfig config;
    if (!WebPConfigInit(&config)) {
        logError("WebPConfigInit failed");
        return 0;
    }
    config.lossless = 0;
    config.quality = static_cast<float>(std::clamp(static_cast<int>(quality), 0, 100));
    config.method = std::clamp(static_cast<int>(method), 0, 6);
    // Preserve chroma edges and facial detail instead of smearing them through
    // 4:2:0 subsampling, and keep sticker transparency crisp.
    config.use_sharp_yuv = 1;
    config.alpha_quality = 100;
    config.alpha_filtering = 2;
    config.alpha_compression = 1;
    config.thread_level = 1;

    WebPAnimEncoder* encoder = WebPAnimEncoderNew(width, height, &options);
    if (encoder == nullptr) {
        logError("WebPAnimEncoderNew failed");
        return 0;
    }

    auto* handle = new (std::nothrow) AnimationEncoderHandle{
        encoder,
        config,
        0,
        0,
        false,
        false,
    };
    if (handle == nullptr) {
        WebPAnimEncoderDelete(encoder);
        return 0;
    }
    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT jboolean JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_addAnimFrame(
    JNIEnv* env,
    jclass,
    jlong handle_value,
    jobject bitmap,
    jint timestamp_ms
) {
    auto* handle = reinterpret_cast<AnimationEncoderHandle*>(handle_value);
    if (handle == nullptr || handle->assembled) {
        return JNI_FALSE;
    }

    AndroidBitmapInfo info;
    void* pixels = nullptr;
    if (!lockBitmap(env, bitmap, &info, &pixels)) {
        return JNI_FALSE;
    }

    WebPPicture picture;
    if (!WebPPictureInit(&picture)) {
        AndroidBitmap_unlockPixels(env, bitmap);
        return JNI_FALSE;
    }
    picture.width = static_cast<int>(info.width);
    picture.height = static_cast<int>(info.height);
    picture.use_argb = 1;

    const int imported = WebPPictureImportRGBA(
        &picture,
        static_cast<const uint8_t*>(pixels),
        static_cast<int>(info.stride)
    );
    AndroidBitmap_unlockPixels(env, bitmap);

    if (!imported) {
        WebPPictureFree(&picture);
        logError("WebPPictureImportRGBA failed");
        return JNI_FALSE;
    }

    const int added = WebPAnimEncoderAdd(
        handle->encoder,
        &picture,
        timestamp_ms,
        &handle->config
    );
    WebPPictureFree(&picture);

    if (!added) {
        logError("WebPAnimEncoderAdd failed");
        return JNI_FALSE;
    }

    if (handle->has_frames) {
        handle->last_duration_ms = timestamp_ms - handle->last_timestamp_ms;
    }
    handle->last_timestamp_ms = timestamp_ms;
    handle->has_frames = true;
    return JNI_TRUE;
}

JNIEXPORT jbyteArray JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_assembleAnimEncoder(
    JNIEnv* env,
    jclass,
    jlong handle_value
) {
    auto* handle = reinterpret_cast<AnimationEncoderHandle*>(handle_value);
    if (handle == nullptr || !handle->has_frames) {
        return nullptr;
    }

    if (!handle->assembled) {
        const int64_t end_timestamp = handle->last_timestamp_ms +
            std::max<int64_t>(handle->last_duration_ms, 10);
        // Closing the stream with a null picture fixes the last frame duration.
        WebPAnimEncoderAdd(handle->encoder, nullptr, static_cast<int>(end_timestamp), nullptr);
        handle->assembled = true;
    }

    WebPData data;
    WebPDataInit(&data);
    if (!WebPAnimEncoderAssemble(handle->encoder, &data)) {
        logError("WebPAnimEncoderAssemble failed");
        return nullptr;
    }

    jbyteArray result = toByteArray(env, data.bytes, data.size);
    WebPDataClear(&data);
    return result;
}

JNIEXPORT void JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_releaseAnimEncoder(
    JNIEnv*,
    jclass,
    jlong handle_value
) {
    auto* handle = reinterpret_cast<AnimationEncoderHandle*>(handle_value);
    if (handle == nullptr) {
        return;
    }
    if (handle->encoder != nullptr) {
        WebPAnimEncoderDelete(handle->encoder);
    }
    delete handle;
}

JNIEXPORT jint JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_decodeAnimFrame(
    JNIEnv* env,
    jclass,
    jbyteArray data,
    jint frame_index,
    jobject bitmap
) {
    const jsize length = env->GetArrayLength(data);
    if (length <= 0 || frame_index < 0) {
        return -1;
    }
    jbyte* bytes = env->GetByteArrayElements(data, nullptr);
    if (bytes == nullptr) {
        return -1;
    }

    WebPData webp_data;
    webp_data.bytes = reinterpret_cast<const uint8_t*>(bytes);
    webp_data.size = static_cast<size_t>(length);

    WebPAnimDecoderOptions options;
    if (!WebPAnimDecoderOptionsInit(&options)) {
        env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
        return -1;
    }
    options.color_mode = MODE_RGBA;

    WebPAnimDecoder* decoder = WebPAnimDecoderNew(&webp_data, &options);
    if (decoder == nullptr) {
        env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
        logError("WebPAnimDecoderNew failed");
        return -1;
    }

    AndroidBitmapInfo info;
    void* pixels = nullptr;
    if (!lockBitmap(env, bitmap, &info, &pixels)) {
        WebPAnimDecoderDelete(decoder);
        env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
        return -1;
    }

    jint timestamp = -1;
    int current_index = 0;
    while (WebPAnimDecoderHasMoreFrames(decoder)) {
        uint8_t* frame_pixels = nullptr;
        int frame_timestamp = 0;
        if (!WebPAnimDecoderGetNext(decoder, &frame_pixels, &frame_timestamp)) {
            break;
        }
        if (current_index == frame_index && frame_pixels != nullptr) {
            const size_t row_bytes = std::min<size_t>(
                static_cast<size_t>(info.width) * 4u,
                static_cast<size_t>(info.stride)
            );
            for (int y = 0; y < static_cast<int>(info.height); ++y) {
                std::memcpy(
                    static_cast<uint8_t*>(pixels) + static_cast<size_t>(y) * info.stride,
                    frame_pixels + static_cast<size_t>(y) * info.width * 4u,
                    row_bytes
                );
            }
            timestamp = frame_timestamp;
            break;
        }
        ++current_index;
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    WebPAnimDecoderDelete(decoder);
    env->ReleaseByteArrayElements(data, bytes, JNI_ABORT);
    return timestamp;
}

JNIEXPORT jbyteArray JNICALL
Java_com_stickerworld_core_nativecodec_NativeCodec_encodeOpusOgg(
    JNIEnv* env,
    jclass,
    jshortArray pcm,
    jint sample_rate,
    jint bitrate
) {
    if (sample_rate != kOpusSampleRate) {
        logError("Only 48 kHz mono PCM is supported");
        return nullptr;
    }

    const jsize sample_count = env->GetArrayLength(pcm);
    if (sample_count <= 0 || sample_count > kMaxSoundSamples) {
        return nullptr;
    }

    jshort* samples = env->GetShortArrayElements(pcm, nullptr);
    if (samples == nullptr) {
        return nullptr;
    }

    int error = OPUS_OK;
    OpusEncoder* encoder = opus_encoder_create(
        kOpusSampleRate,
        1,
        OPUS_APPLICATION_AUDIO,
        &error
    );
    if (error != OPUS_OK || encoder == nullptr) {
        env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);
        logError("opus_encoder_create failed");
        return nullptr;
    }
    opus_encoder_ctl(encoder, OPUS_SET_BITRATE(std::max(bitrate, 6000)));
    opus_encoder_ctl(encoder, OPUS_SET_VBR(1));
    opus_encoder_ctl(encoder, OPUS_SET_COMPLEXITY(5));
    opus_encoder_ctl(encoder, OPUS_SET_SIGNAL(OPUS_SIGNAL_MUSIC));

    int lookahead = 0;
    opus_encoder_ctl(encoder, OPUS_GET_LOOKAHEAD(&lookahead));

    const uint32_t serial = static_cast<uint32_t>(
        std::chrono::steady_clock::now().time_since_epoch().count()
    );
    stickerworld::OggOpusWriter writer(serial, lookahead, kOpusSampleRate);
    writer.writeHeaderPage();
    writer.writeTagsPage("StickerWorld");

    std::vector<int16_t> frame(kOpusFrameSamples, 0);
    std::vector<uint8_t> packet(kMaxPacketBytes);
    std::vector<std::vector<uint8_t>> page_packets;
    size_t page_bytes = 0;
    size_t consumed = 0;

    while (consumed < static_cast<size_t>(sample_count)) {
        const size_t take = std::min(
            static_cast<size_t>(kOpusFrameSamples),
            static_cast<size_t>(sample_count) - consumed
        );
        std::memcpy(frame.data(), samples + consumed, take * sizeof(int16_t));
        if (take < static_cast<size_t>(kOpusFrameSamples)) {
            std::memset(
                frame.data() + take,
                0,
                (kOpusFrameSamples - take) * sizeof(int16_t)
            );
        }

        const int encoded = opus_encode(
            encoder,
            frame.data(),
            kOpusFrameSamples,
            packet.data(),
            static_cast<opus_int32>(packet.size())
        );
        if (encoded < 0) {
            opus_encoder_destroy(encoder);
            env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);
            logError("opus_encode failed");
            return nullptr;
        }

        consumed += take;
        page_packets.emplace_back(packet.begin(), packet.begin() + encoded);
        page_bytes += static_cast<size_t>(encoded);

        const bool is_last = consumed >= static_cast<size_t>(sample_count);
        if (page_bytes >= 4000 || is_last) {
            const int64_t granule = static_cast<int64_t>(lookahead) +
                static_cast<int64_t>(consumed);
            writer.writeAudioPage(page_packets, granule, is_last);
            page_packets.clear();
            page_bytes = 0;
        }
    }

    opus_encoder_destroy(encoder);
    env->ReleaseShortArrayElements(pcm, samples, JNI_ABORT);

    const std::vector<uint8_t>& ogg = writer.buffer();
    return toByteArray(env, ogg.data(), ogg.size());
}

}  // extern "C"
