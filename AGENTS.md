# AGENTS.md — Contrato Arquitetural e Guardrails de Implementação

Este arquivo é o contrato técnico **inegociável** para humanos e agentes de IA que atuam neste repositório. Todas as decisões abaixo derivam das 21 ADRs registradas em `PLAN.md`.

---

## 1. Arquitetura, Nomenclatura e Estrutura (ADR-001, ADR-002, ADR-003)

- **Contextos Delimitados**: `people/` (titulares, consentimento, jornadas, anonimização LGPD) e `contact-points/` (endereços/CEP, telefones E.164, e-mails RFC 5322).
- **Co-localização (Context-First)**: Código Kotlin, configuração Gradle própria (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `config/detekt/detekt.yml`), migrações Flyway, `Containerfile`, Helm charts (`deploy/helm/`), coleção Bruno (`collection/`) e docs residem sob a raiz de cada componente, sem Gradle raiz compartilhado. Infraestrutura compartilhada reside em `platform/`.
- **Pacotes Flat (máx. 3–4 níveis)**:
  - Raiz: `jpfdantas.people` e `jpfdantas.contactpoints`.
  - Módulos Spring Modulith:
    - `people`: `common`, `config`, `client`, `journey`, `registration`, `consent`, `anonymization`, `audit`.
    - `contact-points`: `common`, `config`, `address`, `phone`, `email`.
  - Use subpacote `internal` para ocultar todos os detalhes internos de cada módulo Modulith (`@Entity`, `*Repository`, `@RestController`, `*Request`, `*Response`, estratégias/workers internos); mantenha na raiz de cada módulo de domínio apenas o `*Service` (ou cliente de fachada), seus `*Input`/`*Output` e eventos de domínio (`*Event`).
  - Todo módulo de domínio deve passar em `ApplicationModules.of(...).verify()`.

---

## 2. Governança de Dependências e Stack Oficial (ADR-004, ADR-007, ADR-008)

- **BOMs Obrigatórios**:
  - `org.springframework.boot:spring-boot-dependencies` (`4.1.2`)
  - `org.springframework.cloud:spring-cloud-dependencies` (`2025.1.2`)
  - `org.springframework.modulith:spring-modulith-bom` (`2.1.2`)
- **Proibição de versões hardcoded para libs gerenciadas**: Nenhuma dependência coberta pelos BOMs pode declarar versão explícita em `build.gradle.kts`.
- **Version Catalog**: Plugins e dependências externas aos BOMs Spring (OpenFeature, Unleash, MockK, Toxiproxy, Ktlint, Detekt, Dependency Analysis, Gatling) são declarados exclusivamente no `gradle/libs.versions.toml` local de cada projeto (`people/gradle/libs.versions.toml`, `contact-points/gradle/libs.versions.toml`, `platform/performance/gradle/libs.versions.toml`).
- **Spring-First (Sem OpenFeign)**:
  - Clientes HTTP declarativos devem usar **Spring HTTP Interfaces** (`@HttpExchange`, `@GetExchange`, `@PostExchange`, `@DeleteExchange`) sobre `RestClient`.
  - Resiliência via `spring-cloud-starter-circuitbreaker-resilience4j`.
  - Configuração dinâmica técnica via `spring-cloud-context` (`@RefreshScope`).
  - Observabilidade nativa via `spring-boot-starter-opentelemetry` + Actuator.
  - Eventos transacionais via `spring-modulith-starter-jpa` (`@ApplicationModuleListener`).

---

## 3. Convenções de Código Kotlin (ADR-010, ADR-011, ADR-021)

- **Um tipo de topo por arquivo**: Adote o padrão estilo Java de uma única classe, `object` ou `interface` de topo por arquivo `.kt`.
- **Aninhamento em payloads complexos**: Classes dependentes usadas como subestruturas de payloads (`*Input`, `*Output`, `*Request`, `*Response`) devem ser aninhadas dentro de suas respectivas classes externas (ex.: `GoogleErrorResponse.ErrorBody.FieldErrorDetail`).
- **Sufixos Canônicos**: `*Controller`, `*Service`, `*Client`, `*Listener`, `*Repository`.
- **DTOs**: `*Request` / `*Response` nas bordas HTTP; `*Input` / `*Output` em serviços internos.
- **Proibição de `*Impl`**: Não crie interfaces de implementação única nem classes `*Impl`. Use classes concretas diretas; reserve interfaces apenas para polimorfismo real (ex.: `JourneyExecutionStrategy`) ou `@HttpExchange` / Spring Data repositories.
- **Parameter Object Obrigatório**: Funções e métodos de domínio/aplicação com mais de 2 argumentos devem encapsulá-los em uma `data class` dedicada (regra reforçada pelo Detekt 2.0 `LongParameterList` com `allowedFunctionParameters: 2`).
- **Entidades JPA**: Não utilize `data class` em `@Entity` JPA; use classes comuns com construtores claros e `equals`/`hashCode` estáveis por identificador.
- **Google JSON Style Guide**:
  - Item único: `GoogleDataResponse<T>` (`apiVersion`, `data`).
  - Paginação: `GooglePageResponse<T>` (`items`, `pageIndex`, `pageSize`, `totalItems`, `totalPages`, `hasNext`, `hasPrevious`).
  - Erros: `GoogleErrorResponse` via `GlobalExceptionHandler` (`@RestControllerAdvice`), sem expor stacktraces internos.

---

## 4. Privacidade, LGPD e Segurança Zero-Trust (ADR-006, ADR-014, ADR-016, ADR-020)

- **ZERO PII em Logs, Eventos e Telemetria**:
  - **É estritamente proibido** logar CPF, e-mail, telefone ou endereço em texto claro. Use mascaramento explícito quando necessário.
  - Tabelas de Outbox (`event_publication`), `audit` e `journey_telemetry_events` devem persistir apenas identificadores/hashes pseudonimizados (`personId`, `subjectHash`) e metadados operacionais — nunca PII bruta.
- **Propagação de Anonimização**: A anonimização em `people` (Art. 18 LGPD) deve propagar a eliminação/anonimização dos dados do titular para `contact-points`.
- **OAuth2 Token Exchange (RFC 8693) & Cache L1/L2**:
  - Borda `people`: exige escopo `people:write`.
  - Borda `contact-points`: exige escopo `contacts:write` e preserva `sub`/`act` na auditoria.
  - Cache L1/L2 (Redis) de tokens trocados deve usar chave composta por `clientRegistrationId + scopes + SHA-256(subjectToken)` (ou `sub + scopes`), TTL `max(0, expiresIn - 30s)` e serialização JSON compatível com GraalVM AOT.
- **DistributedRateLimiter (Redis + Lua)**:
  - Executado pós-autenticação (chaveado por `sub`/`clientId`, fallback por IP em rotas públicas).
  - Política **fail-open** em indisponibilidade/partição do Redis, registrando métrica/alerta sem derrubar o tráfego legítimo.
  - Retorno `HTTP 429` no padrão Google JSON Style com cabeçalho `Retry-After`.
- **Segurança do Actuator**:
  - Nunca exponha `/actuator/loggers`, `/actuator/refresh` ou `/actuator/modulith` sem autenticação na porta `8080`.
  - Endpoints administrativos rodam isolados em `management.server.port=9090` (não roteado pelo Gateway API) ou protegidos por escopo `ops:write`.

---

## 5. Parametrização Dinâmica: Negócio vs. Técnica (ADR-019, ADR-020)

- **Negócio e Experimentação A/B**: Sempre via **OpenFeature CNCF** (`dev.openfeature:sdk`) + provider Unleash (`dev.openfeature.contrib.providers:unleash`). Nunca acople regras de domínio diretamente a SDKs proprietários.
- **Técnica e SRE**: Via `TechnicalConfig` (`@ConfigurationProperties(prefix = "technical")` + `@RefreshScope`). Ao receber `RefreshScopeRefreshedEvent`, garanta recriação limpa de timeouts `RestClient` e reconfiguração explícita do `CircuitBreakerRegistry` e `DistributedRateLimiter`.

---

## 6. GraalVM Native Image, OCI & Qualidade (ADR-009, ADR-013, ADR-021)

- **Portas**: Aplicações escutam na porta HTTP `8080` (`9090` management interno).
- **OCI Dual-Target**: `Containerfile` com build context na raiz do respectivo projeto (`people/` ou `contact-points/`); alvo `dev` usando `java -Djarmode=tools -jar app.jar extract --layers` e alvo `native` sobre `gcr.io/distroless/cc-debian13:nonroot`.
- **AOT & Hints**: Registre recursos (`scripts/*.lua`) e reflection hints necessários em `RuntimeHintsRegistrar`.
- **Comandos Canônicos de Validação**:
  - `make lint` (`gradle -p <projeto> ktlintCheck detekt buildHealth` em `people`, `contact-points` e `platform/performance`)
  - `make format` (`gradle -p <projeto> ktlintFormat`)
  - `make test` (`gradle -p people test && gradle -p contact-points test`)
  - `make dev-images` / `make native-images`
  - `make test-api` (`bru run <colecao> -r --env local`)
  - `make perf-test` (`gradle -p platform/performance gatlingRun`)
