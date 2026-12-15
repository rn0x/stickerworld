plugins {
    id("stickerworld.jvm.library")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    api(projects.core.model)
    implementation(projects.core.stickerSpec)
    implementation(libs.kotlinx.serialization.json)
}
