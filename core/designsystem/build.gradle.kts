plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.compose")
}

android {
    namespace = "com.stickerworld.core.designsystem"
}

dependencies {
    api(libs.compose.ui)
    api(libs.compose.material3)
    implementation(projects.core.common)
    implementation(projects.core.model)
    api(projects.core.fonts)
}
