# People & Contact Points

Plataforma em construção com microsserviços em **Kotlin + Spring Boot 4 / Spring Modulith**, **GraalVM Native Image (`distroless`)**, **OAuth2 Token Exchange (RFC 8693)** com cache L1/L2 em Redis, **Rate Limiting distribuído em Lua**, **Privacy-by-Design (LGPD)**, **OpenFeature CNCF + Unleash**, **Configuração Dinâmica (`@RefreshScope`)**, **Chaos Engineering (Toxiproxy + Chaos Mesh)**, **Observabilidade OpenTelemetry** e **Gatling Kotlin DSL**.

## Arquitetura

```mermaid
flowchart LR
    Client["Cliente / Bruno / Gatling"] -->|HTTPS + JWT people:write| GW["Gateway API / Ingress"]
    GW -->|":8080"| People["people (Spring Modulith)"]
    People -->|"Token Bucket Lua (fail-open)"| Redis[("Redis 7")]
    People -->|"L1/L2 Token Cache"| Redis
    People -->|"RFC 8693 Token Exchange"| Keycloak["Keycloak IdP"]
    People -->|"OpenFeature (in-memory)"| Unleash["Unleash"]
    People -->|"@HttpExchange + Resilience4j (contacts:write)"| CP["contact-points (Spring Modulith)"]
    People -->|"JPA + Outbox (sem PII)"| PG_P[("PostgreSQL: people_db")]
    CP -->|"JPA"| PG_C[("PostgreSQL: contact_points_db")]
    People -.->|"OTLP"| OTel["OTel Collector -> Tempo / Prometheus / Loki -> Grafana"]
    CP -.->|"OTLP"| OTel
```

## Referências

- [`AGENTS.md`](AGENTS.md) — Fluxo Git (worktrees e PRs), regras arquiteturais, convenções Kotlin, segurança e privacidade.
- [`Makefile`](Makefile) — Comandos de build, lint, testes, imagens OCI, Bruno API e Gatling (`make help`).
- [`.smolvm/README.md`](.smolvm/README.md) — Operação e arquitetura de credenciais do sandbox `smolvm`.

## Uso Rápido

```bash
make help    # Lista todos os alvos disponíveis (build, lint, test, dev, perf, k8s, chaos)
make lint    # Ktlint, Detekt e Dependency Analysis nos projetos Gradle
make test    # Testes unitários, Modulith verify() e integração
make dev     # Sobe stack local (Postgres, Redis, Keycloak, Unleash e serviços)
```

### Ambientes Isolados

- **smolvm**: `.smolvm/start.sh` (detalhes em [`.smolvm/README.md`](.smolvm/README.md))
- **Lima**: `limactl start --name=dev ./.lima/template.yaml && limactl shell dev`
- **DevPod**: `devpod up . --ide none`
