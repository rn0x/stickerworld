#ifndef STICKER_WORLD_OGG_OPUS_WRITER_H
#define STICKER_WORLD_OGG_OPUS_WRITER_H

#include <cstddef>
#include <cstdint>
#include <vector>

namespace stickerworld {

// Minimal Ogg Opus muxer: writes OpusHead, OpusTags and one audio stream.
// Only what WhatsApp needs for sticker sounds; no chained streams, no
// metadata beyond the vendor string.
class OggOpusWriter {
public:
    OggOpusWriter(uint32_t serial, int32_t pre_skip, int32_t sample_rate);

    void writeHeaderPage();
    void writeTagsPage(const char* vendor);
    void writeAudioPage(
        const std::vector<std::vector<uint8_t>>& packets,
        int64_t granule_position,
        bool end_of_stream
    );

    const std::vector<uint8_t>& buffer() const { return buffer_; }

private:
    void writePage(
        uint8_t header_type,
        int64_t granule_position,
        const std::vector<uint8_t>& payload,
        const std::vector<uint8_t>& lacing
    );

    std::vector<uint8_t> buffer_;
    uint32_t serial_;
    uint32_t page_sequence_ = 0;
    int32_t pre_skip_;
    int32_t sample_rate_;
};

uint32_t OggCrc32(const uint8_t* data, size_t length);

}  // namespace stickerworld

#endif  // STICKER_WORLD_OGG_OPUS_WRITER_H
