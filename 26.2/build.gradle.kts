plugins {
    id("net.fabricmc.fabric-loom")
}

val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val loaderVersion = providers.gradleProperty("loader_version").get()
val javaVersion = providers.gradleProperty("java_version").get()
val fapiVersion = providers.gradleProperty("fabric_api_version").get()
val modmenuVersion = providers.gradleProperty("modmenu_version").get()

base {
    archivesName = providers.gradleProperty("archives_base_name").get()
    group = providers.gradleProperty("maven_group").get()
    version = providers.gradleProperty("mod_version").get()
}

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://maven.terraformersmc.com/releases/")
    mavenCentral()
}

dependencies {
    // mojang names at runtime, no remapping, same as the meteor builds
    minecraft("com.mojang:minecraft:$minecraftVersion")

    implementation("net.fabricmc:fabric-loader:$loaderVersion")

    // only the fabric modules that are actually used, so a full fabric api update is not forced
    implementation(fabricApi.module("fabric-rendering-v1", fapiVersion))
    implementation(fabricApi.module("fabric-lifecycle-events-v1", fapiVersion))
    implementation(fabricApi.module("fabric-key-mapping-api-v1", fapiVersion))

    // only needed to compile the mod menu entry, it is optional at runtime
    compileOnly("com.terraformersmc:modmenu:$modmenuVersion")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(javaVersion.toInt())
}

tasks {
    processResources {
        val props = mapOf("version" to project.version, "minecraft_compat" to "~$minecraftVersion")

        inputs.properties(props)
        filesMatching("fabric.mod.json") {
            expand(props)
        }
    }

    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }

    jar {
        archiveClassifier.set("fabric-$minecraftVersion")

        from("LICENSE")
    }
}
