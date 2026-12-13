package jpfdantas.people.performance

import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.Simulation
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import java.time.Duration

/**
 * Burst simulation exercising the Redis Token Bucket `DistributedRateLimiter` in `people` (ADR-014).
 */
class PeopleRateLimitSimulation : Simulation() {
    private val tokenUrl = PeoplePerformanceConfig.tokenUrl()

    private val scn =
        scenario("People Rate Limiter Burst Scenario")
            .exec { session ->
                session.set("accessToken", KeycloakTokenProvider.fetchAccessToken(tokenUrl))
            }.repeat(BURST_REQUESTS)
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
        ).protocols(PeoplePerformanceConfig.httpProtocol())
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
