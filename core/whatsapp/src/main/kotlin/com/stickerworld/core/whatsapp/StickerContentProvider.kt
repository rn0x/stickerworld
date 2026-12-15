package com.stickerworld.core.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.content.pm.ApplicationInfo
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.FileNotFoundException

/**
 * Exposes sticker packs to WhatsApp using the official contract. Column names
 * and their order must never change.
 */
class StickerContentProvider : ContentProvider() {
    private var dataSource: StickerProviderDataSource? = null
    private var authority: String = ""
    private val matcher = UriMatcher(UriMatcher.NO_MATCH)

    override fun onCreate(): Boolean {
        val appContext = context ?: return false
        authority = appContext.packageName + WhatsAppStickerSpec.PROVIDER_AUTHORITY_SUFFIX

        matcher.addURI(authority, "metadata", MATCH_METADATA)
        matcher.addURI(authority, "metadata/*", MATCH_METADATA_ID)
        matcher.addURI(authority, "stickers/*", MATCH_STICKERS)
        matcher.addURI(authority, "stickers_asset/*/*", MATCH_STICKERS_ASSET)

        dataSource = resolveDataSource(appContext)
        log("onCreate authority=$authority dataSource=${dataSource != null}")
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val callingUid = Binder.getCallingUid()
        log("query uid=$callingUid uri=$uri")
        enforceWhatsAppCaller()
        return queryInternal(uri)
    }

    private fun queryInternal(uri: Uri): Cursor? {
        val source = dataSource ?: return null
        val appContext = context ?: return null

        val cursor =
            when (matcher.match(uri)) {
                MATCH_METADATA -> metadataCursor(appContext, source, packIdentifier = null)
                MATCH_METADATA_ID -> metadataCursor(appContext, source, uri.lastPathSegment)
                MATCH_STICKERS -> stickersCursor(source, uri.lastPathSegment)
                else -> throw IllegalArgumentException("Unknown URI: $uri")
            }
        cursor.setNotificationUri(appContext.contentResolver, uri)
        log("query result uri=$uri count=${cursor.count}")
        return cursor
    }

    override fun getType(uri: Uri): String? =
        when (matcher.match(uri)) {
            MATCH_METADATA -> "vnd.android.cursor.dir/vnd.$authority.metadata"
            MATCH_METADATA_ID -> "vnd.android.cursor.item/vnd.$authority.metadata"
            MATCH_STICKERS -> "vnd.android.cursor.dir/vnd.$authority.stickers"
            MATCH_STICKERS_ASSET -> mimeTypeFor(uri.lastPathSegment)
            else -> null
        }

    override fun openAssetFile(
        uri: Uri,
        mode: String,
    ): AssetFileDescriptor {
        enforceWhatsAppCaller()
        if (matcher.match(uri) != MATCH_STICKERS_ASSET) {
            throw FileNotFoundException("Unsupported URI: $uri")
        }

        val source = dataSource ?: throw FileNotFoundException("Provider not ready")
        val segments = uri.pathSegments
        if (segments.size != 3) throw FileNotFoundException("Malformed asset URI: $uri")

        val identifier = segments[1]
        val fileName = segments[2]
        val pack = source.findPack(identifier) ?: throw FileNotFoundException("Unknown pack: $identifier")
        val directory = source.packDirectory(identifier) ?: throw FileNotFoundException("Missing pack directory")

        val relativePath =
            when {
                fileName == pack.trayFile -> fileName
                pack.stickers.any { it.fileName == fileName } -> "stickers/$fileName"
                pack.stickers.any { it.soundFileName == fileName } -> "sounds/$fileName"
                else -> throw FileNotFoundException("File is not part of pack $identifier: $fileName")
            }

        val canonicalDirectory = directory.canonicalFile
        val file = File(canonicalDirectory, relativePath).canonicalFile
        val directoryPrefix = canonicalDirectory.path + File.separator
        if (!file.path.startsWith(directoryPrefix) || !file.isFile) {
            throw FileNotFoundException("Illegal asset path: $fileName")
        }

        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        log("openAsset uid=${Binder.getCallingUid()} uri=$uri size=${file.length()}")
        return AssetFileDescriptor(descriptor, 0, file.length())
    }

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = throw UnsupportedOperationException("Sticker packs are read-only")

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Sticker packs are read-only")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = throw UnsupportedOperationException("Sticker packs are read-only")

    private fun metadataCursor(
        appContext: Context,
        source: StickerProviderDataSource,
        packIdentifier: String?,
    ): Cursor {
        val cursor = MatrixCursor(METADATA_COLUMNS)

        if (packIdentifier == null) {
            val identifiers = source.contentIdentifiers()
            identifiers.forEach { identifier ->
                source.findPack(identifier)?.let { pack ->
                    cursor.addRow(metadataRow(appContext, pack))
                }
            }
        } else {
            source.findPack(packIdentifier)?.let { pack ->
                cursor.addRow(metadataRow(appContext, pack))
            }
        }
        return cursor
    }

    private fun metadataRow(
        appContext: Context,
        pack: ProviderPack,
    ): Array<Any> {
        val playStore = "https://play.google.com/store/apps/details?id=${appContext.packageName}"
        return arrayOf(
            pack.identifier,
            pack.name,
            pack.publisher,
            pack.trayFile,
            playStore,
            "",
            "",
            "",
            "",
            "",
            pack.imageDataVersion,
            0,
            if (pack.animated) 1 else 0,
        )
    }

    private fun stickersCursor(
        source: StickerProviderDataSource,
        identifier: String?,
    ): Cursor {
        val cursor = MatrixCursor(STICKER_COLUMNS)
        if (identifier == null) return cursor
        val pack = source.findPack(identifier) ?: return cursor
        pack.stickers.forEach { sticker ->
            cursor.addRow(
                arrayOf(
                    sticker.fileName,
                    sticker.emojis,
                    sticker.accessibilityText?.takeIf(String::isNotBlank),
                    sticker.soundFileName?.takeIf(String::isNotBlank),
                ),
            )
        }
        return cursor
    }

    private fun mimeTypeFor(fileName: String?): String? =
        when (fileName?.substringAfterLast('.', "")?.lowercase()) {
            "webp" -> "image/webp"
            "png" -> "image/png"
            "opus", "ogg" -> "audio/ogg"
            "m4a", "aac" -> "audio/mp4"
            else -> "application/octet-stream"
        }

    private fun enforceWhatsAppCaller() {
        val appContext = context ?: throw SecurityException("Provider has no context")
        val callingUid = Binder.getCallingUid()
        if (callingUid == Process.myUid()) return

        val packages = appContext.packageManager.getPackagesForUid(callingUid)
        val isWhatsApp = packages?.any { it in WhatsAppStickerSpec.WHATSAPP_PACKAGES } == true
        if (!isWhatsApp) {
            log("reject uid=$callingUid packages=${packages?.joinToString()}")
            throw SecurityException("Caller $callingUid is not WhatsApp")
        }
    }

    private fun resolveDataSource(appContext: Context): StickerProviderDataSource =
        testDataSource ?: EntryPointAccessors.fromApplication(
            appContext.applicationContext,
            StickerProviderEntryPoint::class.java,
        ).stickerProviderDataSource()

    private fun log(message: String) {
        val appContext = context ?: return
        val debuggable = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        if (debuggable) {
            Log.d(TAG, message)
        }
    }

    companion object {
        private const val TAG = "StickerProvider"
        private const val MATCH_METADATA = 1
        private const val MATCH_METADATA_ID = 2
        private const val MATCH_STICKERS = 3
        private const val MATCH_STICKERS_ASSET = 4

        val METADATA_COLUMNS =
            arrayOf(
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

        val STICKER_COLUMNS =
            arrayOf(
                "sticker_file_name",
                "sticker_emoji",
                "sticker_accessibility_text",
                "sticker_sound_file_name",
            )

        @VisibleForTesting
        internal var testDataSource: StickerProviderDataSource? = null
    }
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StickerProviderEntryPoint {
    fun stickerProviderDataSource(): StickerProviderDataSource
}
