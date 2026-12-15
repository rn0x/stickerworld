package com.stickerworld.buildlogic

import org.gradle.api.JavaVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmProjectExtension

class JvmLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) {
        with(target) {
            pluginManager.apply("org.jetbrains.kotlin.jvm")

            extensions.configure<KotlinJvmProjectExtension> {
                jvmToolchain(17)
                compilerOptions {
                    jvmTarget.set(JvmTarget.JVM_17)
                }
            }

            tasks.withType(org.gradle.api.tasks.compile.JavaCompile::class.java).configureEach {
                sourceCompatibility = JavaVersion.VERSION_17.toString()
                targetCompatibility = JavaVersion.VERSION_17.toString()
            }

            dependencies {
                add("testImplementation", library("junit"))
                add("testImplementation", library("kotlinx-coroutines-test"))
                add("testImplementation", library("turbine"))
            }
        }
    }
}
