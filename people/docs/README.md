# Bounded Context: `people`

Microsserviço responsável por cadastro de titulares, gestão de consentimento (LGPD Art. 7º/8º/14), orquestração dinâmica de jornadas via OpenFeature/Unleash (ADR-019), anonimização irreversível (LGPD Art. 18) e auditoria imutável via Outbox do Spring Modulith (ADR-008).

## Módulos Spring Modulith (`jpfdantas.people`)

| Módulo | Responsabilidade |
| :--- | :--- |
| `common` | Envelopes Google JSON Style (`GoogleDataResponse`, `GooglePageResponse`, `GoogleErrorResponse`), `GlobalExceptionHandler`, `PiiMasker`, `ActorContextResolver` |
| `config` | Segurança OAuth2 (`people:write`, `ops:write`), `DistributedRateLimiter` (Redis + Lua fail-open), `TokenExchangeAccessTokenService` (RFC 8693 + cache L1/L2), `OpenFeatureConfig`, `TechnicalConfig` (`@RefreshScope`), `RuntimeHintsConfig` |
| `client` | Interface declarativa `@HttpExchange` (`ContactPointsHttpClient`) + `ContactPointsClient` com CircuitBreaker Resilience4j |
| `journey` | Estratégias dinâmicas (`JourneyExecutionStrategy`) avaliadas in-memory via OpenFeature (`journey-execution-config`) |
| `registration` | Cadastro e consulta de titulares (`POST /v1/people`, `GET /v1/people`, `GET /v1/people/{personId}`), validação de menores (Art. 14) |
| `consent` | Concessão, listagem e revogação de consentimentos (`POST/GET /v1/people/{personId}/consents`, `DELETE /v1/people/{personId}/consents/{consentId}`) |
| `anonymization` | Direito ao esquecimento (`POST /v1/people/{personId}/anonymize`) com propagação para `contact-points` |
| `audit` | Listeners transacionais (`@ApplicationModuleListener`) gravando trilha pseudonimizada (`audit_trail`) e telemetria A/B sem PII (`journey_telemetry_events`) |

## Portas e Segurança

- **Porta HTTP da API (`8080`)**: exige JWT com escopo `people:write` em `/v1/**`.
- **Porta de Management (`9090`)**: isola `/actuator/loggers`, `/actuator/refresh`, `/actuator/modulith`, `/actuator/health` e `/actuator/prometheus` (também protegidos por `ops:write` se acessados via porta `8080`).
