plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.gatling)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dependency.analysis)
}

group = "jpfdantas.performance"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
        freeCompilerArgs.add("-Xjsr305=strict")
    }
}

detekt {
    config.setFrom(rootProject.files("config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

dependencies {
    gatlingApi("io.gatling:gatling-core-java:3.16.1")
    gatlingImplementation("io.gatling:gatling-http-java:3.16.1")
    gatlingImplementation("org.jspecify:jspecify:1.0.1")
}
