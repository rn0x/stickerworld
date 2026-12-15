package com.stickerworld.core.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.stickerworld.core.stickerspec.WhatsAppStickerSpec
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

interface WhatsAppGateway {
    fun installedTargets(): List<WhatsAppTarget>

    fun providerAuthority(): String

    /**
     * Intent to launch from an Activity (via startActivityForResult) so WhatsApp
     * can verify the calling package. A null [target] uses the first installed
     * app; a pack is added to one app at a time, so callers with several
     * installed apps must pass the user's choice.
     */
    fun createAddIntent(
        pack: WhatsAppPack,
        target: WhatsAppTarget? = null,
    ): Intent?

    fun addPack(pack: WhatsAppPack): Boolean

    /** True when the installed WhatsApp understands the sticker sound column. */
    fun supportsSoundStickers(): Boolean

    fun checkWhitelist(
        authority: String,
        identifier: String,
    ): WhitelistStatus
}

@Singleton
class DefaultWhatsAppGateway
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : WhatsAppGateway {
        override fun installedTargets(): List<WhatsAppTarget> =
            WhatsAppTarget.entries.filter { target ->
                runCatching {
                    context.packageManager.getPackageInfo(target.packageName, 0)
                }.isSuccess
            }

        override fun providerAuthority(): String = context.packageName + WhatsAppStickerSpec.PROVIDER_AUTHORITY_SUFFIX

        override fun createAddIntent(
            pack: WhatsAppPack,
            target: WhatsAppTarget?,
        ): Intent? {
            val chosen = target ?: installedTargets().firstOrNull() ?: return null
            return Intent(WhatsAppStickerSpec.ACTION_ENABLE_STICKER_PACK).apply {
                setPackage(chosen.packageName)
                putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_ID, pack.identifier)
                putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_AUTHORITY, pack.authority)
                putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_NAME, pack.name)
            }
        }

        override fun addPack(pack: WhatsAppPack): Boolean {
            for (target in installedTargets()) {
                val intent =
                    Intent(WhatsAppStickerSpec.ACTION_ENABLE_STICKER_PACK).apply {
                        setPackage(target.packageName)
                        putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_ID, pack.identifier)
                        putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_AUTHORITY, pack.authority)
                        putExtra(WhatsAppStickerSpec.EXTRA_STICKER_PACK_NAME, pack.name)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                val resolved = context.packageManager.resolveActivity(intent, 0)
                if (resolved != null && runCatching { context.startActivity(intent) }.isSuccess) {
                    return true
                }
            }
            return false
        }

        override fun supportsSoundStickers(): Boolean {
            for (target in installedTargets()) {
                val version =
                    runCatching {
                        context.packageManager.getPackageInfo(target.packageName, 0).versionName
                    }.getOrNull() ?: continue
                val encoded = encodeVersion(version)
                if (encoded != null && encoded >= WhatsAppStickerSpec.MIN_WHATSAPP_WITH_SOUND) {
                    return true
                }
            }
            return false
        }

        override fun checkWhitelist(
            authority: String,
            identifier: String,
        ): WhitelistStatus {
            for (target in installedTargets()) {
                val uri =
                    Uri.parse(
                        "content://${target.whitelistAuthority}/${WhatsAppStickerSpec.WHITELIST_PATH_IS_WHITELISTED}",
                    )
                        .buildUpon()
                        .appendQueryParameter("authority", authority)
                        .appendQueryParameter("identifier", identifier)
                        .build()

                val result =
                    runCatching {
                        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val column = cursor.getColumnIndex(WhatsAppStickerSpec.WHITELIST_COLUMN_RESULT)
                                if (column >= 0 && !cursor.isNull(column)) cursor.getInt(column) else null
                            } else {
                                null
                            }
                        }
                    }.getOrNull()

                when (result) {
                    1 -> return WhitelistStatus.WHITELISTED
                    0 -> return WhitelistStatus.NOT_WHITELISTED
                }
            }
            return WhitelistStatus.UNKNOWN
        }

        private fun encodeVersion(versionName: String): Long? {
            val parts = versionName.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.size < 4) return null
            return parts[0] * 1_000_000L + parts[1] * 10_000L + parts[2] * 100L + parts[3]
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class WhatsAppModule {
    @Binds
    @Singleton
    abstract fun bindWhatsAppGateway(gateway: DefaultWhatsAppGateway): WhatsAppGateway
}
