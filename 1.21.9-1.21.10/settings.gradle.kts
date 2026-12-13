pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        maven("https://maven.terraformersmc.com/releases/")
        mavenCentral()
        gradlePluginPortal()
    }
}

rootProject.name = "EntityListHUD-1.21.9-1.21.10"
