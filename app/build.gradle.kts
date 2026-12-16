import java.util.Properties

plugins {
    id("stickerworld.android.application")
    id("stickerworld.android.compose")
    id("stickerworld.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

// The store-facing id. The code namespace stays com.stickerworld.app so file
// paths and R/BuildConfig references never move; only the installed package does.
val appId = "com.rn0x.stickerworld"

// Upload key stays outside the repo; CI can override with STICKERWORLD_KEYSTORE.
// Missing file only means release builds are unsigned, never broken.
val keystorePropertiesFile =
    file(
        System.getenv("STICKERWORLD_KEYSTORE")
            ?: "${System.getProperty("user.home")}/.stickerworld-keys/keystore.properties",
    )
val keystoreProperties =
    Properties().apply {
        if (keystorePropertiesFile.isFile) {
            keystorePropertiesFile.inputStream().use { load(it) }
        }
    }

// Google's sample units. Debug builds always use them; release uses them only
// while the live ids below are empty.
val testBannerUnit = "ca-app-pub-3940256099942544/6300978111"
val testInterstitialUnit = "ca-app-pub-3940256099942544/1033173712"

// Live units: AdMob -> Sticker World -> ad units. Paste the two ids here.
// Empty values keep test ads in release, which earn nothing.
val liveBannerUnit = "ca-app-pub-7565296297970041/3457204597"
val liveInterstitialUnit = "ca-app-pub-7565296297970041/7165174452"

android {
    namespace = "com.stickerworld.app"

    signingConfigs {
        if (keystorePropertiesFile.isFile) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = appId
        versionCode = 4
        versionName = "1.1.2"
        // The store listing id stays the release one in every build type.
        buildConfigField("String", "STORE_APP_ID", "\"$appId\"")
        // Live AdMob app id; debug overrides it with Google's test id.
        manifestPlaceholders["admobAppId"] = "ca-app-pub-7565296297970041~8071062015"
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // Test app id + test units keep debug devices away from the live account.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_BANNER_ID", "\"$testBannerUnit\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"$testInterstitialUnit\"")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField(
                "String",
                "ADMOB_BANNER_ID",
                "\"${liveBannerUnit.ifEmpty { testBannerUnit }}\"",
            )
            buildConfigField(
                "String",
                "ADMOB_INTERSTITIAL_ID",
                "\"${liveInterstitialUnit.ifEmpty { testInterstitialUnit }}\"",
            )
        }
    }

    buildFeatures {
        buildConfig = true
    }

    bundle {
        language {
            enableSplit = false
        }
    }
}

if (liveBannerUnit.isEmpty() || liveInterstitialUnit.isEmpty()) {
    logger.warn("AdMob: live unit ids are empty - release builds will serve Google test ads.")
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.designsystem)
    implementation(projects.core.datastore)
    implementation(projects.core.media)
    implementation(projects.core.packFormat)
    implementation(projects.core.whatsapp)
    implementation(projects.core.ads)
    implementation(projects.data)
    implementation(projects.domain)
    implementation(projects.feature.home)
    implementation(projects.feature.library)
    implementation(projects.feature.audio)
    implementation(projects.feature.editor)
    implementation(projects.feature.packdetail)
    implementation(projects.feature.settings)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.timber)
}
