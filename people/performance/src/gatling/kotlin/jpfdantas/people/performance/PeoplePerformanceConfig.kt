package jpfdantas.people.performance

import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpProtocolBuilder
import java.util.concurrent.ThreadLocalRandom

/**
 * Shared configuration and synthetic test-data helpers for isolated `people` Gatling simulations.
 */
object PeoplePerformanceConfig {
    private const val MIN_CPF = 10_000_000_000L
    private const val MAX_CPF = 99_999_999_999L
    private const val MIN_PHONE_SUFFIX = 1_000_000L
    private const val MAX_PHONE_SUFFIX = 9_999_999L

    fun baseUrl(): String = System.getProperty("people.baseUrl", "http://localhost:8080")

    fun tokenUrl(): String =
        System.getProperty("keycloak.tokenUrl", "http://localhost:8090/realms/portfolio/protocol/openid-connect/token")

    fun targetRps(defaultRps: Double): Double =
        System.getProperty("people.targetRps", defaultRps.toString()).toDouble()

    fun httpProtocol(): HttpProtocolBuilder =
        http
            .baseUrl(baseUrl())
            .acceptHeader("application/json")
            .contentTypeHeader("application/json")

    fun randomCpf(): String = ThreadLocalRandom.current().nextLong(MIN_CPF, MAX_CPF).toString()

    fun randomPhoneE164(): String {
        val suffix = ThreadLocalRandom.current().nextLong(MIN_PHONE_SUFFIX, MAX_PHONE_SUFFIX)
        return "+551199$suffix"
    }
}
