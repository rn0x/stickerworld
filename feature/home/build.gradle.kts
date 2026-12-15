plugins {
    id("stickerworld.android.feature")
}

android {
    namespace = "com.stickerworld.feature.home"
}

dependencies {
    implementation(projects.core.ads)
    implementation(projects.domain)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
}
