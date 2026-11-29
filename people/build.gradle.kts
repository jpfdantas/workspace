plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.spring)
    alias(libs.plugins.kotlin.jpa)
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.graalvm.native)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
    alias(libs.plugins.dependency.analysis)
}

group = "jpfdantas.people"
version = "0.1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25)
        freeCompilerArgs.addAll("-Xjsr305=strict", "-Xannotation-default-target=param-property")
    }
}

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(platform(libs.spring.cloud.bom))
    implementation(platform(libs.spring.modulith.bom))

    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-opentelemetry")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.cloud:spring-cloud-context")
    implementation("org.springframework.cloud:spring-cloud-starter-circuitbreaker-resilience4j")
    implementation("org.springframework.modulith:spring-modulith-starter-core")
    implementation("org.springframework.modulith:spring-modulith-starter-jpa")

    // Direct compile-time APIs managed by Spring BOMs (required by Dependency Analysis)
    implementation("io.github.resilience4j:resilience4j-circuitbreaker")
    implementation("io.micrometer:micrometer-core")
    implementation("jakarta.persistence:jakarta.persistence-api")
    implementation("jakarta.validation:jakarta.validation-api")
    implementation("org.apache.tomcat.embed:tomcat-embed-core")
    implementation("org.hibernate.orm:hibernate-core")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.slf4j:slf4j-api")
    implementation("org.springframework.boot:spring-boot")
    implementation("org.springframework.boot:spring-boot-autoconfigure")
    implementation("org.springframework.data:spring-data-commons")
    implementation("org.springframework.data:spring-data-jpa")
    implementation("org.springframework.data:spring-data-redis")
    implementation("org.springframework.modulith:spring-modulith-api")
    implementation("org.springframework.modulith:spring-modulith-events-api")
    implementation("org.springframework.security:spring-security-config")
    implementation("org.springframework.security:spring-security-core")
    implementation("org.springframework.security:spring-security-oauth2-client")
    implementation("org.springframework.security:spring-security-oauth2-core")
    implementation("org.springframework.security:spring-security-oauth2-jose")
    implementation("org.springframework.security:spring-security-oauth2-resource-server")
    implementation("org.springframework.security:spring-security-web")
    implementation("org.springframework:spring-beans")
    implementation("org.springframework:spring-context")
    implementation("org.springframework:spring-core")
    implementation("org.springframework:spring-tx")
    implementation("org.springframework:spring-web")
    implementation("tools.jackson.core:jackson-core")
    implementation("tools.jackson.core:jackson-databind")
    implementation(libs.openfeature.sdk)
    implementation(libs.openfeature.unleash.provider)
    implementation(libs.unleash.client)

    runtimeOnly("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    runtimeOnly("org.springframework.modulith:spring-modulith-actuator")
    runtimeOnly("tools.jackson.module:jackson-module-kotlin")

    testImplementation("eu.rekawek.toxiproxy:toxiproxy-java")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.springframework.modulith:spring-modulith-starter-test")
    testImplementation("org.junit.jupiter:junit-jupiter-api")
    testImplementation("org.springframework.boot:spring-boot-test")
    testImplementation("org.springframework.boot:spring-boot-webmvc-test")
    testImplementation("org.springframework.modulith:spring-modulith-core")
    testImplementation("org.springframework.modulith:spring-modulith-docs")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.springframework:spring-test")
    testImplementation("org.testcontainers:testcontainers")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-toxiproxy")
    testImplementation(libs.mockk)
    testImplementation("io.mockk:mockk-core:${libs.versions.mockk.get()}")
    testImplementation("io.mockk:mockk-dsl:${libs.versions.mockk.get()}")
}

tasks.withType<Test> {
    useJUnitPlatform()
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
            // Spring Boot/Cloud/Modulith starters are hollow aggregator POMs providing auto-configuration at runtime.
            onUnusedDependencies {
                exclude(
                    "org.springframework.boot:spring-boot-starter-actuator",
                    "org.springframework.boot:spring-boot-starter-data-jpa",
                    "org.springframework.boot:spring-boot-starter-data-redis",
                    "org.springframework.boot:spring-boot-starter-flyway",
                    "org.springframework.boot:spring-boot-starter-opentelemetry",
                    "org.springframework.boot:spring-boot-starter-security",
                    "org.springframework.boot:spring-boot-starter-security-oauth2-client",
                    "org.springframework.boot:spring-boot-starter-security-oauth2-resource-server",
                    "org.springframework.boot:spring-boot-starter-validation",
                    "org.springframework.boot:spring-boot-starter-webmvc",
                    "org.springframework.boot:spring-boot-starter-test",
                    "org.springframework.boot:spring-boot-starter-webmvc-test",
                    "org.springframework.boot:spring-boot-starter-security-test",
                    "org.springframework.cloud:spring-cloud-starter-circuitbreaker-resilience4j",
                    "org.springframework.modulith:spring-modulith-starter-core",
                    "org.springframework.modulith:spring-modulith-starter-jpa",
                    "org.springframework.modulith:spring-modulith-starter-test",
                )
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

graalvmNative {
    binaries {
        named("main") {
            imageName.set("people")
            buildArgs.addAll("--parallelism=3", "-J-Xmx10240m")
        }
    }
}
