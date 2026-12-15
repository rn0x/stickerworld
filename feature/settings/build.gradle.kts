plugins {
    id("stickerworld.android.feature")
}

android {
    namespace = "com.stickerworld.feature.settings"
}

dependencies {
    implementation(projects.core.ads)
    implementation(projects.core.datastore)
    implementation(projects.domain)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
