package com.stickerworld.core.media

import android.graphics.Bitmap
import com.stickerworld.core.model.StickerTransform

/**
 * Renders a source frame into the 512x512 sticker canvas using the same
 * fit/crop + pinch/pan transform the editor preview shows.
 */
object FrameRenderer {
    fun render(
        source: Bitmap,
        transform: StickerTransform,
    ): Bitmap = StickerCompositor.render(source, transform)
}
