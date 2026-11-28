package jpfdantas.performance

import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.rampUsersPerSec
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.time.Duration
import java.util.concurrent.ThreadLocalRandom

/**
 * Baseline sustained load simulation for `people` + `contact-points` integration (ADR-017).
 */
class PeopleBaselineSimulation : Simulation() {
    private val baseUrl = System.getProperty("people.baseUrl", "http://localhost:8080")
    private val tokenUrl =
        System.getProperty("keycloak.tokenUrl", "http://localhost:8090/realms/portfolio/protocol/openid-connect/token")

    private val httpProtocol =
        http
            .baseUrl(baseUrl)
            .acceptHeader("application/json")
            .contentTypeHeader("application/json")

    private val scn =
        scenario("People Registration & Anonymization Baseline")
            .exec(
                http("Obtain Access Token")
                    .post(tokenUrl)
                    .header("Content-Type", "application/x-www-form-urlencoded")
                    .formParam("grant_type", "password")
                    .formParam("client_id", "external-client")
                    .formParam("client_secret", "local-external-client-secret")
                    .formParam("username", "titular-demo")
                    .formParam("password", "local-demo-password")
                    .formParam("scope", "openid people:write")
                    .check(status().`is`(HTTP_OK))
                    .check(jsonPath("$.access_token").saveAs("accessToken")),
            ).exec { session ->
                val randomCpf = ThreadLocalRandom.current().nextLong(MIN_CPF, MAX_CPF).toString()
                session.set("randomCpf", randomCpf)
            }.exec(
                http("Register Person")
                    .post("/v1/people")
                    .header("Authorization", "Bearer #{accessToken}")
                    .body(
                        StringBody(
                            """
                            {
                              "fullName": "Gatling Load User",
                              "cpf": "#{randomCpf}",
                              "birthDate": "1991-03-20",
                              "clientId": "gatling-client",
                              "journeyType": "ONBOARDING",
                              "channel": "API"
                            }
                            """.trimIndent(),
                        ),
                    ).check(status().`is`(HTTP_CREATED))
                    .check(jsonPath("$.data.id").saveAs("personId")),
            ).exec(
                http("Get Person")
                    .get("/v1/people/#{personId}")
                    .header("Authorization", "Bearer #{accessToken}")
                    .check(status().`is`(HTTP_OK)),
            )

    init {
        setUp(
            scn.injectOpen(
                rampUsersPerSec(1.0).to(TARGET_RPS).during(Duration.ofSeconds(RAMP_SECONDS)),
                constantUsersPerSec(TARGET_RPS).during(Duration.ofSeconds(STEADY_SECONDS)),
            ),
        ).protocols(httpProtocol)
            .assertions(
                global().responseTime().percentile3().lt(MAX_P95_MS),
                global().failedRequests().percent().`is`(0.0),
            )
    }

    companion object {
        private const val HTTP_OK = 200
        private const val HTTP_CREATED = 201
        private const val MIN_CPF = 10_000_000_000L
        private const val MAX_CPF = 99_999_999_999L
        private const val TARGET_RPS = 10.0
        private const val RAMP_SECONDS = 5L
        private const val STEADY_SECONDS = 15L
        private const val MAX_P95_MS = 100
    }
}
