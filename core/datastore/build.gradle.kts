plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.hilt")
}

android {
    namespace = "com.stickerworld.core.datastore"
}

dependencies {
    api(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
}
