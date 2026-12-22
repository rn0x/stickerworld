package com.stickerworld.app

import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.stickerworld.core.datastore.AppLocale
import com.stickerworld.core.datastore.ThemeMode
import com.stickerworld.core.designsystem.theme.StickerWorldTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.filterNotNull

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        enableEdgeToEdge()

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val adsAllowed by viewModel.adsAllowed.collectAsStateWithLifecycle()
            val darkTheme =
                when (themeMode) {
                    ThemeMode.SYSTEM -> isSystemInDarkTheme()
                    ThemeMode.LIGHT -> false
                    ThemeMode.DARK -> true
                }

            // Consent first: no ad request may leave the device before it.
            LaunchedEffect(Unit) {
                viewModel.prepareAds(this@MainActivity)
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                viewModel.syncAdsPermission()
            }

            // A break is only shown while this window is in front and on a safe
            // screen; requests from editor-like screens wait until they close.
            LaunchedEffect(Unit) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    viewModel.adBreakRequests.pending.filterNotNull().collect { pending ->
                        viewModel.adsController.maybeShowInterstitial(this@MainActivity)
                        viewModel.adBreakRequests.consume(pending.id)
                    }
                }
            }

            LaunchedEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle =
                        if (darkTheme) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                    navigationBarStyle =
                        if (darkTheme) {
                            SystemBarStyle.dark(Color.TRANSPARENT)
                        } else {
                            SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                        },
                )
            }

            StickerWorldTheme(darkTheme = darkTheme) {
                StickerWorldRoot(
                    appVersion = BuildConfig.VERSION_NAME,
                    adUnits = viewModel.adUnits,
                    showAds = adsAllowed,
                )
            }
        }
    }
}
