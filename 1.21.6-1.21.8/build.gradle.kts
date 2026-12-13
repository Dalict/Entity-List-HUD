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
}
