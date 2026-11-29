# Plano Arquitetural e de Implementação: Backend & DevOps Portfolio

Este documento serve como a especificação técnica formal e o roteiro de implementação para o portfólio de engenharia de software sênior (Backend Kotlin / Spring Boot 4 + DevOps/Platform Cloud-Agnostic).

---

## 1. Visão Geral e Filosofia do Projeto

O objetivo deste repositório é demonstrar o mais alto nível de domínio sobre o ecossistema **Spring**, **GraalVM Native Image**, **Developer Experience (DX)**, **Arquitetura de Microsserviços Distribuídos**, **Segurança Zero-Trust (OAuth2 Token Exchange RFC 8693 com Cache Distribuído no Redis)**, **Testes de Performance (Gatling Kotlin DSL)**, **Engenharia de Caos (Chaos Engineering com Toxiproxy e Chaos Mesh CNCF)**, **Parametrização Dinâmica de Negócio e Testes A/B (Unleash AGPLv3 e OpenFeature CNCF)**, **Parametrização Técnica Dinâmica (Kubernetes ConfigMaps, Spring Cloud Context `@RefreshScope` e Actuator)**, **Qualidade Estática & DevSecOps Shift-Left (Ktlint, Detekt, Dependency Analysis, Trivy CNCF e Gitleaks)** e ferramentas de infraestrutura agnósticas (Kubernetes, Helm, CNCF Observability e Terraform).

O projeto adota uma filosofia **Spring-First, Cloud-Native (12-Factor App com portas internas padronizadas em 8080), Agnóstica a Fornecedores (OCI Containerfile & compose.yml compatíveis com Podman/Docker), GraalVM AOT, Imagens Mínimas Distroless, Flat Design, API Google JSON Style, Resiliência Distribuída Nativa (Redis Token Bucket), Decomposição de Domínio Rica, Segurança Avançada (Token Exchange + Redis Cache L1/L2), Testabilidade Viva (Bruno/OpenCollection + Gatling), Resiliência Empiricamente Comprovada por Caos, Governança Aberta (Unleash + OpenFeature), Operação Ágil de SRE (Live Reload Técnico sem Pod Restart) e Rigor Estático/DevSecOps Desacoplado (Inner Loop ultra-rápido via Gradle vs. Outer Loop rigoroso via CI/CD)**: prioriza-se a solução oficial do ecossistema com uma separação clara entre **Inner Loop** (desenvolvimento local com feedback instantâneo via Spring Boot Layer Tools, Ktlint e Detekt) e **Outer Loop** (compilação nativa com GraalVM, portões de segurança Trivy/Gitleaks e produção em Kubernetes).

---

## 2. Registro de Decisões Arquiteturais (ADRs e Racional Técnico)

### ADR-001: Nomenclatura Idiomática Orientada a Recursos (`people` e `contact-points`)
- **Status**: Aprovado
- **Decisão**: Adotar substantivos plurais em inglês nos nomes dos componentes e recursos: **`people`** e **`contact-points`**, refletindo as rotas HTTP (`/v1/people`, `/v1/contact-points`), namespaces do Kubernetes, charts Helm e pacotes raiz (`jpfdantas.people` e `jpfdantas.contactpoints`).
- **Justificativa**: Correção idiomática e alinhamento estrito com as diretrizes de Resource-Oriented Design (Google AIP-121).

---

### ADR-002: Estrutura de Pacotes Flat (Filosofia Go & Convenção Spring Modulith)
- **Status**: Aprovado
- **Decisão**: Adotar hierarquia de pacotes **flat** com **no máximo 3 a 4 níveis**:
  - **Nível 1 & 2 (Namespace & Projeto)**: `jpfdantas.people` / `jpfdantas.contactpoints`.
  - **Nível 3 (Módulos de Domínio do Spring Modulith)**: `registration`, `consent`, `anonymization`, `audit`, `journey`, `common`.
  - **Nível 4 (Encapsulamento / Opcional)**: Apenas quando necessário ocultar detalhes de implementação, utiliza-se o subpacote **`internal`**.
- **Justificativa**: Encapsulamento automatizado via Spring Modulith (`ApplicationModules.verify()`) e ergonomia inspirada na simplicidade do Go.

---

### ADR-003: Arquitetura Vertical e Orientada a Contexto (Context-First & Co-location)
- **Status**: Aprovado
- **Decisão**: Co-localizar sob a raiz de cada componente (`people/`, `contact-points/` e `platform/performance/`) todo o seu ecossistema, incluindo sua própria raiz Gradle isolada (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `config/detekt/detekt.yml`), código Kotlin, migrações Flyway, `Containerfile`, Helm charts, documentação do domínio e a coleção de testes de API (Bruno/OpenCollection). A infraestrutura agnóstica compartilhada é isolada em **`platform/`** (Platform Engineering), sem build Gradle unificado na raiz do repositório.
- **Justificativa**: Alta coesão, zero dispersão geográfica do domínio e densidade máxima da janela de contexto para agentes de IA e desenvolvedores.

---

### ADR-004: Governança Estrita de Dependências via BOMs Oficiais e Version Catalog
- **Status**: Aprovado
- **Decisão**:
  1. Utilizar **Spring Boot 4 (`4.1.2`)** com **Spring Framework 7**, **Kotlin (`2.3.21`, sujeito a alinhamento fino com o release compatível do `dev.detekt`)** e o plugin de compilação nativa (`1.1.14`) amarrados aos BOMs oficiais:
     - **`org.springframework.boot:spring-boot-dependencies:4.1.2`**
     - **`org.springframework.cloud:spring-cloud-dependencies:2025.1.2+`** (release train Oakwood compatível com Spring Boot 4.1.x)
     - **`org.springframework.modulith:spring-modulith-bom:2.1.2`**
  2. Nenhuma biblioteca gerenciada por esses BOMs declarará versão explícita nos `build.gradle.kts`.
  3. Dependências e plugins fora dos BOMs Spring (OpenFeature, Unleash Java Client, MockK, Toxiproxy, Detekt, Ktlint, Dependency Analysis, Gatling) são centralizados no **`gradle/libs.versions.toml`** (Gradle Version Catalog) próprio de cada projeto isolado.
- **Justificativa**: Compatibilidade determinística validada pelo ecossistema Spring e governança centralizada para bibliotecas externas.

---

### ADR-005: Duplo Guardrail de Governança (`AGENTS.md` + `README.md`)
- **Status**: Aprovado
- **Decisão**: Criar o **`AGENTS.md`** como contrato inegociável para agentes de IA e humanos (regras dos BOMs e Version Catalog, compilação nativa, convenções de código limpo, proibições de logar/persistir PII em eventos, comandos de validação) e o **`README.md`** como vitrine técnica.
- **Justificativa**: Preservação contínua da arquitetura contra desvios ou alucinações de IAs e demonstração imediata de senioridade técnica.

---

### ADR-006: Arquitetura Orientada a Privacidade (Privacy-by-Design / LGPD)
- **Status**: Aprovado
- **Decisão**: Incorporar os princípios da **LGPD (Lei 13.709/2018)** diretamente no núcleo de `people` e propagá-los para `contact-points`:
  - Gestão formal de consentimento (Art. 7º/8º) e regras para menores (Art. 14).
  - Direito de eliminação / anonimização irreversível com hashes criptográficos saltados (Art. 18, VI e Art. 16), **incluindo propagação de anonimização/exclusão para `contact-points`** via cliente HTTP resiliente (`@HttpExchange` + CircuitBreaker) ou reconciliação assíncrona via Outbox.
  - Trilha imutável de auditoria (Art. 37) e tabela de outbox/telemetria (`event_publication`, `audit`, `journey_telemetry_events`) armazenando **exclusivamente identificadores/hashes pseudonimizados (`personId`, `subjectHash`) e metadados — nunca PII em texto claro**, garantindo que o direito ao esquecimento não deixe rastros pessoais em eventos.
  - Mascaramento proativo de PII (CPF, e-mail, telefone) nos logs da aplicação.

---

### ADR-007: Filosofia Spring-First e Modernização HTTP (Sem OpenFeign)
- **Status**: Aprovado
- **Decisão**: **Eliminar completamente o OpenFeign**. Para clientes HTTP declarativos, utilizar as **Spring HTTP Interfaces** (`@HttpExchange`, `@GetExchange`, `@DeleteExchange`) nativas do Spring Framework 7 com `RestClient`.
- **Outras Tecnologias Oficiais Adotadas**:
  1. **Resiliência e Circuit Breaker**: **`spring-cloud-starter-circuitbreaker-resilience4j`**.
  2. **Parametrização Dinâmica em Runtime**: **`spring-cloud-context`** (`@RefreshScope`).
  3. **Segurança e Criptografia**: **`spring-boot-starter-security`** e **`spring-security-crypto`**.
  4. **Auditoria e Ciclo de Vida da Entidade**: **Spring Data JPA Auditing**.
  5. **Observabilidade e Métricas**: **`spring-boot-starter-opentelemetry`** (suporte nativo do Spring Boot 4 para Traces, Métricas e Logs via OTLP + `ObservationRegistry`) integrado ao Spring Actuator (`/actuator/prometheus`).

---

### ADR-008: Adoção do Spring Modulith para Modularidade e Eventos Transacionais
- **Status**: Aprovado
- **Decisão**: Adotar o **Spring Modulith (`spring-modulith-bom:2.1.2`)**:
  1. **Verificação Arquitetural Automatizada**: `ApplicationModules.of(...).verify()` garantindo encapsulamento estrito dos pacotes `internal`.
  2. **Transactional Event Publication (Outbox JPA)**: Uso de `@ApplicationModuleListener` e `spring-modulith-starter-jpa` para persistência transacional de eventos pseudonimizados (`PersonCreatedEvent`, `ConsentGrantedEvent`, `PersonAnonymizedEvent`) com garantia de entrega pós-commit.
  3. **Documentação Viva (Living Documentation)**: Geração automatizada de diagramas C4 e PlantUML a partir dos módulos.
  4. **Actuator Insight**: Exposição protegida de `/actuator/modulith`.

---

### ADR-009: Compilação Nativa (GraalVM / Spring AOT) com Imagem Mínima `cc-debian13:nonroot`
- **Status**: Aprovado
- **Decisão**: Para o ciclo de entrega de produção (Outer Loop / Kubernetes), utilizar compilação nativa com **GraalVM / Spring AOT** empacotada sobre a imagem **`gcr.io/distroless/cc-debian13:nonroot`**:
  1. **Runtime C/C++ Mínimo (~29MB)**: Exclusivamente `glibc`, `libgcc_s`, `libstdc++`, `zlib`, certificados CA e `tzdata`.
  2. **Segurança Máxima (Non-Root UID 65532)**: Sem shell, sem gerenciador de pacotes, atendendo ao Kubernetes Restricted Pod Security Standard.
  3. **Inicialização Instantânea (~50ms) e Baixo Consumo de Memória (~40MB RSS)** com imagem final < 75MB.
  4. **Higiene AOT Contínua (`RuntimeHintsRegistrar`)**: Manter registro explícito de recursos (`scripts/*.lua`, migrações) e reflection hints (OpenFeature/Unleash, payloads de API, `@RefreshScope`), validando `nativeCompile` cedo (ao final da Fase 2) antes do empacotamento em Kubernetes.

---

### ADR-010: Convenções de Código, Nomenclatura e Design Patterns
- **Status**: Aprovado
- **Decisão**: Estabelecer convenções canônicas estritas:
  1. **Sufixos Canônicos**: `*Controller`, `*Service`, `*Client`, `*Listener`, `*Repository`.
  2. **Convenções de DTOs**: `*Request` e `*Response` para bordas HTTP; `*Input` e `*Output` para camadas internas e de serviço.
  3. **Padrão Parameter Object Obrigatório**: Métodos e funções de domínio/aplicação com mais de 2 argumentos devem encapsulá-los em um objeto dedicado (`data class`). Construtores de `data class` (ex.: `GooglePageResponse`), entidades JPA (`@Entity`) e injeção de dependências em classes Spring (`@Service`, `@RestController`, `@Configuration`) são explicitamente isentados dessa restrição na configuração do Detekt.
  4. **Proibição Estrita de `*Impl` e Interfaces de Implementação Única**: Classes de serviço concretas diretas. Interfaces apenas para polimorfismo real (ex.: `JourneyExecutionStrategy`) ou interfaces declarativas do Spring.

---

### ADR-011: Paginação e Tratamento Global de Erros (Google JSON Style Guide)
- **Status**: Aprovado
- **Decisão**: Adotar a especificação oficial do **Google JSON Style Guide**:
  1. **Envelope de Resposta Paginada (`GooglePageResponse`)**: Envelope `{ "apiVersion": "1.0", "data": { "items": [...], "pageIndex": 0, "pageSize": 20, "totalItems": 150, "totalPages": 8, "hasNext": true, "hasPrevious": false } }`.
  2. **Envelope de Resposta para Item Único (`GoogleDataResponse`)**: Wrapper `{ "apiVersion": "1.0", "data": { ... } }`.
  3. **Envelope de Erro Global (`GoogleErrorResponse`)**: Wrapper `{ "apiVersion": "1.0", "error": { "code": 400, "message": "...", "status": "BAD_REQUEST", "errors": [ ... ] } }`.
  4. **Tratamento Centralizado via `GlobalExceptionHandler`**: `@RestControllerAdvice` capturando validações de DTO, regras de negócio e erros de infraestrutura sem expor stacktrace interno.

---

### ADR-012: Suíte de Testes Manuais com Bruno API Client & OpenCollection
- **Status**: Aprovado
- **Decisão**: Adotar o **Bruno API Client** e a especificação aberta **OpenCollection**, co-localizada sob `collection/` em cada componente:
  1. **Estrutura Espelhada por Contexto**: pastas refletindo os módulos de negócio.
  2. **Convenção Padronizada (OpenCollection YAML)**: `<metodo>-<recurso>-<descricao-caso>.yml` (com `opencollection.yml` na raiz da coleção e `folder.yml` ordenando pastas).
  3. **Ambientes Declarativos**: `environments/local.yml` (incluindo obtenção automatizada de token OAuth2 contra o Keycloak local).
  4. **Execução Automatizada via CLI**: `bru run <colecao> -r --env local` integrado no `Makefile` e CI.

---

### ADR-013: Otimização de Build OCI, Vendor Neutrality (`Containerfile` & `compose.yml`) e Estratégia Dual-Target
- **Status**: Aprovado
- **Decisão**:
  1. **Agnosticismo OCI e Compatibilidade Podman/Docker**: Adotar exclusivamente `Containerfile` e `compose.yml`, com `Makefile` parametrizado para operar nativamente com **Podman (`podman` / `podman compose`)** ou Docker e **Gradle nativo (`gradle`, sem Wrapper)** pré-instalado no Dev Container / `smolvm`.
  2. **Contexto de Build na Raiz do Projeto**: Os `Containerfile`s de `people/` e `contact-points/` recebem a **raiz do respectivo projeto (`people/` ou `contact-points/`) como build context** para acessar apenas seus próprios `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties` e `gradle/libs.versions.toml`.
  3. **Estratégia Dual-Target no `Containerfile`**:
     - **Alvo `dev` (Inner Loop - Layered JVM em ~2 segundos de rebuild)**: Extração de camadas com Spring Boot 4 (`java -Djarmode=tools -jar app.jar extract --layers --destination extracted`), mantendo `dependencies/` cacheadas e invalidando apenas `application/` (~1MB) ao alterar código Kotlin.
     - **Alvo `native` (Outer Loop / Produção em Kubernetes)**: Compilação GraalVM AOT gerando executável estrito sobre `gcr.io/distroless/cc-debian13:nonroot`.
  4. **Integração no `Makefile`**: `make dev-images` para imagens locais rápidas em camadas e `make native-images` para imagens de produção.

---

### ADR-014: Rate Limiting Distribuído Nativo com Redis (Token Bucket via Script Lua)
- **Status**: Aprovado
- **Decisão**: Implementar a **solução nativa com Spring Data Redis e Script Lua de Token Bucket**:
  1. **Algoritmo Token Bucket Contínuo**: Modelo oficial do Spring Cloud Gateway com recarga por timestamp (sem *boundary bursts*).
  2. **Zero Dependências Fora do BOM**: Exclusivamente `spring-boot-starter-data-redis` com driver Lettuce, com o script `.lua` registrado no `RuntimeHintsRegistrar` para imagem nativa.
  3. **Posicionamento do Filtro & Chaveamento**: Executado após a camada de autenticação (`SecurityFilterChain`) para rate-limit por `sub`/`clientId` em rotas autenticadas, com fallback para IP confiável em rotas públicas.
  4. **Degradação Fail-Open na Indisponibilidade do Redis**: Caso o Redis sofra partição de rede (validado por `redis-partition.yaml` na ADR-018), o filtro adota política **fail-open**, liberando a requisição com registro de métrica/alerta de degradação para evitar indisponibilidade total do negócio.
  5. **Retorno Padronizado Google JSON Style (HTTP 429 com `Retry-After`)**.

---

### ADR-015: Decomposição de Domínio (`people` & `contact-points`), Integração Declarativa e Padronização de Portas
- **Status**: Aprovado
- **Decisão**:
  1. **Padronização da Porta Interna em `8080`**: Todas as aplicações escutam internamente na porta HTTP **`8080`** (`server.port=8080`).
     - No **`platform/compose.yml`**: mapeamento `8080:8080` para `people` e `8081:8080` para `contact-points` (com portas de management/actuator isoladas em `9090`).
     - No **Kubernetes**: Service `people:8080` e Service `contact-points:8080` roteados via **Kubernetes Gateway API** (`HTTPRoute`).
  2. **Microsserviço `people`**: Gestão de titulares, filiação, termos de consentimento, jornadas dinâmicas e direito ao esquecimento (LGPD).
  3. **Microsserviço `contact-points`**: Gestão e enriquecimento de pontos de contato (endereços com busca de CEP, telefones e e-mails) e endpoint de anonimização/remoção acionado por `people`.
  4. **Integração Declarativa com Spring HTTP Interfaces**: Interface tipada (`@HttpExchange` + `RestClient`) consumindo `contact-points`.
  5. **Resiliência e Fallback com Spring Cloud CircuitBreaker (Resilience4j)**.
  6. **Rastreamento Distribuído OpenTelemetry (`spring-boot-starter-opentelemetry` + W3C TraceContext)** cruzando ambos os serviços.

---

### ADR-016: Segurança Leste-Oeste com OAuth2 Token Exchange (RFC 8693) e Cache Distribuído com Redis
- **Status**: Aprovado
- **Decisão**: Implementar a especificação oficial **OAuth2 Token Exchange (IETF RFC 8693 / On-Behalf-Of Flow)** associada a um **Cache de Dois Níveis (L1 Local + L2 Distribuído no Redis com TTL automático)**:
  1. **Encapsulamento Total**: O cliente externo apenas necessita do escopo `people:write`.
  2. **Troca Criptográfica de Tokens**: O `people` solicita a troca de token no Keycloak obtendo um token derivado com `contacts:write`, `sub: user-123` e `act: people-service`.
  3. **Cache L1/L2 Seguro e GraalVM-Ready**:
     - **Chaveamento Estrito por Titular**: A chave do cache deve incluir obrigatoriamente `clientRegistrationId + scopes + SHA-256(subjectToken)` (ou `sub` + `scopes`), **impedindo absolutamente vazamento ou reuso de tokens entre usuários distintos**.
     - **TTL Atômico com Margem de Segurança**: Expiração configurada como `max(0, expiresIn - 30s)` para evitar servir tokens expirados por clock skew.
     - **L1 Limitado + Serialização JSON**: Cache L1 in-memory com limite de capacidade/TTL curto e serialização JSON explícita no Redis (sem `JdkSerializationRedisSerializer`, garantindo compatibilidade AOT).
  4. **Preservação Criptográfica de Identidade para LGPD (Art. 37)**: O `contact-points` tem comprovação segura da identidade original do titular.

---

### ADR-017: Testes de Performance Automatizados com Gatling e Kotlin DSL
- **Status**: Aprovado
- **Decisão**: Adotar o **Gatling** utilizando sua **Kotlin DSL oficial** integrada ao Gradle (`io.gatling.gradle`), centralizado sob **`platform/performance/`**:
  1. **Homogeneidade Tecnológica (100% Kotlin)**: Simulações escritas em Kotlin nativo.
  2. **Cenários Automatizados**: Baseline de carga sustentada, estresse de limite de taxa e validação de Circuit Breaker.
  3. **Integração com Observabilidade CNCF e Relatórios HTML**.
  4. **DX via Makefile**: `make perf-test` e `make perf-ratelimit`.

---

### ADR-018: Engenharia de Caos com Toxiproxy e Chaos Mesh (CNCF)
- **Status**: Aprovado
- **Contexto**: Afirmar que a arquitetura possui Circuit Breakers, fallbacks, TimeLimiters e resiliência no Kubernetes sem testes empíricos de falhas induzidas cria uma falsa sensação de segurança. A engenharia de caos é indispensável para comprovar que o sistema degrada graciosamente e se recupera automaticamente sob falhas reais de infraestrutura e rede.
- **Decisão**: Adotar uma estratégia de **Engenharia de Caos em Duas Camadas**:
  1. **Camada de Integração Automatizada (Toxiproxy + Testcontainers no JUnit 5)**:
     - No teste de integração automatizado (`gradle test`), o `contact-points` (ou mock downstream) é instanciado atrás de um proxy **Toxiproxy** via Testcontainers.
     - O teste injeta programaticamente latência de rede (ex.: 2.000ms) ou corte abrupto de conexões (*toxic down/reset*).
     - O teste asserta matematicamente que:
       - O Spring Cloud CircuitBreaker (Resilience4j) abriu dentro do timeout estipulado.
       - A chamada para `contact-points` acionou o fallback seguro.
       - O evento de auditoria/reconciliação foi enfileirado na tabela outbox do Spring Modulith para consistência eventual.
       - Quando a toxina de rede é removida pelo teste, o circuito se recupera (*half-open* -> *closed*).
  2. **Camada de Plataforma Kubernetes (Chaos Mesh CNCF no cluster local Kind)**:
     - Instalação do operador **Chaos Mesh** via Helm Chart sob `platform/k8s/chaos/`.
     - Definição de experimentos de caos em arquivos declarativos Kubernetes (CRDs):
       - `platform/k8s/chaos/network-delay-contact-points.yaml`: Injeta 500ms de latência em pacotes direcionados ao pod `contact-points`.
       - `platform/k8s/chaos/pod-kill-people.yaml`: Mata aleatoriamente pods de `people` a cada 30 segundos sob carga.
       - `platform/k8s/chaos/redis-partition.yaml`: Isola a rede do Redis para verificar a degradação **fail-open** do Rate Limiter (ADR-014).
     - **Execução via Makefile**: `make chaos-latency` e `make chaos-clean`.
     - **Observabilidade ao Vivo**: Executar o teste de carga do Gatling (`make perf-test`) simultaneamente com o Chaos Mesh ativo e acompanhar nos dashboards do Grafana o Circuit Breaker atuando em tempo real.
- **Justificativa**: Conecta o desenvolvimento de backend rigoroso com a engenharia de plataforma e SRE no Kubernetes.

---

### ADR-019: Parametrização Dinâmica de Jornadas, Feature Flagging e Experimentação A/B com Unleash (AGPLv3 / CNCF OpenFeature)
- **Status**: Aprovado
- **Decisão**:
  1. **Plano de Controle de Flags & Jornadas (Unleash)**: Adotar o **Unleash** (licenciado sob a GNU AGPLv3 e co-fundador do padrão aberto OpenFeature da CNCF) como plano de controle centralizado para feature flags operacionais, parametrização dinâmica de jornadas/clientes e distribuição de tráfego para testes A/B.
  2. **Abstração Neutra na Aplicação (OpenFeature CNCF)**: Na aplicação Kotlin, utilizar o SDK canônico do **OpenFeature** (`dev.openfeature:sdk`) acoplado ao provider comunitário do Unleash (`dev.openfeature.contrib.providers:unleash` + `io.getunleash:unleash-client-java`). O código de domínio interage apenas com a abstração `Client` / `EvaluationContext` do OpenFeature, garantindo zero acoplamento a SDKs proprietários e fallback seguro em memória caso o servidor Unleash esteja indisponível no startup.
  3. **Parametrização Dinâmica de Jornadas via Strategy Pattern**:
     - Cada requisição avalia o contexto do cliente (`clientId`, `journeyType`, `channel`) contra a flag correspondente (`journey-execution-config`).
     - A avaliação é realizada **100% in-memory** no pod da aplicação com base nas regras sincronizadas em segundo plano (0ms de latência no caminho crítico da requisição HTTP).
     - O payload/variante retornado (`JourneyExecutionPlan`) dita dinamicamente a orquestração do serviço (quais integrações externas, regras de validação ou etapas assíncronas devem ser disparadas para cada cliente/jornada).
  4. **Testes A/B & Experimentação**:
     - O Unleash divide o tráfego deterministicamente através de variantes com *stickiness* baseada em hashing (`clientId` ou `userId`), atribuindo variantes (`variant-A` controle vs. `variant-B` tratamento) e seus respectivos payloads de execução.
  5. **Democratização de Dados & Analytics Desacoplado**:
     - O serviço Kotlin registra eventos de telemetria de negócios (sem PII) através do **Transactional Outbox / Domain Events** no PostgreSQL (tabela `journey_telemetry_events`).
     - Estudos estatísticos de A/B ocorrem diretamente sobre os dados canônicos em PostgreSQL via SQL ou ferramentas de BI open source (ex.: Metabase).
  6. **Infraestrutura Local e Bootstrap (`platform/compose.yml` + `platform/unleash/`)**:
     - O Unleash Server executa conectado ao PostgreSQL 16 (`unleash_db`) com tokens de API pré-inicializados (`INIT_CLIENT_API_TOKENS` / `INIT_ADMIN_API_TOKENS`) e seed declarativo da flag `journey-execution-config` e suas variantes, garantindo funcionamento imediato sem configuração manual na UI.
- **Justificativa**: Preservação estrita dos pilares de **Software Livre (AGPLv3)** e governança neutra de padrões abertos da **CNCF (OpenFeature)**, zero lock-in no código Kotlin e execução reproduzível localmente.

---

### ADR-020: Parametrização Técnica Dinâmica via Kubernetes ConfigMaps, Spring Cloud Context (`@RefreshScope`) e Actuator
- **Status**: Aprovado
- **Decisão**:
  1. **Separação Rígida de Responsabilidades (Técnica vs. Negócio)**:
     - Configurações de infraestrutura, resiliência e SRE (timeouts HTTP, limiares de Circuit Breaker, quotas de Rate Limit, níveis de logging) residem no subsistema de configuração técnica, dissociadas das regras de negócio/jornadas (Unleash, ADR-019).
  2. **Segurança e Exposição Controlada de Endpoints Operacionais (`/actuator/loggers`, `/actuator/refresh`, `/actuator/modulith`)**:
     - Fica **expressamente proibido** expor endpoints mutáveis do Actuator sem autenticação na porta pública `8080`.
     - Os endpoints administrativos do Actuator devem rodar isolados em **porta interna dedicada (`management.server.port=9090`, não exposta no Gateway API)** ou protegidos no `SecurityFilterChain` exigindo escopo administrativo específico (ex.: `ops:write`).
  3. **Propriedades Técnicas Dinâmicas com `@RefreshScope` e `@ConfigurationProperties`**:
     - Agrupar parâmetros operacionais na classe tipada `@ConfigurationProperties(prefix = "technical")` anotada com `@RefreshScope` (`TechnicalConfig`).
     - Na ocorrência de `RefreshScopeRefreshedEvent`, garantir a reconstrução limpa da configuração de timeouts (`RestClient` factory sem vazamento de pool de conexões) e a reconfiguração explícita das instâncias em cache no `CircuitBreakerRegistry` do Resilience4j e no `DistributedRateLimiter`.
  4. **Fonte Canônica e Propagação de Configurações**:
     - **Outer Loop (Kubernetes)**: `ConfigMap` gerenciados via Helm/GitOps + *Spring Cloud Kubernetes Configuration Watcher* disparando `/actuator/refresh`.
     - **Inner Loop (Compose / Local)**: Arquivos `platform/config/people-technical.yaml` e `contact-points-technical.yaml` montados como volumes nos containers.
  5. **Garantia de Zero Pod Churn e Zero Downtime**: Ajustes operacionais e de logging não exigem *rolling restarts*.
- **Justificativa**: Agilidade para resposta a incidentes (MTTR reduzido) com segurança de borda preservada e consistência de estado nos clientes HTTP e Circuit Breakers.

---

### ADR-021: Governança de Qualidade de Código, Análise Estática e DevSecOps Shift-Left (Inner Loop vs. Outer Loop)
- **Status**: Aprovado
- **Decisão**:
  1. **Separação Rígida de Ciclos (Inner Loop vs. Outer Loop)**:
     - Vedado acoplar ferramentas lentas ou dependentes de bases de vulnerabilidades externas ao ciclo básico (`gradle build` / `gradle test`), preservando feedback local em poucos segundos.
  2. **Inner Loop: Qualidade de Código e Arquitetura no Gradle**:
     - **Ktlint (`org.jlleitschuh.gradle.ktlint`)**: Formatação e lint alinhados ao `.editorconfig` e *Kotlin Coding Conventions* (`ktlintCheck` e `ktlintFormat`).
     - **Detekt 2.0 (`dev.detekt`)**: Análise estática profunda de AST e complexidade via `config/detekt/detekt.yml`, utilizando o schema atualizado do Detekt 2.0 para `LongParameterList` (`allowedFunctionParameters: 2`, `ignoreDataClasses: true`, `allowedConstructorParameters` adequado para DI/JPA). Exporta relatórios HTML e SARIF.
     - **Dependency Analysis Plugin (`com.autonomousapps.dependency-analysis`)**: Higiene estrita do grafo de dependências em cada projeto Gradle (`buildHealth`), minimizando o classpath para GraalVM AOT (ADR-009).
     - **Comandos no Makefile**: `make lint` (`gradle -p <projeto> ktlintCheck detekt buildHealth`) e `make format` (`gradle -p <projeto> ktlintFormat`).
  3. **Outer Loop: DevSecOps & Portões de Segurança na Esteira (CI/CD)**:
     - **Gitleaks (`gitleaks/gitleaks-action`)**: Varredura de segredos em commits e PRs.
     - **Trivy (`aquasecurity/trivy-action` da CNCF)**: Scanner unificado (SCA Gradle, imagens OCI `distroless`, IaC K8s/Helm/Terraform).
     - **Integração SARIF**: Upload de Detekt e Trivy para GitHub Security / Code Scanning.
- **Justificativa**: Manutenibilidade e higiene de dependências com feedback instantâneo no desenvolvimento local e portões de segurança rigorosos antes de produção.

---

## 3. Estrutura do Repositório (Context-First / Vertical Monorepo)

```
.
├── AGENTS.md                         # Guardrails e regras obrigatórias para agentes de IA / LLMs
├── README.md                         # Vitrine de apresentação, arquitetura e quickstart
├── Makefile                          # Comandos unificados de DX (Gradle nativo + Podman/Docker)
├── .editorconfig                     # Padronização de formatação (lido nativamente pelo Ktlint)
│
├── people/                           # Bounded Context 1: Pessoas, Titulares & LGPD (porta interna 8080, raiz Gradle própria)
│   ├── settings.gradle.kts           # Raiz Gradle isolada de people
│   ├── gradle.properties
│   ├── gradle/libs.versions.toml     # Version Catalog específico de people
│   ├── config/detekt/detekt.yml      # Regras Detekt 2.0 (allowedFunctionParameters: 2, SARIF)
│   ├── build.gradle.kts              # Amarrado aos BOMs (Boot 4, Cloud 2025.1, Modulith 2.1) + libs.versions.toml + Dependency Analysis
│   ├── Containerfile                 # Multi-target OCI (build context em people/): dev (Layered JVM) e native (GraalVM)
│   ├── src/
│   │   ├── main/
│   │   │   ├── kotlin/jpfdantas/people/
│   │   │   │   ├── PeopleApplication.kt
│   │   │   │   ├── client/           # Spring HTTP Interface com Token Exchange (@HttpExchange: contatos + anonimização)
│   │   │   │   ├── common/           # GlobalExceptionHandler, Google JSON Wrappers, DistributedRateLimiter (fail-open)
│   │   │   │   ├── config/           # SecurityConfig, RedisTokenExchangeClientConfiguration (L1/L2), OpenFeatureConfig, TechnicalConfig (@RefreshScope), RuntimeHintsConfig
│   │   │   │   ├── journey/          # Módulo Modulith: Orquestração Dinâmica de Jornadas (Strategy + OpenFeature / Unleash)
│   │   │   │   ├── registration/     # Módulo Modulith: Cadastro de Pessoas e orquestração conforme jornada
│   │   │   │   ├── consent/          # Módulo Modulith: Gestão de Consentimento LGPD
│   │   │   │   ├── anonymization/    # Módulo Modulith: Direito ao Esquecimento + propagação para contact-points
│   │   │   │   └── audit/            # Módulo Modulith: Auditoria Imutável (Outbox sem PII) e Telemetria A/B
│   │   │   └── resources/
│   │   │       ├── db/migration/     # Flyway migrations específicas de people (inclui journey_telemetry_events)
│   │   │       ├── scripts/          # Script Lua de Token Bucket (incluído em RuntimeHints)
│   │   │       └── application.yaml
│   │   └── test/kotlin/jpfdantas/people/... # Testes unitários, Modulith verify() e integração com Toxiproxy
│   ├── deploy/helm/                  # Helm Chart: people
│   ├── collection/                   # Coleção Bruno API Client: people
│   └── docs/
│
├── contact-points/                   # Bounded Context 2: Pontos de Contato, CEP, Telefones & E-mails (porta interna 8080, raiz Gradle própria)
│   ├── settings.gradle.kts           # Raiz Gradle isolada de contact-points
│   ├── gradle.properties
│   ├── gradle/libs.versions.toml     # Version Catalog específico de contact-points
│   ├── config/detekt/detekt.yml      # Regras Detekt 2.0
│   ├── build.gradle.kts              # Amarrado aos BOMs oficiais + libs.versions.toml + Dependency Analysis
│   ├── Containerfile                 # Multi-target OCI (build context em contact-points/): dev e native
│   ├── src/
│   │   ├── main/
│   │   │   ├── kotlin/jpfdantas/contactpoints/
│   │   │   │   ├── ContactPointsApplication.kt
│   │   │   │   ├── common/           # GlobalExceptionHandler, Google JSON Wrappers
│   │   │   │   ├── config/           # SecurityConfig (JWT, Scopes e Actor Claim), TechnicalConfig (@RefreshScope), RuntimeHintsConfig
│   │   │   │   ├── address/          # Módulo Modulith: Endereços, busca de CEP e normalização
│   │   │   │   ├── phone/            # Módulo Modulith: Telefones (E.164) e canais
│   │   │   │   └── email/            # Módulo Modulith: E-mails e validação RFC 5322
│   │   │   └── resources/
│   │   │       ├── db/migration/     # Flyway migrations específicas de contact-points
│   │   │       └── application.yaml
│   │   └── test/kotlin/jpfdantas/contactpoints/...
│   ├── deploy/helm/                  # Helm Chart: contact-points
│   ├── collection/                   # Coleção Bruno API Client: contact-points
│   └── docs/
│
├── platform/                         # Platform Engineering (Fundação agnóstica de infraestrutura)
│   ├── compose.yml                   # Postgres (people_db, contact_points_db, unleash_db), Redis, Keycloak, Unleash, people (8080:8080), contact-points (8081:8080)
│   ├── keycloak/                     # Realm export declarativo (token-exchange habilitado, scopes, clients, usuários teste)
│   ├── unleash/                      # Script/seed declarativo de flags (journey-execution-config e variantes A/B)
│   ├── config/                       # Parametrização técnica montada em volume (people-technical.yaml, contact-points-technical.yaml)
│   ├── k8s/                          # Cluster local Kind e Kubernetes Gateway API (HTTPRoute / Gateway)
│   │   └── chaos/                    # Experimentos Chaos Mesh CNCF (network-delay, pod-kill, redis-partition)
│   ├── performance/                  # Módulo de Testes de Carga Gatling com Kotlin DSL (raiz Gradle própria)
│   │   ├── settings.gradle.kts       # Raiz Gradle isolada de performance
│   │   ├── gradle.properties
│   │   ├── gradle/libs.versions.toml
│   │   ├── config/detekt/detekt.yml
│   │   ├── build.gradle.kts          # Plugin io.gatling.gradle + Dependency Analysis
│   │   └── src/gatling/kotlin/jpfdantas/performance/
│   ├── observability/                # CNCF Stack central (OTel Collector, Prometheus, Grafana, Loki, Tempo)
│   │   ├── otel-collector-config.yaml
│   │   ├── prometheus.yaml
│   │   ├── grafana/
│   │   │   └── dashboards/           # Dashboards pré-configurados (RED metrics, JVM, Traces, Circuit Breakers, A/B Conversion)
│   │   └── compose.observability.yml
│   └── terraform/                    # Infraestrutura como Código (módulos e ambientes)
│       ├── modules/
│       │   ├── vpc/
│       │   ├── kubernetes/
│       │   └── database/
│       └── environments/
│           ├── localstack/
│           └── aws/
│
└── .github/                          # Pipelines de CI/CD
    └── workflows/
        ├── people-ci.yaml
        ├── contact-points-ci.yaml
        ├── platform-lint.yaml
        └── security-scan.yaml        # DevSecOps Outer Loop: Gitleaks + Trivy (SCA, Container, IaC) + SARIF Upload
```

---

## 4. Roteiro de Execução em Fases

### Pré-requisitos de Ambiente e Sandbox (Gate Inicial)
1. Provisionar no `.devcontainer/Containerfile` o toolchain completo para `smolvm` e Dev Container: **Liberica NIK Java 25 (`native-image`)**, **Gradle nativo (`9.9.2`, sem Wrapper)**, `podman` + `podman-compose`, `nodejs`/`npm` + `@usebruno/cli` (`bru`), `kubectl`, `helm`, `kind`, `terraform`, `trivy` e `gitleaks`.
2. Atualizar o `[network].allow_hosts` em `.smolvm/Smolfile` liberando os repositórios necessários (`repo.maven.apache.org`, `plugins.gradle.org`, `services.gradle.org`, `gcr.io`, `registry.npmjs.org`, `registry.terraform.io`, `releases.hashicorp.com`).
3. Organizar `.gitignore` (ignorando `.brain/`).

### Fase 1: Fundação, Governança & Setup de `people` e `contact-points`
1. Criação do **`AGENTS.md`** formalizando todas as 21 ADRs (BOMs Boot 4 + Cloud 2025.1 + Modulith 2.1 + Version Catalog, GraalVM AOT + `RuntimeHintsRegistrar`, Containerfile dual-target com contexto na raiz, compose.yml compatível com Podman/Docker + Keycloak + Unleash, Redis Token Bucket fail-open, Spring HTTP Interfaces com Token Exchange RFC 8693 e cache L1/L2 seguro, Gatling Kotlin DSL, Chaos Engineering com Toxiproxy e Chaos Mesh, OpenFeature `dev.openfeature:sdk` + Unleash, `@RefreshScope` + Actuator protegido, Ktlint, Detekt 2.0, Dependency Analysis, Trivy e Gitleaks, sufixos canônicos, Parameter Objects, Google JSON Style Guide, Bruno/OpenCollection, flat packages, zero PII em eventos).
2. Criação do **`README.md`** de apresentação com a arquitetura dos dois serviços, diagramas de integração, segurança, ADRs e guia de DX.
3. Setup de cada projeto Gradle isolado (`settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `config/detekt/detekt.yml` com schema Detekt 2.0), `.editorconfig` na raiz e `Makefile` com comandos unificados de DX (usando `gradle -p <projeto>` nativo e `podman`/`docker`).
4. Criação do `platform/compose.yml` + `platform/keycloak/realm-export.json` (com `token-exchange` habilitado e scopes `people:write`, `contacts:write`, `ops:write`) + `platform/unleash/` (bootstrap declarativo de tokens e flag `journey-execution-config`) sobre PostgreSQL 16 (`people_db`, `contact_points_db`, `unleash_db`) e Redis 7.
5. Setup do componente **`people/`** com Gradle Kotlin DSL, amarrado aos BOMs oficiais e Version Catalog, suporte a OAuth2 Resource Server + Client, Redis, OpenFeature (`dev.openfeature:sdk` + `dev.openfeature.contrib.providers:unleash`), `spring-boot-starter-opentelemetry`, Spring Cloud Context (`@RefreshScope`), plugins de lint/análise (Ktlint, Detekt, Dependency Analysis) e GraalVM.
6. Setup do componente **`contact-points/`** com Gradle Kotlin DSL equivalente (Resource Server, `spring-boot-starter-opentelemetry`, `@RefreshScope`, lint/análise e GraalVM).
7. Setup do módulo **`platform/performance/`** com o plugin Gatling e dependências Kotlin DSL.
8. Validação imediata de `make lint` (incluindo compatibilidade `dev.detekt` x versão exata do Kotlin), modelagem relacional Flyway e esqueletos de módulos Modulith em ambos os serviços com testes `ApplicationModules.of(...).verify()`.

### Fase 2: Implementação de Negócio, Segurança OAuth2, Resiliência, Integração HTTP, LGPD, Jornadas, Parametrização Técnica & Caos
1. Implementação dos wrappers e handlers do **Google JSON Style Guide** no módulo `common` de ambos os serviços.
2. Configuração de segurança nos dois serviços:
   - `contact-points`: Resource Server validando JWTs com escopo `contacts:write` e extraindo `sub`/`act` para auditoria.
   - `people`: Resource Server validando `people:write` na borda + OAuth2 Client configurado com Token Exchange (RFC 8693) e cache L1/L2 (Redis) com chaveamento por `SHA-256(subjectToken)`/`sub` + `scopes`, TTL com margem de segurança e serialização JSON compatível com AOT.
   - Proteção dos endpoints operacionais do Actuator (`/actuator/loggers`, `/actuator/refresh`, `/actuator/modulith`) em `management.server.port=9090` (ou escopo `ops:write`).
3. Implementação do `DistributedRateLimiter` com Redis e script Lua de Token Bucket em `people` (executado após autenticação para chaveamento por `sub`/`clientId` e política **fail-open** em falha de Redis).
4. Implementação da API e regras de `contact-points` (validação e normalização de endereços, CEP, telefones, e-mails e endpoint de anonimização por titular).
5. Implementação do cliente declarativo em `people` via **Spring HTTP Interfaces** (`@HttpExchange`) consumindo `contact-points` (incluindo anonimização) com **Spring Cloud CircuitBreaker (Resilience4j)**, propagação de token trocado e fallback.
6. **Implementação da Parametrização Técnica Dinâmica (`TechnicalConfig`)**:
   - Criação das classes `@ConfigurationProperties(prefix = "technical")` com `@RefreshScope`.
   - Listener de `RefreshScopeRefreshedEvent` atualizando timeouts HTTP e instâncias em cache do `CircuitBreakerRegistry` e `DistributedRateLimiter`.
7. **Implementação do Módulo de Jornadas Dinâmicas (`journey`) em `people`**:
   - Integração com **OpenFeature CNCF** (`dev.openfeature:sdk`) e provider Unleash.
   - **Strategy Pattern (`JourneyExecutionStrategy`)** e suporte a **Testes A/B** com telemetria sem PII gravada no PostgreSQL (`journey_telemetry_events` via Outbox).
8. Regras LGPD de consentimento, anonimização (com propagação para `contact-points`) e auditoria imutável via outbox Modulith (apenas IDs/hashes pseudonimizados).
9. Suítes de requisições **Bruno / OpenCollection** em `people/collection/` e `contact-points/collection/`.
10. Implementação das simulações Gatling sob `platform/performance/`.
11. **Implementação dos testes de Caos com Toxiproxy no Testcontainers**: validação automatizada de corte de rede e latência forçando abertura e recuperação do Circuit Breaker.
12. Testes unitários com MockK, testes de integração completos e **smoke test de `nativeCompile` + `RuntimeHintsRegistrar`** para validar compatibilidade AOT antes da Fase 3.

### Fase 3: Deploy dos Recursos Nativos, Plataforma Kubernetes & Chaos Mesh
1. Criação dos `Containerfile` multi-target (`dev` e `native`, com build context na raiz do respectivo projeto) para `people` e `contact-points`.
2. Desenvolvimento dos Helm Charts e rotas **Kubernetes Gateway API** (`HTTPRoute`) para ambos os serviços no cluster local `kind` (mantendo porta `9090` do Actuator restrita ao cluster).
3. Instalação e configuração do **Chaos Mesh** no cluster `kind` com manifestos sob `platform/k8s/chaos/`.
4. Validação do deploy e dos experimentos de injeção de latência, morte de pods e partição de Redis (`fail-open`) no cluster local.

### Fase 4: Observabilidade CNCF (`platform/observability`)
1. Configuração do OTel Collector, Prometheus, Loki e Grafana Tempo recebendo sinais via `spring-boot-starter-opentelemetry`.
2. Validação da propagação do W3C `traceparent` cruzando `people` -> `contact-points` -> Banco de dados nos dashboards do Grafana.
3. Execução das simulações Gatling sob injeção de Caos (Chaos Mesh), observando a abertura do Circuit Breaker e recuperação do sistema ao vivo no Grafana.

### Fase 5: Terraform IaC (`platform/terraform`) & CI/CD DevSecOps
1. Módulos Terraform para AWS e LocalStack.
2. Pipelines no GitHub Actions para ambos os microsserviços, validação com Bruno CLI (`bru run`) e verificação AOT/native.
3. **Pipeline DevSecOps Outer Loop (`security-scan.yaml`)**:
   - Execução do Gitleaks bloqueando segredos/chaves.
   - Execução do Trivy escaneando dependências (SCA), imagens Distroless OCI e IaC (Terraform/Kubernetes).
   - Exportação e upload de relatórios SARIF para o GitHub Security.

---

## 5. Plano de Verificação

### Testes Automatizados
- `make test` (`gradle -p people test && gradle -p contact-points test`): Execução de testes unitários, Modulith (`verify()`) e integração em ambos os serviços.
- **Validação de Qualidade de Código (Inner Loop)**:
  - `make lint` (`gradle -p <projeto> ktlintCheck detekt buildHealth`): Verificação de 0 desvios de estilo, 0 code smells e conformidade estrita do grafo de dependências sem JARs não utilizados.
  - `make format` (`gradle -p <projeto> ktlintFormat`): Correção automática de estilo e formatação conforme `.editorconfig`.
- Testes de integração end-to-end com **Testcontainers** iniciando PostgreSQL, Redis e Keycloak mock (compatível com Podman/Docker socket).
- **Teste de Segurança de Token Exchange Cache**: Validação garantindo isolamento estrito de cache entre `sub`s diferentes e renovação antes da expiração.
- **Teste de Parametrização Técnica Dinâmica (`@RefreshScope`)**: Validação injetando alterações no `Environment`, disparando evento de refresh e comprovando atualização transparente de `TechnicalConfig`, timeouts HTTP e `CircuitBreakerRegistry` sem reinicialização da JVM.
- **Teste de Orquestração Dinâmica de Jornadas & Testes A/B**: Validação com OpenFeature testando cenários distintos de `clientId`/`journeyType` e gravação de variantes sem PII na tabela `journey_telemetry_events`.
- **Teste de Caos Automatizado com Toxiproxy**: injeção de 2000ms de latência entre `people` e `contact-points` comprovando abertura do Circuit Breaker, execução do fallback e recuperação automática.
- **Validação AOT / Native (`nativeCompile`)**: Verificação de geração e startup do binário nativo com `RuntimeHintsRegistrar` ativo.
- `make dev-images`: Verificação do build em camadas (`jarmode=tools`) em ~2s para ambos os serviços.
- Execução automatizada da suíte OpenCollection via Bruno CLI: `bru run people/collection -r --env local` e `bru run contact-points/collection -r --env local`.
- Execução da suíte de performance: `gradle -p platform/performance gatlingRun` (`make perf-test`), validando assertions de p95 < 100ms e 0% de falhas inesperadas.

### Validação Manual
1. Iniciar ambiente local via `make dev` (`compose.yml` subindo Postgres, Redis, Keycloak com realm importado, Unleash com flags pré-semeadas e os serviços).
2. **Validação de Qualidade e DevSecOps**:
   - Executar `make lint` localmente para constatar feedback em poucos segundos.
   - Simular varredura de segredos via `gitleaks detect` garantindo ausência de credenciais no repositório.
3. **Validação de Parametrização Técnica a Quente (Autenticada / Porta Interna)**:
   - Confirmar que `/actuator/loggers` e `/actuator/refresh` rejeitam acesso não autorizado na porta `8080` e operam na porta interna `9090` (ou com token `ops:write`):
     - `curl -X POST http://localhost:9090/actuator/loggers/jpfdantas.people -H "Content-Type: application/json" -d '{"configuredLevel": "DEBUG"}'` e comprovar saída imediata de logs de debug sem reiniciar o container.
     - Alterar `platform/config/people-technical.yaml`, executar `curl -X POST http://localhost:9090/actuator/refresh` e constatar a alteração de timeouts/quotas no `/actuator/env`.
4. Acessar o console do Unleash (`http://localhost:4242`), inspecionar/ajustar a estratégia da flag `journey-execution-config` e a divisão de variantes A/B (50/50).
5. Disparar requisições via Bruno API Client simulando diferentes clientes (`clientId`) e verificar as chamadas executadas, anonimização propagada para `contact-points` e eventos gravados sem PII em `journey_telemetry_events`.
6. Subir cluster local `kind` com Gateway API, os serviços e o Chaos Mesh instalado.
7. Executar `make chaos-latency` e testar `redis-partition.yaml` enquanto o Gatling roda carga (`make perf-test`).
8. Abrir o Grafana e comprovar visualmente nos gráficos a transição de estado do Circuit Breaker (`CLOSED -> OPEN -> HALF-OPEN -> CLOSED`), o comportamento fail-open do Rate Limiter e ausência de quedas catastróficas.
9. Inspecionar o relatório interativo HTML gerado pelo Gatling em `platform/performance/build/reports/gatling/`.
