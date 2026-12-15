plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.compose")
    id("stickerworld.android.hilt")
}

android {
    namespace = "com.stickerworld.core.ads"
}

dependencies {
    implementation(projects.core.common)
    implementation(libs.play.services.ads)
    implementation(libs.user.messaging.platform)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.timber)
}
