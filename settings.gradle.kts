pluginManagement {
    repositories {
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "jmix-lint"

include("jmix-lint-core", "jmix-lint-gradle-plugin")
