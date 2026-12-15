plugins {
    id("stickerworld.android.feature")
}

android {
    namespace = "com.stickerworld.feature.editor"
}

dependencies {
    implementation(projects.domain)
    implementation(projects.core.media)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
}
