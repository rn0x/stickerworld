plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.hilt")
}

android {
    namespace = "com.stickerworld.core.media"
}

dependencies {
    api(project(":core:native"))
    api(projects.core.stickerSpec)
    api(projects.core.model)
    implementation(libs.kotlinx.coroutines.android)
}
