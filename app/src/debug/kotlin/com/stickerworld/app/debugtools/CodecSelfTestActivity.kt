package com.stickerworld.app.debugtools

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.stickerworld.core.designsystem.theme.StickerWorldTheme
import com.stickerworld.core.media.StickerSoundEncoder
import com.stickerworld.core.model.AppResult
import com.stickerworld.core.model.StickerTransform
import com.stickerworld.core.nativecodec.NativeCodec
import com.stickerworld.core.nativecodec.OpusOggEncoder
import com.stickerworld.core.nativecodec.WebpAnimationEncoder
import com.stickerworld.core.packformat.PackArchive
import com.stickerworld.core.packformat.PackReadResult
import com.stickerworld.core.whatsapp.WhatsAppGateway
import com.stickerworld.core.whatsapp.WhatsAppPack
import com.stickerworld.domain.AnimatedSource
import com.stickerworld.domain.AnimatedStickerBuilder
import com.stickerworld.domain.NewSticker
import com.stickerworld.domain.PackRepository
import com.stickerworld.domain.PackTransfer
import com.stickerworld.domain.SoundImporter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.sin

/**
 * Debug-only harness. Runs the native codec checks on the device and prints a
 * report to logcat, without needing an installable instrumentation APK.
 * Not part of release builds.
 */
@AndroidEntryPoint
class CodecSelfTestActivity : ComponentActivity() {
    @Inject
    lateinit var whatsAppGateway: WhatsAppGateway

    @Inject
    lateinit var packRepository: PackRepository

    @Inject
    lateinit var packTransfer: PackTransfer

    @Inject
    lateinit var animatedStickerBuilder: AnimatedStickerBuilder

    @Inject
    lateinit var soundImporter: SoundImporter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            StickerWorldTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SelfTestScreen()
                }
            }
        }
    }

    @Composable
    private fun SelfTestScreen() {
        var report by remember { mutableStateOf("Running codec self-test…") }

        LaunchedEffect(Unit) {
            report = withContext(Dispatchers.IO) { runSelfTest() }
            Log.i(LOG_TAG, report)
            if (intent?.getBooleanExtra(EXTRA_LAUNCH_WHATSAPP, false) == true) {
                launchWhatsApp()
            }
        }

        SelectionContainer {
            Text(
                text = report,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    @Suppress("LongMethod") // One report of independent on-device checks.
    private fun runSelfTest(): String {
        val results = mutableListOf<String>()
        results +=
            check("static round-trip") {
                val source = drawFrame(0)
                val webp =
                    NativeCodec.encodeStaticWebp(source, quality = 100, lossless = true)
                        ?: error("static encode returned null")
                val info = NativeCodec.readInfo(webp) ?: error("no info")
                require(info.width == 512 && info.height == 512) { "dimensions ${info.width}x${info.height}" }
                require(info.frameCount == 1) { "frameCount=${info.frameCount}" }
                val decoded = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                require(NativeCodec.decodeStaticToBitmap(webp, decoded)) { "decode failed" }
                require(decoded.getPixel(256, 256) == source.getPixel(256, 256)) { "pixel mismatch" }
                "${webp.size} bytes"
            }

        results +=
            check("static budget") {
                val webp =
                    NativeCodec.encodeStaticWebp(drawFrame(0), quality = 80, lossless = false)
                        ?: error("static encode returned null")
                require(webp.size <= 100 * 1024) { "size ${webp.size}" }
                "${webp.size} bytes"
            }

        results +=
            check("animated budget & timing") {
                val frameCount = 10
                val frameDuration = 80
                val encoder =
                    WebpAnimationEncoder.create(512, 512, quality = 80, method = 4)
                        ?: error("encoder creation failed")
                val webp =
                    encoder.use { animation ->
                        repeat(frameCount) { index ->
                            require(animation.addFrame(drawFrame(index * 12), index * frameDuration)) {
                                "addFrame $index failed"
                            }
                        }
                        animation.assemble() ?: error("assemble failed")
                    }
                require(webp.size <= 500 * 1024) { "size ${webp.size}" }
                val info = NativeCodec.readInfo(webp) ?: error("no info")
                require(info.frameCount == frameCount) { "frames=${info.frameCount}" }
                require(info.durationMs == frameCount * frameDuration) { "duration=${info.durationMs}" }
                require(info.minFrameDurationMs == frameDuration) { "minFrame=${info.minFrameDurationMs}" }
                "${webp.size} bytes, ${info.frameCount} frames, ${info.durationMs} ms"
            }

        results +=
            check("provider contract") {
                val authority = "$packageName.stickercontentprovider"
                val metadataUri = Uri.parse("content://$authority/metadata")
                contentResolver.query(metadataUri, null, null, null, null)
                    ?.use { cursor ->
                        require(cursor.moveToFirst()) { "no packs" }
                        val expectedColumns =
                            listOf(
                                "sticker_pack_identifier",
                                "sticker_pack_name",
                                "sticker_pack_publisher",
                                "sticker_pack_icon",
                                "android_play_store_link",
                                "ios_app_download_link",
                                "sticker_pack_publisher_email",
                                "sticker_pack_publisher_website",
                                "sticker_pack_privacy_policy_website",
                                "sticker_pack_license_agreement_website",
                                "image_data_version",
                                "whatsapp_will_not_cache_stickers",
                                "animated_sticker_pack",
                            )
                        require(cursor.columnNames.toList() == expectedColumns) {
                            "metadata columns=${cursor.columnNames.toList()}"
                        }
                        val identifier = cursor.getString(0)
                        val trayName = cursor.getString(3)
                        val iconUri = Uri.parse("content://$authority/stickers_asset/$identifier/$trayName")
                        val iconBytes =
                            contentResolver.openInputStream(iconUri)?.use { it.readBytes() }
                                ?: error("icon unreadable")
                        require(iconBytes.isNotEmpty()) { "icon empty" }
                        require(contentResolver.getType(iconUri) == "image/png") {
                            "icon type=${contentResolver.getType(iconUri)}"
                        }

                        val stickersUri = Uri.parse("content://$authority/stickers/$identifier")
                        val stickerCount =
                            contentResolver.query(stickersUri, null, null, null, null)
                                ?.use { stickers ->
                                    val expectedStickerColumns =
                                        listOf(
                                            "sticker_file_name",
                                            "sticker_emoji",
                                            "sticker_accessibility_text",
                                            "sticker_sound_file_name",
                                        )
                                    require(stickers.columnNames.toList() == expectedStickerColumns) {
                                        "sticker columns=${stickers.columnNames.toList()}"
                                    }
                                    var count = 0
                                    while (stickers.moveToNext()) {
                                        val fileName = stickers.getString(0)
                                        require(fileName.endsWith(".webp")) { "bad file name $fileName" }
                                        val assetUri =
                                            Uri.parse(
                                                "content://$authority/stickers_asset/$identifier/$fileName",
                                            )
                                        val bytes =
                                            contentResolver.openInputStream(assetUri)
                                                ?.use { it.readBytes() }
                                                ?: error("sticker unreadable: $fileName")
                                        val bitmap =
                                            android.graphics.BitmapFactory.decodeByteArray(
                                                bytes,
                                                0,
                                                bytes.size,
                                            ) ?: error("sticker not decodable: $fileName")
                                        require(bitmap.width == 512 && bitmap.height == 512) {
                                            "sticker size ${bitmap.width}x${bitmap.height}"
                                        }
                                        bitmap.recycle()

                                        if (!stickers.isNull(3)) {
                                            val soundName = stickers.getString(3)
                                            val soundUri =
                                                Uri.parse(
                                                    "content://$authority/stickers_asset/$identifier/$soundName",
                                                )
                                            val soundBytes =
                                                contentResolver.openInputStream(soundUri)
                                                    ?.use { it.readBytes() }
                                                    ?: error("sound unreadable: $soundName")
                                            val isOgg =
                                                soundBytes.size > 4 && soundBytes[0] == 'O'.code.toByte()
                                            val isM4a =
                                                soundBytes.size > 12 &&
                                                    String(soundBytes, 4, 4, Charsets.ISO_8859_1) == "ftyp"
                                            require(isOgg || isM4a) { "bad sound: $soundName" }
                                        }
                                        count++
                                    }
                                    count
                                }
                                ?: error("stickers query failed")

                        require(stickerCount >= 3) { "only $stickerCount stickers" }
                        "identifier=$identifier stickers=$stickerCount icon=${iconBytes.size}B"
                    }
                    ?: error("metadata query returned null")
            }

        results +=
            check("sticker sound") {
                val pcm = ShortArray(OpusOggEncoder.SAMPLE_RATE)
                for (index in pcm.indices) {
                    pcm[index] =
                        (sin(2.0 * PI * 440.0 * index / OpusOggEncoder.SAMPLE_RATE) * 12_000.0)
                            .toInt()
                            .toShort()
                }
                val bytes = StickerSoundEncoder.encode(pcm) ?: error("sound encode returned null")
                require(bytes.size < 1024 * 1024) { "size ${bytes.size}" }
                val isOgg = String(bytes, 0, 4, Charsets.ISO_8859_1) == "OggS"
                val text = String(bytes, Charsets.ISO_8859_1)
                require(isOgg || !text.contains("edts")) { "edit list present" }

                val file = File(cacheDir, if (isOgg) "sound-self-test.opus" else "sound-self-test.m4a")
                file.writeBytes(bytes)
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
                    require(mime != null) { "no audio track" }
                    require(durationUs in 900_000..1_100_000) { "duration=$durationUs" }
                    "${bytes.size} bytes, $mime, ${durationUs / 1000} ms"
                } finally {
                    extractor.release()
                    file.delete()
                }
            }

        results +=
            check("sound sticker artwork") {
                val animation =
                    com.stickerworld.core.nativecodec.WebpAnimationEncoder.create(
                        width = 512,
                        height = 512,
                        minimizeSize = true,
                        quality = 82,
                        method = 4,
                    ) ?: error("artwork encoder unavailable")
                var frames = 0
                animation.use { encoder ->
                    repeat(com.stickerworld.core.media.SoundStickerArtwork.FRAME_COUNT) { index ->
                        val bitmap =
                            com.stickerworld.core.media.SoundStickerArtwork.renderFrame(
                                title = "ملصقات صوتية",
                                author = "عالم الملصقات",
                                brand = "عالم الملصقات",
                                phase = index * 0.52f,
                            )
                        require(bitmap.width == 512 && bitmap.height == 512) {
                            "artwork ${bitmap.width}x${bitmap.height}"
                        }
                        try {
                            if (encoder.addFrame(bitmap, index * 80)) frames++
                        } finally {
                            bitmap.recycle()
                        }
                    }
                    val webp = encoder.assemble() ?: error("artwork encode failed")
                    require(webp.size <= 500 * 1024) { "artwork ${webp.size} bytes" }
                    require(frames == com.stickerworld.core.media.SoundStickerArtwork.FRAME_COUNT) {
                        "frames=$frames"
                    }
                    val external = getExternalFilesDir(null) ?: cacheDir
                    File(external, "sound-artwork.webp").writeBytes(webp)
                    "${webp.size} bytes, $frames frames"
                }
            }

        results +=
            check("pack export") {
                val packs = runBlocking { packRepository.observePacks().first() }
                val pack =
                    packs.firstOrNull { it.stickerCount >= 3 }
                        ?: error("no pack with at least 3 stickers")
                val exported = runBlocking { packTransfer.export(pack.id, "1.0.0") }
                val file =
                    when (val result = exported) {
                        is AppResult.Success -> result.value
                        is AppResult.Failure -> {
                            val cause = (result.error as? com.stickerworld.core.model.AppError.Storage)?.cause
                            error("export failed: ${cause?.javaClass?.simpleName}: ${cause?.message}")
                        }
                    }
                try {
                    require(file.length() > 0) { "empty archive" }
                    val read = PackArchive.read(file)
                    require(read is PackReadResult.Success) { "invalid archive: $read" }
                    "${file.length()} bytes"
                } finally {
                    file.delete()
                }
            }

        results +=
            check("opus extractor") {
                val pcm = ShortArray(OpusOggEncoder.SAMPLE_RATE)
                for (index in pcm.indices) {
                    pcm[index] =
                        (sin(2.0 * PI * 440.0 * index / OpusOggEncoder.SAMPLE_RATE) * 12_000.0)
                            .toInt()
                            .toShort()
                }
                val ogg = OpusOggEncoder.encode(pcm) ?: error("opus encode returned null")
                require(ogg.size < 1024 * 1024) { "size ${ogg.size}" }

                val file = File(cacheDir, "self-test.ogg")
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
                    require(mime == "audio/opus") { "mime=$mime" }
                    require(durationUs in 900_000..1_100_000) { "duration=$durationUs" }
                    "${ogg.size} bytes, $mime, ${durationUs / 1000} ms"
                } finally {
                    extractor.release()
                    file.delete()
                }
            }

        results +=
            check("video with sound") {
                val path = intent?.getStringExtra(EXTRA_VIDEO_PATH) ?: DEFAULT_VIDEO_PATH
                val file = File(path)
                require(file.isFile) { "missing video $path" }
                val uri = Uri.fromFile(file).toString()
                val built =
                    runBlocking {
                        when (
                            val result =
                                animatedStickerBuilder.build(
                                    uri = uri,
                                    source = AnimatedSource.VIDEO,
                                    transform =
                                        StickerTransform(
                                            userScale = 1f,
                                            offsetX = 0f,
                                            offsetY = 0f,
                                            displaySizePx = 512,
                                        ),
                                )
                        ) {
                            is AppResult.Success -> result.value
                            is AppResult.Failure -> error("build failed: ${result.error}")
                        }
                    }
                require(built.frameCount > 1) { "frames=${built.frameCount}" }
                require(built.durationMs <= AnimatedStickerBuilder.MAX_DURATION_MS) {
                    "duration=${built.durationMs} exceeds the 7 s cap"
                }
                require(built.webpBytes.size <= 500 * 1024) { "webp=${built.webpBytes.size}" }

                val sound =
                    runBlocking {
                        when (
                            val result =
                                soundImporter.import(uri, built.durationMs.toInt().coerceAtLeast(500))
                        ) {
                            is AppResult.Success -> result.value
                            is AppResult.Failure -> error("sound failed: ${result.error}")
                        }
                    }
                require(sound.oggBytes.size <= 1024 * 1024) { "sound=${sound.oggBytes.size}" }
                val isOgg = String(sound.oggBytes, 0, 4, Charsets.ISO_8859_1) == "OggS"
                val isM4a =
                    sound.oggBytes.size > 12 &&
                        String(sound.oggBytes, 4, 4, Charsets.ISO_8859_1) == "ftyp"
                require(isOgg || isM4a) { "sound is neither Opus nor M4A" }
                require(isOgg || !String(sound.oggBytes, Charsets.ISO_8859_1).contains("edts")) {
                    "edit list present"
                }

                val external = getExternalFilesDir(null) ?: cacheDir
                val soundName = if (isOgg) "video-sound.opus" else "video-sound.m4a"
                File(external, soundName).writeBytes(sound.oggBytes)
                File(external, "video-sticker.webp").writeBytes(built.webpBytes)

                val packId =
                    runBlocking {
                        (
                            packRepository.createPack(
                                "Self-test video",
                                "عالم الملصقات",
                                animated = true,
                            ) as? AppResult.Success
                        )?.value
                    } ?: error("pack create failed")
                try {
                    val sticker =
                        NewSticker(
                            webpBytes = built.webpBytes,
                            soundOggBytes = sound.oggBytes,
                            width = 512,
                            height = 512,
                            durationMs = built.durationMs,
                            frameCount = built.frameCount,
                            emojis = "🎬",
                            accessibilityText = "Self-test video",
                        )
                    val added = runBlocking { packRepository.addSticker(packId, sticker) }
                    require(added is AppResult.Success) { "add failed: $added" }
                    val detail = runBlocking { packRepository.observePack(packId).first() }
                    val saved = detail?.stickers?.firstOrNull() ?: error("no saved sticker")
                    require(
                        saved.soundFileName?.endsWith(".m4a") == true ||
                            saved.soundFileName?.endsWith(".opus") == true,
                    ) {
                        "stored sound=${saved.soundFileName}"
                    }
                } finally {
                    runBlocking { packRepository.deletePack(packId) }
                }

                "frames=${built.frameCount} ms=${built.durationMs} " +
                    "webp=${built.webpBytes.size}B sound=${sound.oggBytes.size}B"
            }

        results +=
            check("cancel animation quickly") {
                val path = intent?.getStringExtra(EXTRA_VIDEO_PATH) ?: DEFAULT_VIDEO_PATH
                val file = File(path)
                require(file.isFile) { "missing video $path" }
                val started = android.os.SystemClock.elapsedRealtime()
                val result =
                    runBlocking {
                        animatedStickerBuilder.build(
                            uri = Uri.fromFile(file).toString(),
                            source = AnimatedSource.VIDEO,
                            transform = StickerTransform(1f, 0f, 0f, 512),
                        ) { progress ->
                            if (progress > 0.01f) {
                                throw kotlinx.coroutines.CancellationException("self-test cancel")
                            }
                        }
                    }
                val elapsed = android.os.SystemClock.elapsedRealtime() - started
                require(result is AppResult.Failure) { "cancel did not abort: $result" }
                require(elapsed < 5_000) { "cancel took ${elapsed}ms" }
                "stopped in ${elapsed}ms"
            }

        val failures = results.count { it.startsWith("FAIL") }
        return buildString {
            appendLine(if (failures == 0) "SELF-TEST PASS" else "SELF-TEST FAIL ($failures)")
            appendLine()
            results.forEach { appendLine(it) }
        }
    }

    private fun check(
        name: String,
        block: () -> String,
    ): String =
        try {
            "PASS  $name: ${block()}"
        } catch (error: Throwable) {
            "FAIL  $name: ${error.message}"
        }

    private fun drawFrame(offset: Int): Bitmap {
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

    private fun launchWhatsApp() {
        lifecycleScope.launch {
            val row =
                withContext(Dispatchers.IO) {
                    val authority = "$packageName.stickercontentprovider"
                    val metadataUri = Uri.parse("content://$authority/metadata")
                    contentResolver.query(metadataUri, null, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            cursor.getString(0) to cursor.getString(1)
                        } else {
                            null
                        }
                    }
                } ?: return@launch

            val intent =
                whatsAppGateway.createAddIntent(
                    WhatsAppPack(
                        identifier = row.first,
                        name = row.second,
                        authority = whatsAppGateway.providerAuthority(),
                    ),
                )
            if (intent != null) {
                startActivityForResult(intent, WHATSAPP_REQUEST_CODE)
                Log.i(LOG_TAG, "launchWhatsApp intent id=${row.first} name=${row.second}")
            } else {
                Log.i(LOG_TAG, "launchWhatsApp no target")
            }
        }
    }

    private companion object {
        const val LOG_TAG = "CodecSelfTest"
        const val EXTRA_LAUNCH_WHATSAPP = "launchWhatsApp"
        const val EXTRA_VIDEO_PATH = "videoPath"
        const val DEFAULT_VIDEO_PATH = "/data/local/tmp/stw_test.mp4"
        const val WHATSAPP_REQUEST_CODE = 4321
    }
}
