package jpfdantas.performance

import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.time.Duration

/**
 * Burst simulation exercising the Redis Token Bucket DistributedRateLimiter (ADR-014, ADR-017).
 */
class RateLimitSimulation : Simulation() {
    private val baseUrl = System.getProperty("people.baseUrl", "http://localhost:8080")
    private val tokenUrl =
        System.getProperty("keycloak.tokenUrl", "http://localhost:8090/realms/portfolio/protocol/openid-connect/token")

    private val httpProtocol =
        http
            .baseUrl(baseUrl)
            .acceptHeader("application/json")

    private val scn =
        scenario("Rate Limiter Stress Scenario")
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
            ).repeat(BURST_REQUESTS)
            .on(
                exec(
                    http("Burst List People")
                        .get("/v1/people")
                        .header("Authorization", "Bearer #{accessToken}")
                        .check(status().`in`(HTTP_OK, HTTP_TOO_MANY_REQUESTS)),
                ),
            )

    init {
        setUp(
            scn.injectOpen(constantUsersPerSec(CONCURRENT_RPS).during(Duration.ofSeconds(DURATION_SECONDS))),
        ).protocols(httpProtocol)
            .assertions(
                global().successfulRequests().percent().gt(MIN_SUCCESS_PCT),
            )
    }

    companion object {
        private const val HTTP_OK = 200
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val BURST_REQUESTS = 60
        private const val CONCURRENT_RPS = 5.0
        private const val DURATION_SECONDS = 10L
        private const val MIN_SUCCESS_PCT = 95.0
    }
}
