package jpfdantas.people.performance

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.rampUsersPerSec
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.time.Duration

/**
 * Isolated `people` simulation exercising RFC 8693 Token Exchange + Redis L1/L2 cache + Resilience4j HTTP client
 * against the WireMock `contact-points-stub` (without running the real `contact-points` service).
 */
class PeopleDownstreamIsolatedSimulation : Simulation() {
    private val tokenUrl = PeoplePerformanceConfig.tokenUrl()

    private val scn =
        scenario("People Downstream Client & Anonymization (WireMock Stub)")
            .exec { session ->
                val cpf = PeoplePerformanceConfig.randomCpf()
                session
                    .set("accessToken", KeycloakTokenProvider.fetchAccessToken(tokenUrl))
                    .set("randomCpf", cpf)
                    .set("randomEmail", "gatling.$cpf@example.invalid")
                    .set("randomPhone", PeoplePerformanceConfig.randomPhoneE164())
            }.exec(registerWithContactsChain())
            .exec(anonymizePersonChain())

    init {
        val targetRps = PeoplePerformanceConfig.targetRps(DEFAULT_TARGET_RPS)
        setUp(
            scn.injectOpen(
                rampUsersPerSec(1.0).to(targetRps).during(Duration.ofSeconds(RAMP_SECONDS)),
                constantUsersPerSec(targetRps).during(Duration.ofSeconds(STEADY_SECONDS)),
            ),
        ).protocols(PeoplePerformanceConfig.httpProtocol())
            .assertions(
                global().responseTime().percentile3().lt(MAX_P95_MS),
                global().failedRequests().percent().`is`(0.0),
            )
    }

    private fun registerWithContactsChain(): ChainBuilder =
        exec(
            http("Register Person + Sync Contacts (Stub)")
                .post("/v1/people")
                .header("Authorization", "Bearer #{accessToken}")
                .body(
                    StringBody(
                        """
                        {
                          "fullName": "Gatling Downstream User",
                          "cpf": "#{randomCpf}",
                          "birthDate": "1992-07-15",
                          "initialEmail": "#{randomEmail}",
                          "initialPhoneE164": "#{randomPhone}",
                          "clientId": "gatling-people-downstream",
                          "journeyType": "ONBOARDING",
                          "channel": "API"
                        }
                        """.trimIndent(),
                    ),
                ).check(status().`is`(HTTP_CREATED))
                .check(jsonPath("$.data.id").saveAs("personId")),
        )

    private fun anonymizePersonChain(): ChainBuilder =
        exec(
            http("Anonymize Person + Propagate (Stub)")
                .post("/v1/people/#{personId}/anonymize")
                .header("Authorization", "Bearer #{accessToken}")
                .check(status().`is`(HTTP_ACCEPTED))
                .check(jsonPath("$.data.contactPointsPropagated").`is`("true")),
        )

    companion object {
        private const val HTTP_CREATED = 201
        private const val HTTP_ACCEPTED = 202
        private const val DEFAULT_TARGET_RPS = 3.0
        private const val RAMP_SECONDS = 5L
        private const val STEADY_SECONDS = 15L
        private const val MAX_P95_MS = 150
    }
}
