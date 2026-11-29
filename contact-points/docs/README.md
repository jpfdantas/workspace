# Bounded Context: `contact-points`

Microsserviço responsável pelo armazenamento, normalização, consulta de CEP e anonimização de pontos de contato (endereços, telefones E.164 e e-mails RFC 5322), protegido por OAuth2 Resource Server e preparado para receber tokens trocados via RFC 8693 (`sub` + claim `act`).

## Módulos Spring Modulith (`jpfdantas.contactpoints`)

| Módulo | Responsabilidade |
| :--- | :--- |
| `common` | Envelopes Google JSON Style, `GlobalExceptionHandler`, `PiiMasker`, `ActorContextResolver` (extrai `sub` e `act.sub`), `PersonContactAnonymizer` e `DELETE /v1/contact-points/people/{personId}` |
| `config` | Segurança OAuth2 (`contacts:write`, `ops:write`), `TechnicalConfig` (`@RefreshScope`), `RuntimeHintsConfig` |
| `address` | Endereços (`POST/GET /v1/contact-points/addresses`) e consulta/normalização de CEP (`GET /v1/contact-points/addresses/cep/{postalCode}`) |
| `phone` | Telefones E.164 por canal `SMS`/`WHATSAPP`/`VOICE` (`POST/GET /v1/contact-points/phones`) |
| `email` | E-mails RFC 5322 normalizados (`POST/GET /v1/contact-points/emails`) |

## Portas e Segurança

- **Porta HTTP da API (`8080`, mapeada para `8081` no `compose.yml`)**: exige JWT com escopo `contacts:write` em `/v1/**`.
- **Porta de Management (`9090`, mapeada para `9091` no `compose.yml`)**: expõe probes, métricas Prometheus, `/actuator/loggers`, `/actuator/refresh` e `/actuator/modulith`.
