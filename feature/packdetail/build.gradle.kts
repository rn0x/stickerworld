plugins {
    id("stickerworld.android.feature")
}

android {
    namespace = "com.stickerworld.feature.packdetail"
}

dependencies {
    implementation(projects.core.ads)
    implementation(projects.domain)
    implementation(projects.core.whatsapp)
    implementation(projects.core.media)
    implementation(libs.androidx.core.ktx)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.kotlinx.coroutines.android)
}
