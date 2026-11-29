package jpfdantas.people.client.internal

import jpfdantas.people.config.ReloadableClientHttpRequestFactory
import jpfdantas.people.config.ServiceAccountAuthContext
import jpfdantas.people.config.TokenExchangeAccessTokenService
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpHeaders
import org.springframework.web.client.RestClient
import org.springframework.web.client.support.RestClientAdapter
import org.springframework.web.service.invoker.HttpServiceProxyFactory

@Configuration
class ContactPointsClientConfiguration {
    @Bean
    fun contactPointsHttpClient(
        @Value("\${integration.contact-points.base-url:http://localhost:8081}") baseUrl: String,
        requestFactory: ReloadableClientHttpRequestFactory,
        tokenExchangeService: TokenExchangeAccessTokenService,
    ): ContactPointsHttpClient {
        val restClient =
            RestClient
                .builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .requestInterceptor { request, body, execution ->
                    val token =
                        if (ServiceAccountAuthContext.isActive()) {
                            tokenExchangeService.resolveServiceAccountToken(SERVICE_ACCOUNT_REGISTRATION)
                        } else {
                            tokenExchangeService.exchangeFromCurrentSecurityContext(TOKEN_EXCHANGE_REGISTRATION)
                        }
                    request.headers.set(HttpHeaders.AUTHORIZATION, "Bearer $token")
                    execution.execute(request, body)
                }.build()
        val adapter = RestClientAdapter.create(restClient)
        return HttpServiceProxyFactory.builderFor(adapter).build().createClient(ContactPointsHttpClient::class.java)
    }

    companion object {
        const val TOKEN_EXCHANGE_REGISTRATION = "contact-points-token-exchange"
        const val SERVICE_ACCOUNT_REGISTRATION = "contact-points-service-account"
    }
}
