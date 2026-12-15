package com.stickerworld.buildlogic

import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("stickerworld.android.library")
            pluginManager.apply("stickerworld.android.compose")
            pluginManager.apply("stickerworld.android.hilt")

            dependencies {
                add("implementation", library("androidx-navigation-compose"))
                add("implementation", library("androidx-lifecycle-runtime-compose"))
                add("implementation", library("androidx-lifecycle-viewmodel-compose"))
                add("implementation", library("hilt-navigation-compose"))
                add("implementation", project(":core:designsystem"))
                add("implementation", project(":core:model"))
                add("implementation", project(":core:common"))
            }
        }
    }
}
