package jpfdantas.people.config

import jakarta.servlet.http.HttpServletResponse
import jpfdantas.people.common.GoogleErrorResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter
import org.springframework.security.web.SecurityFilterChain
import tools.jackson.databind.ObjectMapper

/**
 * Zero-Trust OAuth2 Resource Server configuration enforcing `people:write` on `/v1/` endpoints,
 * protecting Actuator admin endpoints with `ops:write`, and running [DistributedRateLimiter] post-auth.
 */
@Configuration
@EnableWebSecurity
class SecurityConfig(
    private val objectMapper: ObjectMapper,
    private val distributedRateLimiter: DistributedRateLimiter,
) {
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { auth ->
                auth
                    .requestMatchers("/actuator/health/**", "/actuator/info", "/actuator/prometheus")
                    .permitAll()
                    .requestMatchers("/actuator/loggers/**", "/actuator/refresh/**", "/actuator/modulith/**")
                    .hasAuthority("SCOPE_ops:write")
                    .requestMatchers("/v1/**")
                    .hasAuthority("SCOPE_people:write")
                    .anyRequest()
                    .authenticated()
            }.oauth2ResourceServer { oauth2 ->
                oauth2.jwt {}
            }.addFilterAfter(distributedRateLimiter, BearerTokenAuthenticationFilter::class.java)
            .exceptionHandling { exceptions ->
                exceptions
                    .authenticationEntryPoint { _, response, _ ->
                        writeError(
                            response = response,
                            error =
                                GoogleErrorResponse.ErrorBody(
                                    code = HttpStatus.UNAUTHORIZED.value(),
                                    message = "Authentication required",
                                    status = HttpStatus.UNAUTHORIZED.name,
                                ),
                        )
                    }.accessDeniedHandler { _, response, _ ->
                        writeError(
                            response = response,
                            error =
                                GoogleErrorResponse.ErrorBody(
                                    code = HttpStatus.FORBIDDEN.value(),
                                    message = "Insufficient permissions",
                                    status = HttpStatus.FORBIDDEN.name,
                                ),
                        )
                    }
            }.build()

    private fun writeError(
        response: HttpServletResponse,
        error: GoogleErrorResponse.ErrorBody,
    ) {
        response.status = error.code
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.writer.write(objectMapper.writeValueAsString(GoogleErrorResponse(error = error)))
    }
}
