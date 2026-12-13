import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

plugins {
    java
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.run.paper)
}

group = "com.mackodes"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.opencollab.dev/main/")
    maven("https://repo.extendedclip.com/releases/")
    maven("https://jitpack.io")
}

val runtimeLibraries = listOf(
    libs.kotlin.stdlib.get(),
    libs.kotlinx.coroutines.core.get(),
    libs.hikaricp.get(),
    libs.sqlite.jdbc.get(),
    libs.mariadb.jdbc.get(),
)

dependencies {
    compileOnly(libs.paper.api)
    compileOnly(libs.floodgate.api)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.vault.api) {
        exclude(group = "org.bukkit", module = "bukkit")
    }

    runtimeLibraries.forEach { lib ->
        compileOnly(lib)
        testImplementation(lib)
    }

    testImplementation(libs.paper.api)
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.mockk)
    testRuntimeOnly(libs.junit.platform.launcher)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
    }
}

val generatedResourcesDir = layout.buildDirectory.dir("generated/resources/yggdrasil")

val generateRuntimeLibraries = tasks.register("generateRuntimeLibraries") {
    val coords = runtimeLibraries.map { "${it.group}:${it.name}:${it.version}" }
    inputs.property("runtimeLibraries", coords)
    val outputFile = generatedResourcesDir.map { it.file("runtime-libraries.txt") }
    outputs.file(outputFile)
    doLast {
        val target = outputFile.get().asFile
        target.parentFile.mkdirs()
        target.writeText(coords.joinToString("\n") + "\n", Charsets.UTF_8)
    }
}

sourceSets.main {
    resources.srcDir(generatedResourcesDir)
}

val deployPluginsDir = providers.gradleProperty("deployPluginsDir")

val deployJar = tasks.register("deployJar") {
    val archiveProvider = tasks.jar.flatMap { it.archiveFile }
    inputs.file(archiveProvider)
    val targetDirPath = deployPluginsDir.orNull
    doLast {
        val targetDir = targetDirPath?.let { file(it) } ?: return@doLast
        if (!targetDir.exists()) return@doLast
        val source = archiveProvider.get().asFile
        val directTarget = targetDir.resolve(source.name)
        try {
            Files.copy(source.toPath(), directTarget.toPath(), StandardCopyOption.REPLACE_EXISTING)
            logger.lifecycle("Deployed ${source.name} to ${directTarget.absolutePath}")
        } catch (_: IOException) {
            val updateDir = targetDir.resolve("update").apply { mkdirs() }
            val stagedTarget = updateDir.resolve(source.name)
            Files.copy(source.toPath(), stagedTarget.toPath(), StandardCopyOption.REPLACE_EXISTING)
            logger.lifecycle("Plugin JAR locked by running server; staged ${source.name} to ${stagedTarget.absolutePath} for next restart")
        }
    }
}

tasks {
    jar {
        finalizedBy(deployJar)
    }

    processResources {
        dependsOn(generateRuntimeLibraries)
        filteringCharset = Charsets.UTF_8.name()
        val props = mapOf("version" to project.version.toString())
        inputs.properties(props)
        filesMatching("paper-plugin.yml") {
            expand(props)
        }
    }

    test {
        useJUnitPlatform()
        jvmArgs("--enable-native-access=ALL-UNNAMED")
    }

    runServer {
        minecraftVersion("26.3")
    }
}
