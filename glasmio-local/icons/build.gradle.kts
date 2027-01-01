import javax.inject.Inject
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val glasmio = rootProject.file("third_party/Glasmio")
val src = glasmio.resolve("glasmio-icons/src/main")

android {
    namespace = "io.github.neoruaa.glasmio.icons"
    compileSdk = 37
    defaultConfig { minSdk = 31 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main") {
        manifest.srcFile(src.resolve("AndroidManifest.xml"))
        java.setSrcDirs(listOf(src.resolve("java")))
        res.setSrcDirs(listOf(src.resolve("res")))
    }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

val symbolData = configurations.create("symbolData") {
    isCanBeConsumed = false
    isTransitive = false
}

dependencies {
    api(platform("androidx.compose:compose-bom:2026.09.00"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation:1.12.1")
    api("androidx.compose.material3:material3:1.4.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("io.github.nevodev:sfcompose") {
        version { strictly("[0.1.2]") }
        exclude(group = "androidx.compose", module = "compose-bom")
    }
    add(symbolData.name, "io.github.nevodev:sfcompose-catalog:0.1.2:build-data@zip")
}

// Aset SF Symbols, sama seperti yang dikemas di AAR resmi.
abstract class PackageSfComposeAssets @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:InputFile
    abstract val packager: RegularFileProperty

    @get:InputFiles
    abstract val catalog: ConfigurableFileCollection

    @get:InputFile
    abstract val fontCatalog: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        execOperations.exec {
            commandLine(
                "python3", packager.get().asFile.absolutePath,
                "--catalog", catalog.singleFile.absolutePath,
                "--font-catalog", fontCatalog.get().asFile.absolutePath,
                "--output", outputDirectory.get().asFile.absolutePath,
            )
        }
    }
}

val symbols = tasks.register<PackageSfComposeAssets>("packageSfComposeAssets") {
    packager.set(glasmio.resolve("scripts/package_sfcompose.py"))
    catalog.from(symbolData)
    fontCatalog.set(src.resolve("java/io/github/neoruaa/glasmio/icons/SfSymbolCatalog.kt"))
    outputDirectory.set(layout.buildDirectory.dir("generated/sfcompose/assets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(symbols, PackageSfComposeAssets::outputDirectory)
}