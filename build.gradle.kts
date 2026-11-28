plugins {
    alias(libs.plugins.dependency.analysis)
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.spring) apply false
    alias(libs.plugins.kotlin.jpa) apply false
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.graalvm.native) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.gatling) apply false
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
