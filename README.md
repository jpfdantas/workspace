# People & Contact Points — Cloud-Native Kotlin Platform

Portfólio de engenharia de software e plataforma demonstrando microsserviços em **Kotlin + Spring Boot 4 + Spring Framework 7**, **Spring Modulith**, **GraalVM Native Image (`distroless`)**, **OAuth2 Token Exchange (RFC 8693)** com cache L1/L2 em Redis, **Rate Limiting distribuído em Lua**, **Privacy-by-Design (LGPD)**, **OpenFeature CNCF + Unleash**, **Configuração Técnica Dinâmica (`@RefreshScope`)**, **Chaos Engineering (Toxiproxy + Chaos Mesh CNCF)**, **Observabilidade OpenTelemetry** e **Gatling Kotlin DSL**.

---

## Arquitetura Geral

```mermaid
flowchart LR
    Client["Cliente / Bruno / Gatling"] -->|HTTPS + JWT people:write| GW["Gateway API / Ingress"]
    GW -->|":8080"| People["people (Spring Boot 4 / Modulith)"]
    People -->|"Token Bucket Lua (fail-open)"| Redis[("Redis 7")]
    People -->|"L1/L2 Token Cache"| Redis
    People -->|"RFC 8693 Token Exchange"| Keycloak["Keycloak IdP"]
    People -->|"OpenFeature CNCF (in-memory)"| Unleash["Unleash (AGPLv3)"]
    People -->|"@HttpExchange + Resilience4j (contacts:write)"| CP["contact-points (Spring Boot 4 / Modulith)"]
    People -->|"JPA + Outbox (sem PII)"| PG_P[("PostgreSQL: people_db")]
    CP -->|"JPA"| PG_C[("PostgreSQL: contact_points_db")]
    People -.->|"OTLP"| OTel["OTel Collector -> Tempo / Prometheus / Loki -> Grafana"]
    CP -.->|"OTLP"| OTel
```

---

## Estrutura do Repositório

- [`AGENTS.md`](AGENTS.md) — Guardrails arquiteturais e regras de implementação.
- [`PLAN.md`](PLAN.md) — Especificação completa com todas as 21 ADRs e roteiro em fases.
- `people/` — Bounded Context de titulares, consentimento, jornadas dinâmicas e anonimização LGPD.
- `contact-points/` — Bounded Context de endereços (CEP), telefones (E.164) e e-mails (RFC 5322).
- `platform/` — Compose OCI, Keycloak realm export, Unleash seed, configs técnicas, Kubernetes Gateway API + Chaos Mesh, Gatling, Observabilidade CNCF e Terraform.

---

## Developer Experience (DX)

| Comando | Descrição |
| :--- | :--- |
| `make lint` | Executa `ktlintCheck`, `detekt` (Detekt 2.0) e `buildHealth` (Dependency Analysis) |
| `make format` | Auto-formata o código Kotlin via `ktlintFormat` |
| `make build` | Compila todo o build multi-projeto Gradle |
| `make test` | Executa testes unitários, `ApplicationModules.verify()` e integração (Testcontainers/Toxiproxy) |
| `make dev` | Sobe PostgreSQL, Redis, Keycloak, Unleash e serviços via `platform/compose.yml` |
| `make dev-images` | Gera imagens OCI em camadas (`jarmode=tools`) |
| `make native-images` | Gera imagens nativas GraalVM sobre `gcr.io/distroless/cc-debian13:nonroot` |
| `make test-api` | Executa as coleções Bruno / OpenCollection via CLI (`bru run`) |
| `make perf-test` | Executa simulações de carga Gatling Kotlin DSL |

---

## Ambiente Isolado Unificado (`smolvm`, Lima, DevPod)

Base única: `.devcontainer/Containerfile` + `.smolvm/setup.sh` (idempotente). Nenhum runtime monta credenciais do host; segredos entram via ambiente em runtime. Rode tudo na **raiz do repositório**.

### smolvm
```bash
.smolvm/start.sh          # builda a imagem, cria/inicia a VM, ativa renovacao automatica do token e entra nela
.smolvm/refresh-token.sh  # renovacao manual imediata da credencial OAuth na VM em execucao
.smolvm/stop.sh           # encerra o refresher e para a VM
.smolvm/delete.sh         # encerra o refresher e deleta a VM
```
Detalhes da arquitetura de autenticacao externalizada, sanitizacao de sessoes e dimensionamento da VM estao documentados em [`.smolvm/README.md`](.smolvm/README.md).

### Lima
```bash
limactl start --name=dev ./.lima/template.yaml
limactl shell dev
```

### DevPod
```bash
devpod provider add docker      # ou: podman / lima
devpod provider use docker
devpod up . --ide none
devpod ssh <nome-do-workspace>
```

### Validação dos arquivos de sandbox
```bash
python3 -c "import json;json.load(open('.devcontainer/devcontainer.json'))"
python3 -c "import yaml;yaml.safe_load(open('.lima/template.yaml'))"
bash -n .smolvm/*.sh && shellcheck .smolvm/*.sh
```
