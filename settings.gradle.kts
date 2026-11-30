pluginManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        google()
    }
}
rootProject.name = "Tools"
include(":app", ":benchmark", ":core:math", ":core:sensors", ":family")
