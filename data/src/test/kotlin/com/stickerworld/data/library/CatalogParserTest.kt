package com.stickerworld.data.library

import com.stickerworld.domain.PackCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogParserTest {
    private val valid =
        """
        {
          "schema": 1,
          "updatedAt": "2026-12-15T12:00:00Z",
          "categories": ["FUNNY", "TEXT", "ISLAMIC", "LOVE", "OTHER"],
          "packs": [
            {
              "id": "tom-and-jerry",
              "version": 2,
              "name": "tom and jerry",
              "publisher": "Sticker World",
              "category": "FUNNY",
              "animated": true,
              "hasSound": false,
              "stickerCount": 26,
              "bytes": 3234567,
              "cover": "library/covers/tom-and-jerry.png",
              "file": "stkpack/tom-and-jerry.stkpack",
              "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
            }
          ]
        }
        """.trimIndent().encodeToByteArray()

    @Test
    fun `valid catalog resolves urls and category`() {
        val packs = CatalogParser.parse(valid, "https://stickerworld.i8x.net/")
        assertEquals(1, packs?.size)
        val pack = packs?.single()
        assertEquals("tom-and-jerry", pack?.id)
        assertEquals(PackCategory.FUNNY, pack?.category)
        assertEquals(
            "https://stickerworld.i8x.net/library/covers/tom-and-jerry.png?v=2",
            pack?.coverUrl,
        )
        assertEquals(
            "https://stickerworld.i8x.net/stkpack/tom-and-jerry.stkpack?v=2",
            pack?.downloadUrl,
        )
    }

    @Test
    fun `other category is supported`() {
        val other = String(valid).replace("\"category\": \"FUNNY\"", "\"category\": \"OTHER\"")
        val pack = CatalogParser.parse(other.encodeToByteArray(), "https://stickerworld.i8x.net")?.single()
        assertEquals(PackCategory.OTHER, pack?.category)
    }

    @Test
    fun `rejects path traversal in file paths`() {
        val tampered =
            String(valid).replace(
                "stkpack/tom-and-jerry.stkpack",
                "../private/admin.json",
            )
        assertNull(CatalogParser.parse(tampered.encodeToByteArray(), "https://stickerworld.i8x.net"))
    }

    @Test
    fun `rejects malformed checksum and duplicate ids`() {
        val badSha = String(valid).replace("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "xyz")
        assertNull(CatalogParser.parse(badSha.encodeToByteArray(), "https://stickerworld.i8x.net"))
        val duplicate =
            String(valid).replace(
                "\"packs\": [",
                "\"packs\": [${String(valid).substringAfter("\"packs\": [").substringBeforeLast("]")},",
            )
        assertNull(CatalogParser.parse(duplicate.encodeToByteArray(), "https://stickerworld.i8x.net"))
    }

    @Test
    fun `rejects unknown schema`() {
        val badSchema = String(valid).replace("\"schema\": 1", "\"schema\": 2")
        assertNull(CatalogParser.parse(badSchema.encodeToByteArray(), "https://stickerworld.i8x.net"))
    }
}
