plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.hilt")
}

android {
    namespace = "com.stickerworld.core.whatsapp"
}

dependencies {
    api(projects.core.model)
    api(projects.core.stickerSpec)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.robolectric)
}
