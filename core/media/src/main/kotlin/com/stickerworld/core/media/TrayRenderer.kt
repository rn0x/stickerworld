package com.stickerworld.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Builds the square pack icon WhatsApp reads from the provider. The icon is
 * always derived from the first sticker so it never points at artwork that was
 * deleted from the pack.
 */
object TrayRenderer {
    fun renderPng(
        webpBytes: ByteArray,
        size: Int,
    ): ByteArray? {
        val decoded = BitmapFactory.decodeByteArray(webpBytes, 0, webpBytes.size) ?: return null
        try {
            val shortest = min(decoded.width, decoded.height)
            val left = (decoded.width - shortest) / 2
            val top = (decoded.height - shortest) / 2
            val tray = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(tray)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                canvas.drawBitmap(
                    decoded,
                    Rect(left, top, left + shortest, top + shortest),
                    Rect(0, 0, size, size),
                    paint,
                )
                val output = ByteArrayOutputStream()
                if (!tray.compress(Bitmap.CompressFormat.PNG, 100, output)) return null
                return output.toByteArray()
            } finally {
                tray.recycle()
            }
        } finally {
            decoded.recycle()
        }
    }
}
