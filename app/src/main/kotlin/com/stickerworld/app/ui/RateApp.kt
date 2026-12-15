package com.stickerworld.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Opens the Play Store listing, falling back to the web page on devices that
 * ship without the store app.
 */
fun openPlayStore(
    context: Context,
    appId: String,
) {
    val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$appId"))
    val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$appId"))

    if (runCatching { context.startActivity(market) }.isSuccess) return
    runCatching { context.startActivity(web) }
}
