plugins {
    id("stickerworld.android.library")
    id("stickerworld.android.hilt")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.stickerworld.data"
}

dependencies {
    implementation(projects.core.common)
    implementation(projects.core.model)
    implementation(projects.core.database)
    implementation(projects.core.whatsapp)
    implementation(projects.core.media)
    implementation(projects.core.stickerSpec)
    implementation(projects.core.packFormat)
    implementation(projects.domain)
    implementation(libs.androidx.room.runtime)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil)
    implementation(libs.timber)
}
