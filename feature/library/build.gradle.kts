plugins {
    id("stickerworld.android.feature")
}

android {
    namespace = "com.stickerworld.feature.library"
}

dependencies {
    implementation(projects.core.ads)
    implementation(projects.domain)
    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.kotlinx.coroutines.android)
}
