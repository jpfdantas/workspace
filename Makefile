SHELL := /usr/bin/env bash
.DEFAULT_GOAL := help

CONTAINER_CLI := $(shell command -v podman >/dev/null 2>&1 && echo podman || echo docker)
COMPOSE_CMD := $(shell command -v podman-compose >/dev/null 2>&1 && echo podman-compose || echo "$(CONTAINER_CLI) compose")
PODMAN_SOCK := $(or $(PODMAN_SOCK),/tmp/podman-$(shell id -u).sock)
GRADLE := gradle

.PHONY: help podman-socket build test lint format dev dev-down dev-images obs-up obs-down native-images test-api perf-test perf-people perf-people-downstream perf-people-ratelimit perf-people-up perf-people-down chaos-latency chaos-clean k8s-up

help: ## Exibe os alvos disponíveis
	@grep -E '^[a-zA-Z0-9_-]+:.*?## .*$$' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "\033[36m%-18s\033[0m %s\n", $$1, $$2}'

podman-socket: ## Garante socket Podman ativo para Testcontainers/Compose quando usando Podman
	@if [ "$(CONTAINER_CLI)" = "podman" ]; then \
		if ! curl --unix-socket "$(PODMAN_SOCK)" -fsS http://d/_ping >/dev/null 2>&1; then \
			rm -f "$(PODMAN_SOCK)"; \
			nohup podman system service --time=0 "unix://$(PODMAN_SOCK)" >/tmp/podman-service.log 2>&1 & \
			for _ in $$(seq 1 30); do curl --unix-socket "$(PODMAN_SOCK)" -fsS http://d/_ping >/dev/null 2>&1 && break; sleep 0.25; done; \
		fi; \
	fi

build: ## Compila todos os projetos Gradle
	$(GRADLE) -p people build -x test
	$(GRADLE) -p people/performance gatlingClasses
	$(GRADLE) -p contact-points build -x test

test: podman-socket ## Executa testes unitários, Modulith verify() e integração
	@if [ "$(CONTAINER_CLI)" = "podman" ]; then \
		DOCKER_HOST="unix://$(PODMAN_SOCK)" TESTCONTAINERS_RYUK_DISABLED=$${TESTCONTAINERS_RYUK_DISABLED:-true} $(GRADLE) -p people test && \
		DOCKER_HOST="unix://$(PODMAN_SOCK)" TESTCONTAINERS_RYUK_DISABLED=$${TESTCONTAINERS_RYUK_DISABLED:-true} $(GRADLE) -p contact-points test; \
	else \
		$(GRADLE) -p people test && \
		$(GRADLE) -p contact-points test; \
	fi

lint: ## Inner Loop: Ktlint, Detekt 2.0 e Dependency Analysis
	$(GRADLE) -p people ktlintCheck detekt buildHealth
	$(GRADLE) -p people/performance ktlintCheck detekt buildHealth
	$(GRADLE) -p contact-points ktlintCheck detekt buildHealth

format: ## Auto-formata código Kotlin conforme .editorconfig
	$(GRADLE) -p people ktlintFormat
	$(GRADLE) -p people/performance ktlintFormat
	$(GRADLE) -p contact-points ktlintFormat

dev: ## Sobe stack local (Postgres, Redis, Keycloak, Unleash e serviços)
	$(COMPOSE_CMD) -f platform/compose.yml up -d

dev-down: ## Derruba stack local mantendo dados ou limpando containers
	$(COMPOSE_CMD) -f platform/compose.yml --profile apps down

obs-up: ## Sobe stack de observabilidade (OTel Collector, Tempo, Loki, Prometheus e Grafana)
	$(COMPOSE_CMD) -f platform/observability/compose.observability.yml up -d

obs-down: ## Derruba stack de observabilidade
	$(COMPOSE_CMD) -f platform/observability/compose.observability.yml down

dev-images: ## Gera imagens OCI em camadas rápidas (target dev)
	$(COMPOSE_CMD) -f platform/compose.yml --profile apps build

native-images: ## Gera imagens nativas GraalVM sobre distroless (target native)
	$(CONTAINER_CLI) build --target native -f people/Containerfile -t localhost/people:native people
	$(CONTAINER_CLI) build --target native -f contact-points/Containerfile -t localhost/contact-points:native contact-points

test-api: ## Executa suíte Bruno / OpenCollection via CLI
	bru run people/collection -r --env local
	bru run contact-points/collection -r --env local

perf-people-up: ## Sobe stack isolada de people com WireMock stub para contact-points
	$(COMPOSE_CMD) -f platform/compose.yml -f people/performance/compose.isolated.yml up -d postgres redis keycloak unleash unleash-seed contact-points-stub people

perf-people-down: ## Derruba stack isolada de performance de people
	$(COMPOSE_CMD) -f platform/compose.yml -f people/performance/compose.isolated.yml down

perf-test: ## Executa suíte Gatling de people (Kotlin DSL)
	$(GRADLE) -p people/performance gatlingRun

perf-people: ## Executa baseline isolada do núcleo de people (sem contact-points)
	$(GRADLE) -p people/performance gatlingRun --simulation jpfdantas.people.performance.PeopleBaselineSimulation

perf-people-downstream: ## Executa simulação isolada de people contra WireMock stub de contact-points
	$(GRADLE) -p people/performance gatlingRun --simulation jpfdantas.people.performance.PeopleDownstreamIsolatedSimulation

perf-people-ratelimit: ## Executa simulação de estresse do Rate Limiter de people
	$(GRADLE) -p people/performance gatlingRun --simulation jpfdantas.people.performance.PeopleRateLimitSimulation

chaos-latency: ## Aplica experimento Chaos Mesh de latência em contact-points
	kubectl apply -f platform/k8s/chaos/network-delay-contact-points.yaml

chaos-clean: ## Remove experimentos Chaos Mesh do cluster
	kubectl delete -f platform/k8s/chaos/ --ignore-not-found

k8s-up: ## Cria cluster local kind (fase 3)
	@if [ "$(CONTAINER_CLI)" = "podman" ]; then \
		KIND_EXPERIMENTAL_PROVIDER=podman kind create cluster --name people-platform || true; \
	else \
		kind create cluster --name people-platform || true; \
	fi
