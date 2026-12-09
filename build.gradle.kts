import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "2.3.21"
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = providers.gradleProperty("pluginGroup").get()
version = providers.gradleProperty("pluginVersion").get()

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // Compile against the oldest supported release (since-build 241). intellijIdea("2024.1")
        // would resolve to Ultimate for pre-253 versions; Community matches what most users run.
        @Suppress("DEPRECATION")
        intellijIdeaCommunity(providers.gradleProperty("platformVersion"))
        bundledPlugin("org.jetbrains.plugins.yaml")
        testFramework(org.jetbrains.intellij.platform.gradle.TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
}

kotlin {
    jvmToolchain(17)
    compilerOptions {
        // IntelliJ 2024.1 bundles Kotlin stdlib 1.9.22; newer API/language versions
        // could emit calls that do not exist at runtime on the oldest supported IDE.
        apiVersion.set(KotlinVersion.KOTLIN_1_9)
        languageVersion.set(KotlinVersion.KOTLIN_1_9)
    }
}

intellijPlatform {
    pluginConfiguration {
        name = providers.gradleProperty("pluginName")
        ideaVersion {
            sinceBuild = "241"
            untilBuild = provider { null }
        }
    }
    pluginVerification {
        ides {
            // useInstaller = false: platform-independent Maven ZIP artifacts instead of
            // OS-specific installers (.dmg on macOS); smaller and need no installer extraction.
            @Suppress("DEPRECATION")
            listOf("2024.1.7", "2024.3.7.1", "2025.1.7.2", "2025.2.6.5").forEach {
                create(IntelliJPlatformType.IntellijIdeaCommunity, it) { useInstaller = false }
            }
            listOf("2025.3.6.3", "2026.1.5.2", "2026.2.6", "2026.3.1").forEach {
                create(IntelliJPlatformType.IntellijIdea, it) { useInstaller = false }
            }
        }
    }
}

tasks {
    test {
        useJUnit()
    }
}
