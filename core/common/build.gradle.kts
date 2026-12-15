plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.hilt")
}

android {
    namespace = "com.stickerworld.core.common"
}

dependencies {
    api(projects.core.model)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.timber)
}
