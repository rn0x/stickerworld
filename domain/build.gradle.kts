plugins {
    id("stickerworld.jvm.library")
}

dependencies {
    api(projects.core.model)
    api(projects.core.stickerSpec)
    implementation(libs.kotlinx.coroutines.core)
}
