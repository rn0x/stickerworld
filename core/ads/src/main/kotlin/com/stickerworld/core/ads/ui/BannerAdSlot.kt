package com.stickerworld.core.ads.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.stickerworld.core.ads.AdUnits

/**
 * Adaptive banner pinned to the bottom of a top-level screen. The caller owns
 * the show/hide decision; this composable only renders a real, policy-safe ad.
 */
@Composable
fun BannerAdSlot(
    units: AdUnits,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val containerWidth = LocalWindowInfo.current.containerSize.width
    val widthDp = remember(density, containerWidth) { with(density) { containerWidth.toDp().value.toInt() } }
    val adSize = remember(context, widthDp) { adaptiveSize(context, widthDp) }
    val adView = remember(context, units.banner, adSize) { createAdView(context, units, adSize) }
    val lifecycleOwner = LocalLifecycleOwner.current

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { adView },
    )

    DisposableEffect(lifecycleOwner, adView) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> adView.resume()
                    Lifecycle.Event.ON_PAUSE -> adView.pause()
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            adView.destroy()
        }
    }
}

private fun createAdView(
    context: Context,
    units: AdUnits,
    adSize: AdSize,
): AdView =
    AdView(context).apply {
        adUnitId = units.banner
        setAdSize(adSize)
        loadAd(AdRequest.Builder().build())
    }

@Suppress("DEPRECATION") // The anchored size is the only adaptive size made for a bottom banner.
private fun adaptiveSize(
    context: Context,
    widthDp: Int,
): AdSize =
    runCatching {
        AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(context, widthDp)
    }.getOrDefault(AdSize.BANNER)
