# AGENTS.md — Guardrails de Arquitetura e Implementação

Regras obrigatórias para agentes de IA e desenvolvedores. Para versões exatas de dependências, consulte `gradle/libs.versions.toml` de cada projeto; para comandos operacionais, consulte `Makefile` (`make help`).

---

## 1. Fluxo Git e Worktrees

- **Leitura na branch default atualizada**: toda nova thread deve ler diretamente da branch default (`main`) atualizada em relação ao remoto (`origin/main`).
- **Escrita isolada em worktree**: qualquer alteração de arquivos deve ser feita em uma `git worktree` dedicada com branch própria criada a partir da branch default atualizada — nunca escreva diretamente no working tree da branch default.
- **Integração exclusiva via PR**: commits diretos e alterações diretas na branch default são proibidos; toda mudança deve passar por Pull Request (PR).

---

## 2. Estrutura e Modularidade (Spring Modulith)

- **Projetos Gradle isolados (sem build raiz)**: cada serviço (`people/`, `contact-points/`) e suíte isolada (`*/performance/`) possui seus próprios `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `config/detekt/detekt.yml`, migrações Flyway, `Containerfile`, Helm charts e coleção Bruno/OpenCollection. Infraestrutura compartilhada reside em `platform/`.
- **Pacotes flat (máx. 3–4 níveis)**: raízes `jpfdantas.people` e `jpfdantas.contactpoints`.
- **Encapsulamento Modulith**: mantenha `@Entity`, `*Repository`, `@RestController`, `*Request`, `*Response` e estratégias/workers internos dentro de `<modulo>.internal`. Exponha na raiz do módulo apenas `*Service` (ou cliente de fachada), `*Input`/`*Output` e `*Event`. Todo módulo deve passar em `ApplicationModules.of(...).verify()`.

---

## 3. Stack e Governança de Dependências (Spring-First)

- **BOMs e Version Catalog**: gerencie dependências pelos BOMs declarados em `gradle/libs.versions.toml` (`spring-boot-dependencies`, `spring-cloud-dependencies`, `spring-modulith-bom`). Nunca declare versão explícita em `build.gradle.kts` para bibliotecas gerenciadas pelos BOMs.
- **HTTP declarativo**: use **Spring HTTP Interfaces** (`@HttpExchange`, `@GetExchange`, `@PostExchange`, `@DeleteExchange`) sobre `RestClient`. Não use OpenFeign.
- **Resiliência, eventos e observabilidade**: `spring-cloud-starter-circuitbreaker-resilience4j`, `spring-boot-starter-opentelemetry` + Actuator e `@ApplicationModuleListener` (`spring-modulith-starter-jpa`).
- **Parametrização dinâmica separada**:
  - **Negócio / testes A/B**: sempre via **OpenFeature CNCF** (`dev.openfeature:sdk`) com provider Unleash — nunca acople regras de domínio diretamente a SDKs proprietários.
  - **Técnica / SRE**: via `@ConfigurationProperties(prefix = "technical")` + `@RefreshScope` (`TechnicalConfig`). Ao tratar `RefreshScopeRefreshedEvent`, garanta recriação limpa de timeouts `RestClient` e reconfiguração explícita de `CircuitBreakerRegistry` e `DistributedRateLimiter`.

---

## 4. Convenções Kotlin e API

- **Um tipo de topo por arquivo**: uma única classe, `object` ou `interface` de topo por arquivo `.kt`.
- **Aninhamento em payloads complexos**: subestruturas de `*Input`, `*Output`, `*Request` e `*Response` devem ser aninhadas dentro da respectiva classe externa.
- **Sufixos canônicos**: `*Controller`, `*Service`, `*Client`, `*Listener`, `*Repository`. Use `*Request`/`*Response` nas bordas HTTP e `*Input`/`*Output` nos serviços internos.
- **Proibido `*Impl`**: não crie interfaces de implementação única nem classes `*Impl`; use classes concretas diretas. Reserve interfaces para polimorfismo real (ex.: `JourneyExecutionStrategy`), `@HttpExchange` ou Spring Data repositories.
- **Parameter Object obrigatório**: funções e métodos de domínio/aplicação com mais de 2 argumentos devem encapsulá-los em uma `data class` dedicada (regra reforçada no Detekt).
- **Entidades JPA**: não use `data class` em `@Entity`; use classes comuns com `equals`/`hashCode` estáveis por identificador.
- **Google JSON Style Guide**: `GoogleDataResponse<T>` para item único, `GooglePageResponse<T>` para paginação e `GoogleErrorResponse` via `GlobalExceptionHandler` (`@RestControllerAdvice`), sem expor stacktraces.

---

## 5. Privacidade (LGPD), Segurança e Runtime

- **Zero PII em logs, outbox e telemetria**: nunca logue CPF, e-mail, telefone ou endereço em texto claro (use mascaramento explícito). Tabelas de Outbox (`event_publication`), `audit` e `journey_telemetry_events` devem persistir apenas identificadores/hashes pseudonimizados e metadados operacionais.
- **Propagação de anonimização**: a anonimização em `people` (LGPD Art. 18) deve propagar a eliminação/anonimização dos dados do titular para `contact-points`.
- **OAuth2 Token Exchange (RFC 8693) e cache L1/L2**:
  - Borda `people` exige escopo `people:write`; borda `contact-points` exige `contacts:write` e preserva `sub`/`act` na auditoria.
  - Cache L1/L2 (Redis) deve usar chave composta por `clientRegistrationId + scopes + SHA-256(subjectToken)` (ou `sub + scopes`), TTL `max(0, expiresIn - 30s)` e serialização JSON compatível com GraalVM AOT.
- **Rate Limiter (`Redis + Lua`)**: executado pós-autenticação, com política **fail-open** se o Redis falhar (registrando métrica sem derrubar tráfego legítimo) e retorno `HTTP 429` no padrão Google JSON Style com `Retry-After`.
- **Actuator isolado**: endpoints administrativos (`/actuator/loggers`, `/actuator/refresh`, `/actuator/modulith`) rodam isolados em `management.server.port=9090` ou exigem escopo `ops:write` — nunca expostos sem autenticação na porta `8080`.
- **GraalVM AOT e OCI**: serviços escutam na porta HTTP `8080`; `Containerfile` dual-target (`dev` layered e `native` distroless) com build context na raiz do respectivo serviço; registre scripts (`.lua`) e reflection hints necessários em `RuntimeHintsRegistrar`.

---

## 6. Validação

- Antes de concluir alterações de código, execute os alvos pertinentes do `Makefile` (especialmente `make lint` e `make test`).
