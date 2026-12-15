package com.stickerworld.buildlogic

import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

class AndroidComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.plugin.compose")

            extensions.findByType(ApplicationExtension::class.java)?.apply {
                buildFeatures.compose = true
            }
            extensions.findByType(LibraryExtension::class.java)?.apply {
                buildFeatures.compose = true
            }

            dependencies {
                add("implementation", platform(library("compose-bom").get()))
                add("implementation", library("compose-ui"))
                add("implementation", library("compose-ui-graphics"))
                add("implementation", library("compose-ui-tooling-preview"))
                add("implementation", library("compose-material3"))
                add("implementation", library("compose-material-icons-extended"))
                add("debugImplementation", library("compose-ui-tooling"))
                add("debugImplementation", library("compose-ui-test-manifest"))
                add("androidTestImplementation", platform(library("compose-bom").get()))
                add("androidTestImplementation", library("compose-ui-test-junit4"))
            }
        }
    }
}
