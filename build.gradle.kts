import org.gradle.api.tasks.bundling.Zip

plugins {
    id("com.android.application") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.0" apply false
}

tasks.register<Zip>("packageMagiskModule") {
    group = "build"
    description = "Packages the Magisk/KernelSU companion zip (module.prop + customize.sh + installer stub)."
    archiveFileName.set("ios-oneui-icons-magisk.zip")
    destinationDirectory.set(layout.buildDirectory.dir("outputs/magisk"))
    from(layout.projectDirectory.dir("magisk")) {
        filePermissions { unix("0755") }
    }
    doLast {
        logger.lifecycle("Magisk/KernelSU companion zip: ${archiveFile.get().asFile.absolutePath}")
    }
}
