pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "people-platform"

include(
    ":people",
    ":contact-points",
    ":platform:performance",
)
