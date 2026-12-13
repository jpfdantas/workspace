plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.gatling)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dependency.analysis)
}

group = "jpfdantas.people.performance"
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
    config.setFrom(files("config/detekt/detekt.yml"))
    buildUponDefaultConfig = true
}

dependencyAnalysis {
    issues {
        all {
            onAny {
                severity("fail")
            }
            onUsedTransitiveDependencies {
                severity("fail")
            }
            onRuntimeOnly {
                severity("fail")
            }
        }
    }
}

dependencies {
    gatlingApi(libs.gatling.core.java)
    gatlingImplementation(libs.gatling.http.java)
    gatlingImplementation(libs.jspecify)
}
