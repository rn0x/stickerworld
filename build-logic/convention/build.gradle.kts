plugins {
    `kotlin-dsl`
}

group = "com.stickerworld.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    compileOnly(libs.android.gradlePlugin)
    compileOnly(libs.kotlin.gradlePlugin)
    compileOnly(libs.ksp.gradlePlugin)
}

gradlePlugin {
    plugins {
        register("androidApplication") {
            id = "stickerworld.android.application"
            implementationClass = "com.stickerworld.buildlogic.AndroidApplicationConventionPlugin"
        }
        register("androidLibrary") {
            id = "stickerworld.android.library"
            implementationClass = "com.stickerworld.buildlogic.AndroidLibraryConventionPlugin"
        }
        register("androidCompose") {
            id = "stickerworld.android.compose"
            implementationClass = "com.stickerworld.buildlogic.AndroidComposeConventionPlugin"
        }
        register("androidHilt") {
            id = "stickerworld.android.hilt"
            implementationClass = "com.stickerworld.buildlogic.AndroidHiltConventionPlugin"
        }
        register("androidFeature") {
            id = "stickerworld.android.feature"
            implementationClass = "com.stickerworld.buildlogic.AndroidFeatureConventionPlugin"
        }
        register("jvmLibrary") {
            id = "stickerworld.jvm.library"
            implementationClass = "com.stickerworld.buildlogic.JvmLibraryConventionPlugin"
        }
    }
}

