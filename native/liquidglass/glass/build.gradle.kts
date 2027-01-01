import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val src = rootProject.file("third_party/Glasmio/glasmio-glass/src/main")

android {
    namespace = "io.github.neoruaa.glasmio.glass"
    compileSdk = 37
    ndkVersion = "27.0.12077973"
    defaultConfig {
        minSdk = 31
        consumerProguardFiles(rootProject.file("third_party/Glasmio/glasmio-glass/consumer-rules.pro"))
    }
    externalNativeBuild {
        cmake {
            path = src.resolve("cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main") {
        manifest.srcFile(src.resolve("AndroidManifest.xml"))
        java.setSrcDirs(listOf(src.resolve("java")))
        resources.setSrcDirs(listOf(src.resolve("resources")))
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    api(platform("androidx.compose:compose-bom:2026.09.00"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation:1.12.1")
    api("androidx.compose.material3:material3:1.4.0")
    api(project(":glasmio-core"))
    api(project(":glasmio-icons"))
    api("io.github.kyant0:shapes:1.2.1")
}