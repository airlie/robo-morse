import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// The screens and logic shared by the Android app and the web app.
kotlin {
    android {
        namespace = "com.robomorse.shared"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
        // Packs the Compose resources (icons, fonts) into the app.
        androidResources { enable = true }
    }
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("robomorse")
        browser {
            commonWebpackConfig { outputFileName = "robomorse.js" }
            testTask { enabled = false }
        }
        binaries.executable()
    }

    compilerOptions { optIn.add("androidx.compose.ui.ExperimentalComposeUiApi") }

    sourceSets {
        commonMain.dependencies {
            api(project(":morse-core"))
            api(libs.jb.compose.runtime)
            api(libs.jb.compose.foundation)
            api(libs.jb.compose.ui)
            api("org.jetbrains.compose.ui:ui-backhandler:${libs.versions.composeMultiplatform.get()}")
            api(libs.jb.compose.material3)
            implementation(libs.jb.compose.resources)
            api(libs.jb.lifecycle.viewmodel.compose)
            api(libs.jb.lifecycle.runtime.compose)
            api(libs.jb.navigation.compose)
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.androidx.core.ktx)
            implementation(libs.androidx.activity.compose)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
        }
    }
}

compose.resources {
    packageOfResClass = "com.robomorse.app.resources"
}

// The app's version for the web build, taken from the Android app so the two always match.
val webBuildInfo = tasks.register("webBuildInfo") {
    val appBuild = rootProject.file("app/build.gradle.kts")
    val out = layout.buildDirectory.dir("generated/buildInfo/kotlin")
    inputs.file(appBuild)
    outputs.dir(out)
    doLast {
        val version = Regex("""versionName\s*=\s*"([^"]+)"""").find(appBuild.readText())?.groupValues?.get(1) ?: "?"
        val file = out.get().file("com/robomorse/app/BuildInfo.kt").asFile
        file.parentFile.mkdirs()
        file.writeText("package com.robomorse.app\n\ninternal object BuildInfo {\n    const val VERSION = \"$version\"\n}\n")
    }
}
kotlin.sourceSets.getByName("wasmJsMain").kotlin.srcDir(webBuildInfo)
