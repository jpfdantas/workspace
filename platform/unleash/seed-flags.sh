#!/bin/sh
set -eu

UNLEASH_URL="${UNLEASH_URL:-http://unleash:4242}"
ADMIN_TOKEN="${UNLEASH_ADMIN_TOKEN:-*:*.local-admin-token}"
FLAG_NAME="journey-execution-config"

echo "Aguardando Unleash em ${UNLEASH_URL}..."
i=0
while [ "${i}" -lt 60 ]; do
  if curl -fsS "${UNLEASH_URL}/health" >/dev/null 2>&1; then
    break
  fi
  i=$((i + 1))
  sleep 2
done

# Cria a feature flag caso ainda nao exista (idempotente)
if ! curl -fsS -H "Authorization: ${ADMIN_TOKEN}" \
  "${UNLEASH_URL}/api/admin/projects/default/features/${FLAG_NAME}" >/dev/null 2>&1; then
  curl -fsS -X POST "${UNLEASH_URL}/api/admin/projects/default/features" \
    -H "Authorization: ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d '{
      "name": "'"${FLAG_NAME}"'",
      "description": "Orquestracao dinamica de jornadas e experimento A/B (ADR-019)",
      "type": "experiment",
      "impressionData": true
    }' >/dev/null
fi

# Configura variantes A/B deterministicas com stickiness em clientId
curl -fsS -X PUT "${UNLEASH_URL}/api/admin/projects/default/features/${FLAG_NAME}/variants" \
  -H "Authorization: ${ADMIN_TOKEN}" \
  -H "Content-Type: application/json" \
  -d '{
    "variants": [
      {
        "name": "variant-A",
        "weight": 500,
        "weightType": "variable",
        "stickiness": "clientId",
        "payload": {
          "type": "json",
          "value": "{\"mode\":\"FULL\",\"enrichContactPoints\":true,\"asyncAudit\":true}"
        }
      },
      {
        "name": "variant-B",
        "weight": 500,
        "weightType": "variable",
        "stickiness": "clientId",
        "payload": {
          "type": "json",
          "value": "{\"mode\":\"SIMPLIFIED\",\"enrichContactPoints\":false,\"asyncAudit\":true}"
        }
      }
    ]
  }' >/dev/null

# Habilita a flag no ambiente development
curl -fsS -X POST "${UNLEASH_URL}/api/admin/projects/default/features/${FLAG_NAME}/environments/development/on" \
  -H "Authorization: ${ADMIN_TOKEN}" >/dev/null

echo "Unleash flag '${FLAG_NAME}' configurada com sucesso."
