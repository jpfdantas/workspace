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
 * Isolated core `people` baseline simulation (registration, read, and LGPD consent) without calling `contact-points`.
 */
class PeopleBaselineSimulation : Simulation() {
    private val tokenUrl = PeoplePerformanceConfig.tokenUrl()

    private val scn =
        scenario("People Isolated Core Baseline")
            .exec { session ->
                session
                    .set("accessToken", KeycloakTokenProvider.fetchAccessToken(tokenUrl))
                    .set("randomCpf", PeoplePerformanceConfig.randomCpf())
            }.exec(registerPersonChain())
            .exec(readPersonChain())
            .exec(grantConsentChain())
            .exec(listConsentsChain())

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

    private fun registerPersonChain(): ChainBuilder =
        exec(
            http("Register Person (Core)")
                .post("/v1/people")
                .header("Authorization", "Bearer #{accessToken}")
                .body(
                    StringBody(
                        """
                        {
                          "fullName": "Gatling Core Load User",
                          "cpf": "#{randomCpf}",
                          "birthDate": "1991-03-20",
                          "clientId": "gatling-people-core",
                          "journeyType": "ONBOARDING",
                          "channel": "API"
                        }
                        """.trimIndent(),
                    ),
                ).check(status().`is`(HTTP_CREATED))
                .check(jsonPath("$.data.id").saveAs("personId")),
        )

    private fun readPersonChain(): ChainBuilder =
        exec(
            http("Get Person")
                .get("/v1/people/#{personId}")
                .header("Authorization", "Bearer #{accessToken}")
                .check(status().`is`(HTTP_OK)),
        )

    private fun grantConsentChain(): ChainBuilder =
        exec(
            http("Grant Consent")
                .post("/v1/people/#{personId}/consents")
                .header("Authorization", "Bearer #{accessToken}")
                .body(
                    StringBody(
                        """
                        {
                          "purpose": "MARKETING_COMMUNICATIONS",
                          "legalBasis": "CONSENT"
                        }
                        """.trimIndent(),
                    ),
                ).check(status().`is`(HTTP_CREATED)),
        )

    private fun listConsentsChain(): ChainBuilder =
        exec(
            http("List Consents")
                .get("/v1/people/#{personId}/consents")
                .header("Authorization", "Bearer #{accessToken}")
                .check(status().`is`(HTTP_OK)),
        )

    companion object {
        private const val HTTP_OK = 200
        private const val HTTP_CREATED = 201
        private const val DEFAULT_TARGET_RPS = 4.0
        private const val RAMP_SECONDS = 5L
        private const val STEADY_SECONDS = 15L
        private const val MAX_P95_MS = 100
    }
}
