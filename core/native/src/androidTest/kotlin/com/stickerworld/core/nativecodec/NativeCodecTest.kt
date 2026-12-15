package com.stickerworld.core.nativecodec

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class NativeCodecTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun frame(offset: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.rgb(108, 77, 246)
        canvas.drawCircle(160f + offset, 256f, 150f, paint)
        paint.color = Color.WHITE
        canvas.drawRect(120f, 220f, 392f, 292f, paint)
        return bitmap
    }

    @Test
    fun staticLosslessRoundTrip() {
        val source = frame(0)
        val webp = NativeCodec.encodeStaticWebp(source, quality = 100, lossless = true)
        assertNotNull(webp)

        val info = NativeCodec.readInfo(webp!!)
        assertNotNull(info)
        assertEquals(512, info!!.width)
        assertEquals(512, info.height)
        assertEquals(1, info.frameCount)
        assertTrue(!info.isAnimated)

        val decoded = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        assertTrue(NativeCodec.decodeStaticToBitmap(webp, decoded))
        assertEquals(source.getPixel(256, 256), decoded.getPixel(256, 256))
        assertEquals(source.getPixel(10, 10), decoded.getPixel(10, 10))
    }

    @Test
    fun staticStickerFitsTheWhatsAppBudget() {
        val webp = NativeCodec.encodeStaticWebp(frame(0), quality = 80, lossless = false)
        assertNotNull(webp)
        assertTrue(webp!!.size <= 100 * 1024)
    }

    @Test
    fun animatedStickerKeepsTimingAndFitsTheBudget() {
        val frameCount = 10
        val frameDurationMs = 80
        val encoder = WebpAnimationEncoder.create(512, 512, quality = 80, method = 4)
        assertNotNull(encoder)

        encoder!!.use { animation ->
            for (index in 0 until frameCount) {
                assertTrue(
                    animation.addFrame(
                        frame(offset = index * 12),
                        timestampMs = index * frameDurationMs,
                    ),
                )
            }
            val webp = animation.assemble()
            assertNotNull(webp)
            assertTrue(webp!!.size <= 500 * 1024)

            val info = NativeCodec.readInfo(webp)
            assertNotNull(info)
            assertEquals(frameCount, info!!.frameCount)
            assertEquals(frameDurationMs, info.minFrameDurationMs)
            assertEquals(frameCount * frameDurationMs, info.durationMs)
            assertTrue(info.isAnimated)

            val decoded = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            assertTrue(NativeCodec.decodeAnimFrame(webp, 0, decoded) >= 0)
            assertTrue(NativeCodec.decodeAnimFrame(webp, frameCount - 1, decoded) >= 0)
        }
    }

    @Test
    fun opusOggIsReadableByThePlatformExtractor() {
        val pcm = ShortArray(OpusOggEncoder.SAMPLE_RATE)
        for (index in pcm.indices) {
            pcm[index] =
                (sin(2.0 * PI * 440.0 * index / OpusOggEncoder.SAMPLE_RATE) * 12_000.0)
                    .toInt()
                    .toShort()
        }

        val ogg = OpusOggEncoder.encode(pcm)
        assertNotNull(ogg)
        assertTrue(ogg!!.size < 1024 * 1024)

        val file = File(context.cacheDir, "opus-test.ogg")
        file.writeBytes(ogg)
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            var mime: String? = null
            var durationUs = 0L
            for (index in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(index)
                val trackMime = format.getString(MediaFormat.KEY_MIME)
                if (trackMime?.startsWith("audio/") == true) {
                    mime = trackMime
                    durationUs = format.getLong(MediaFormat.KEY_DURATION)
                }
            }
            assertEquals("audio/opus", mime)
            assertTrue(durationUs in 900_000..1_100_000)
        } finally {
            extractor.release()
            file.delete()
        }
    }

    @Test
    fun opusRejectsClipsLongerThanTenSeconds() {
        assertNull(OpusOggEncoder.encode(ShortArray(OpusOggEncoder.MAX_SAMPLES + 1)))
    }
}
