package jpfdantas.people.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.oauth2.client.ClientCredentialsOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.DelegatingOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.TokenExchangeOAuth2AuthorizedClientProvider
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient
import org.springframework.security.oauth2.client.endpoint.RestClientTokenExchangeTokenResponseClient
import org.springframework.web.client.RestClient

@Configuration
class RedisTokenExchangeClientConfiguration {
    @Bean
    fun tokenExchangeAuthorizedClientProvider(
        requestFactory: ReloadableClientHttpRequestFactory,
    ): OAuth2AuthorizedClientProvider {
        val restClient = RestClient.builder().requestFactory(requestFactory).build()
        val tokenExchangeResponseClient =
            RestClientTokenExchangeTokenResponseClient().apply {
                setRestClient(restClient)
            }
        val tokenExchangeProvider =
            TokenExchangeOAuth2AuthorizedClientProvider().apply {
                setAccessTokenResponseClient(tokenExchangeResponseClient)
            }
        val clientCredentialsResponseClient =
            RestClientClientCredentialsTokenResponseClient().apply {
                setRestClient(restClient)
            }
        val clientCredentialsProvider =
            ClientCredentialsOAuth2AuthorizedClientProvider().apply {
                setAccessTokenResponseClient(clientCredentialsResponseClient)
            }
        return DelegatingOAuth2AuthorizedClientProvider(tokenExchangeProvider, clientCredentialsProvider)
    }
}
