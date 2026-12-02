import org.jetbrains.intellij.platform.gradle.IntelliJPlatformType
import org.jetbrains.intellij.platform.gradle.TestFrameworkType
import org.jetbrains.intellij.platform.gradle.models.ProductRelease

plugins {
    id("java")
    kotlin("jvm") version "2.3.21"
    id("org.jetbrains.intellij.platform") version "2.18.0"
}

group = "dev.markdownbar"
version = "0.1.0"

repositories {
    mavenCentral()
    intellijPlatform {
        defaultRepositories()
    }
}

dependencies {
    intellijPlatform {
        // 2026.2 is the floor: Mermaid is bundled from there, and the owner runs 2026.2/2026.3.
        intellijIdea("2026.2.5")
        bundledPlugin("org.intellij.plugins.markdown")
        testFramework(TestFrameworkType.Platform)
    }
    testImplementation("junit:junit:4.13.2")
}

intellijPlatform {
    pluginConfiguration {
        id = "dev.markdownbar"
        name = "Markdown Bar"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "262"
            // open-ended compatibility: no until-build stamp in the distribution
            untilBuild = provider { null }
        }
    }
    // no settings UI — skip the IDE-booting searchable-options step
    buildSearchableOptions = false
    pluginVerification {
        ides {
            select {
                types = listOf(IntelliJPlatformType.IntellijIdea)
                channels = listOf(ProductRelease.Channel.RELEASE)
                sinceBuild = "262"
                untilBuild = "262.*"
            }
            select {
                types = listOf(IntelliJPlatformType.IntellijIdea)
                channels = listOf(ProductRelease.Channel.RELEASE)
                sinceBuild = "263"
                untilBuild = "263.*"
            }
        }
    }
}

kotlin {
    jvmToolchain(21)
}

// Development sandbox only (`./gradlew runIde`): skip first-run dialogs and open the
// preview's Chrome DevTools port, so the bar can be inspected and driven from outside.
tasks.named<org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask>("runIde") {
    jvmArgumentProviders += CommandLineArgumentProvider {
        listOf(
            "-Dide.browser.jcef.debug.port=9229",
            "-Didea.trust.all.projects=true",
            "-Djb.consents.confirmation.enabled=false",
            "-Djb.privacy.policy.text=<!--999.999-->",
            "-Dide.show.tips.on.startup.default.value=false",
            "-Didea.log.debug.categories=#dev.markdownbar.ReadingLayout",
        )
    }
}
