pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories {
    google()
    // Espejo oficial de Maven Central en Google: evita los límites de descarga de Central.
    maven("https://maven-central.storage-download.googleapis.com/maven2/")
    mavenCentral()
} }
rootProject.name = "autoscan-pro"
include(":core", ":app")
