import java.io.File

import org.gradle.jvm.tasks.Jar

plugins {
    id("fabric-loom") version "1.14-SNAPSHOT"
}

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val fabricApiVersion = providers.gradleProperty("fabric_api_version").get()
val modVersion = providers.gradleProperty("mod_version").get()
val javaVersion = providers.gradleProperty("java_version").get()

base {
    archivesName = providers.gradleProperty("archives_base_name").get()
    group = providers.gradleProperty("maven_group").get()
    version = modVersion
}

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://maven.terraformersmc.com/releases/")
    mavenCentral()
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())

    modImplementation("net.fabricmc:fabric-loader:$loaderVersion")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    modCompileOnly("com.terraformersmc:modmenu:${providers.gradleProperty("modmenu_version").get()}")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion.toInt())
}

tasks {
    processResources {
        val props = mapOf(
            "version" to project.version,
            "minecraft_compat" to "~$minecraftVersion",
            "loader_version" to loaderVersion,
            "java_version" to javaVersion
        )

        inputs.properties(props)
        filesMatching("fabric.mod.json") {
            expand(props)
        }
    }

    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(javaVersion.toInt())
    }

    jar {
        archiveClassifier.set("fabric-$minecraftVersion")
        from("LICENSE")
    }

    named<Jar>("remapJar") {
        archiveFileName.set("entity-list-hud-$modVersion-fabric-$minecraftVersion.jar")
    }

    val validateProject = register("validateProject") {
        group = "verification"
        description = "Validates language files, icon, and fabric.mod.json metadata."

        val langDir = layout.projectDirectory.dir("src/main/resources/assets/entitylist/lang").asFile
        val resourcesDir = layout.projectDirectory.dir("src/main/resources").asFile
        val expectedVersion = project.version.toString()
        val expectedMinecraft = minecraftVersion

        doLast {
            val langFiles = langDir.listFiles { f -> f.extension == "json" }?.sortedBy { it.name }
                ?: emptyList()
            if (langFiles.size != 27) {
                throw GradleException("Expected 27 language files, found ${langFiles.size}")
            }

            fun readLang(file: File): Map<*, *> {
                val parsed = try {
                    groovy.json.JsonSlurper().parse(file, "UTF-8")
                } catch (e: Exception) {
                    throw GradleException("Invalid JSON in ${file.name}: ${e.message}", e)
                }
                if (parsed !is Map<*, *>) throw GradleException("${file.name} must contain a JSON object")
                return parsed
            }

            val reference = readLang(langFiles.first { it.name == "en_us.json" })
            val placeholder = Regex("%[sd]")
            fun placeholders(value: String): List<String> =
                placeholder.findAll(value).map { it.value }.sorted().toList()

            for (lang in langFiles) {
                val entries = readLang(lang)
                if (entries.keys != reference.keys) {
                    val missing = reference.keys - entries.keys
                    val extra = entries.keys - reference.keys
                    throw GradleException("${lang.name} key mismatch; missing=$missing extra=$extra")
                }
                for ((key, value) in entries) {
                    if (value !is String) throw GradleException("${lang.name}: '$key' is not a string")
                    if (placeholders(value) != placeholders(reference[key] as String)) {
                        throw GradleException("${lang.name}: '$key' placeholders differ from en_us")
                    }
                }
            }

            val modJson = File(resourcesDir, "fabric.mod.json").readText(Charsets.UTF_8)
            val requiredSnippets = listOf(
                "\"version\": \"\${version}\"" to "version placeholder",
                "\"minecraft\": \"\${minecraft_compat}\"" to "minecraft compatibility placeholder",
                "\"id\": \"entitylist\"" to "mod id",
                "\"com.dalict.elist.EntityListMod\"" to "client entrypoint",
                "\"com.dalict.elist.compat.ModMenuIntegration\"" to "Mod Menu entrypoint"
            )
            for ((needle, label) in requiredSnippets) {
                if (!modJson.contains(needle)) {
                    throw GradleException("fabric.mod.json is missing $label")
                }
            }

            if (!File(resourcesDir, "assets/entitylist/icon.png").isFile) {
                throw GradleException("Missing assets/entitylist/icon.png")
            }
            if (expectedMinecraft.isBlank() || expectedVersion.isBlank()) {
                throw GradleException("minecraft_version and mod_version must be set")
            }

            println("Project validation passed: ${langFiles.size} language files, $expectedVersion for $expectedMinecraft")
        }
    }
    named("check") {
        dependsOn(validateProject)
    }

}
