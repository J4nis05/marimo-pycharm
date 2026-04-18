plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    id("org.jetbrains.intellij.platform")
}

group = "com.github.artemis"
version = "0.1.0"

kotlin {
    jvmToolchain(21)
    compilerOptions {
        freeCompilerArgs.add("-Xskip-metadata-version-check")
    }
}

dependencies {
    implementation(libs.lsp4j)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)

    testImplementation(kotlin("test"))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.junit4)

    intellijPlatform {
        pycharm("2026.1")
        bundledPlugin("PythonCore")
        pluginVerifier()
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
    }
}

intellijPlatform {
    pluginConfiguration {
        id = "com.github.artemis.marimo"
        name = "marimo"
        version = project.version.toString()

        ideaVersion {
            sinceBuild = "261"
        }
    }

    pluginVerification {
        ides {
            create("PY", "2026.1")
            create("IU", "2026.1")
        }
    }
}

tasks {
    test {
        useJUnitPlatform()
    }

    patchPluginXml {
        sinceBuild.set("261")
        untilBuild.set(provider { null })
    }
}
