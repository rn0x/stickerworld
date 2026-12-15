#include "ogg_opus_writer.h"

#include <cstring>

namespace stickerworld {
namespace {

constexpr uint32_t kCrcPolynomial = 0x04c11db7u;
constexpr uint8_t kHeaderBos = 0x02;
constexpr uint8_t kHeaderEos = 0x04;

struct CrcTable {
    uint32_t entries[256];

    CrcTable() {
        for (uint32_t i = 0; i < 256; ++i) {
            uint32_t value = i << 24;
            for (int bit = 0; bit < 8; ++bit) {
                value = (value & 0x80000000u) ? (value << 1) ^ kCrcPolynomial : value << 1;
            }
            entries[i] = value;
        }
    }
};

CrcTable& crcTable() {
    static CrcTable table;
    return table;
}

void appendLe32(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>(value & 0xffu));
    out.push_back(static_cast<uint8_t>((value >> 8) & 0xffu));
    out.push_back(static_cast<uint8_t>((value >> 16) & 0xffu));
    out.push_back(static_cast<uint8_t>((value >> 24) & 0xffu));
}

void appendLe64(std::vector<uint8_t>& out, int64_t value) {
    const uint64_t bits = static_cast<uint64_t>(value);
    for (int shift = 0; shift < 64; shift += 8) {
        out.push_back(static_cast<uint8_t>((bits >> shift) & 0xffu));
    }
}

}  // namespace

uint32_t OggCrc32(const uint8_t* data, size_t length) {
    uint32_t crc = 0;
    const CrcTable& table = crcTable();
    for (size_t i = 0; i < length; ++i) {
        crc = (crc << 8) ^ table.entries[((crc >> 24) ^ data[i]) & 0xffu];
    }
    return crc;
}

OggOpusWriter::OggOpusWriter(uint32_t serial, int32_t pre_skip, int32_t sample_rate)
    : serial_(serial), pre_skip_(pre_skip), sample_rate_(sample_rate) {}

void OggOpusWriter::writeHeaderPage() {
    std::vector<uint8_t> packet;
    packet.reserve(19);
    const char magic[] = "OpusHead";
    packet.insert(packet.end(), magic, magic + 8);
    packet.push_back(1);  // version
    packet.push_back(1);  // mono
    packet.push_back(static_cast<uint8_t>(pre_skip_ & 0xff));
    packet.push_back(static_cast<uint8_t>((pre_skip_ >> 8) & 0xff));
    appendLe32(packet, static_cast<uint32_t>(sample_rate_));
    packet.push_back(0);  // output gain LSB
    packet.push_back(0);  // output gain MSB
    packet.push_back(0);  // channel mapping family

    writePage(kHeaderBos, 0, packet, {static_cast<uint8_t>(packet.size())});
}

void OggOpusWriter::writeTagsPage(const char* vendor) {
    std::vector<uint8_t> packet;
    const char magic[] = "OpusTags";
    packet.insert(packet.end(), magic, magic + 8);
    const size_t vendor_length = std::strlen(vendor);
    appendLe32(packet, static_cast<uint32_t>(vendor_length));
    packet.insert(packet.end(), vendor, vendor + vendor_length);
    appendLe32(packet, 0);  // user comment count

    std::vector<uint8_t> lacing;
    size_t remaining = packet.size();
    while (remaining >= 255) {
        lacing.push_back(255);
        remaining -= 255;
    }
    lacing.push_back(static_cast<uint8_t>(remaining));

    writePage(0, 0, packet, lacing);
}

void OggOpusWriter::writeAudioPage(
    const std::vector<std::vector<uint8_t>>& packets,
    int64_t granule_position,
    bool end_of_stream
) {
    std::vector<uint8_t> payload;
    std::vector<uint8_t> lacing;
    for (const auto& packet : packets) {
        payload.insert(payload.end(), packet.begin(), packet.end());
        size_t remaining = packet.size();
        while (remaining >= 255) {
            lacing.push_back(255);
            remaining -= 255;
        }
        lacing.push_back(static_cast<uint8_t>(remaining));
    }

    writePage(end_of_stream ? kHeaderEos : 0, granule_position, payload, lacing);
}

void OggOpusWriter::writePage(
    uint8_t header_type,
    int64_t granule_position,
    const std::vector<uint8_t>& payload,
    const std::vector<uint8_t>& lacing
) {
    std::vector<uint8_t> page;
    page.reserve(27 + lacing.size() + payload.size());

    const char capture[] = "OggS";
    page.insert(page.end(), capture, capture + 4);
    page.push_back(0);  // stream structure version
    page.push_back(header_type);
    appendLe64(page, granule_position);
    appendLe32(page, serial_);
    appendLe32(page, page_sequence_++);
    appendLe32(page, 0);  // CRC placeholder
    page.push_back(static_cast<uint8_t>(lacing.size()));
    page.insert(page.end(), lacing.begin(), lacing.end());
    page.insert(page.end(), payload.begin(), payload.end());

    const uint32_t crc = OggCrc32(page.data(), page.size());
    page[22] = static_cast<uint8_t>(crc & 0xffu);
    page[23] = static_cast<uint8_t>((crc >> 8) & 0xffu);
    page[24] = static_cast<uint8_t>((crc >> 16) & 0xffu);
    page[25] = static_cast<uint8_t>((crc >> 24) & 0xffu);

    buffer_.insert(buffer_.end(), page.begin(), page.end());
}

}  // namespace stickerworld
