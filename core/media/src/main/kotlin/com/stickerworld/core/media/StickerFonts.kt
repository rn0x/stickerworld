package com.stickerworld.core.media

import android.content.res.Resources
import android.graphics.Typeface
import com.stickerworld.core.fonts.R
import com.stickerworld.core.model.StickerFont
import java.util.concurrent.ConcurrentHashMap

/** Loads and caches the bundled sticker typefaces. */
object StickerFonts {
    private val cache = ConcurrentHashMap<StickerFont, Typeface>()

    @Suppress("TooGenericExceptionCaught") // Resource loading can fail on stripped builds.
    fun typeface(
        resources: Resources,
        font: StickerFont,
    ): Typeface =
        cache.getOrPut(font) {
            val resId =
                when (font) {
                    StickerFont.ARABIC_PLEX -> R.font.ibm_plex_sans_arabic_bold
                    StickerFont.ARABIC_TAJAWAL -> R.font.tajawal_bold
                    StickerFont.ARABIC_AMIRI -> R.font.amiri_bold
                    StickerFont.ARABIC_DISPLAY -> R.font.lalezar_regular
                    StickerFont.LATIN_INTER -> R.font.inter_bold
                    StickerFont.LATIN_POPPINS -> R.font.poppins_bold
                    StickerFont.LATIN_BEBAS -> R.font.bebas_neue_regular
                    StickerFont.LATIN_SCRIPT -> R.font.lobster_regular
                }
            runCatching { resources.getFont(resId) }.getOrDefault(Typeface.DEFAULT_BOLD)
        }
}
