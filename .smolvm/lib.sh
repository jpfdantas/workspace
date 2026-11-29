#!/usr/bin/env bash
# Funcoes compartilhadas (apenas `source`). Nunca imprime nem grava tokens.
NAME="${AGY_VM_NAME:-agy}"
IMAGE="${AGY_IMAGE:-localhost/dev-sandbox:latest}"
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT="$(cd "${DIR}/.." && pwd)"

RUNTIME_DIR="${XDG_RUNTIME_DIR:-/tmp}"
STATE_DIR="${XDG_STATE_HOME:-${HOME}/.local/state}/smolvm"
REFRESH_LOCK="${RUNTIME_DIR}/smolvm-${NAME}-refresh.lock"
REFRESH_PID_FILE="${RUNTIME_DIR}/smolvm-${NAME}-refresh.pid"
REFRESH_LOG="${STATE_DIR}/${NAME}-token-refresh.log"

# Margem usada pelo golang.org/x/oauth2 (expiryDelta=10s): dentro dessa janela o `agy` renova via refresh_token.
OAUTH_EXPIRY_DELTA=10

# Linha da VM em `smolvm machine ls` (vazio se nao existe).
vm_line() { smolvm machine ls 2>/dev/null | grep -w -- "${NAME}" || true; }

# Resolve o binario do agy no host.
host_agy_bin() {
  if command -v agy >/dev/null 2>&1; then
    command -v agy
  elif [ -x "${HOME}/.local/bin/agy" ]; then
    printf '%s\n' "${HOME}/.local/bin/agy"
  else
    return 1
  fi
}

# Le o JSON OAuth armazenado pelo agy no host (keyring com fallback para arquivo local do host).
read_host_secret() {
  local secret file_path
  if secret="$(secret-tool lookup service gemini username antigravity 2>/dev/null)" && [ -n "${secret}" ]; then
    printf '%s\n' "${secret}"
    return 0
  fi
  file_path="${HOME}/.gemini/antigravity-cli/antigravity-oauth-token"
  if [ -r "${file_path}" ] && ! jq -e '.token.access_token == "smolvm-managed"' "${file_path}" >/dev/null 2>&1; then
    cat "${file_path}"
    return 0
  fi
  return 1
}

# Retorna o epoch de expiracao do token atual no host.
secret_expiry_epoch() {
  local secret="$1" expiry
  expiry="$(jq -r '.token.expiry // empty' <<<"${secret}")"
  [ -n "${expiry}" ] || return 1
  date -d "${expiry}" +%s 2>/dev/null || return 1
}

# Aciona o `agy models` no host (headless, sem abrir navegador) para renovar o access_token via refresh_token.
refresh_host_keyring() {
  local agy_bin
  agy_bin="$(host_agy_bin)" || {
    echo "erro: binario 'agy' nao encontrado no host" >&2
    return 1
  }
  timeout 30s "${agy_bin}" models </dev/null >/dev/null 2>&1 || return 1
}

# Le o access_token do keyring do host (renovando automaticamente se expirado) e exporta AGY_ACCESS_TOKEN.
load_host_token() {
  local secret expiry expiry_epoch now token
  secret="$(read_host_secret)" \
    || { echo "erro: credencial OAuth nao encontrada no host; rode o agy no host (login)" >&2; return 1; }
  expiry="$(jq -r '.token.expiry // empty' <<<"${secret}")"
  expiry_epoch="$(date -d "${expiry}" +%s 2>/dev/null || echo 0)"
  now="$(date +%s)"

  if [ "${expiry_epoch}" -le "$((now + OAUTH_EXPIRY_DELTA - 1))" ]; then
    echo "token do host expirado ou prestes a expirar (${expiry}); renovando automaticamente..." >&2
    refresh_host_keyring || true
    secret="$(read_host_secret)" \
      || { echo "erro: falha ao reler keyring do host apos renovacao" >&2; return 1; }
    expiry="$(jq -r '.token.expiry // empty' <<<"${secret}")"
    expiry_epoch="$(date -d "${expiry}" +%s 2>/dev/null || echo 0)"
    now="$(date +%s)"
    if [ "${expiry_epoch}" -le "${now}" ]; then
      echo "erro: nao foi possivel renovar o token (${expiry}); rode 'agy' no host para autenticar novamente" >&2
      return 1
    fi
  fi

  token="$(jq -r '.token.access_token // empty' <<<"${secret}")"
  if [ -z "${token}" ] || [ "${token}" = "null" ]; then
    echo "erro: access_token ausente no keyring do host; rode 'agy' no host" >&2
    return 1
  fi
  AGY_ACCESS_TOKEN="Bearer ${token}"
  export AGY_ACCESS_TOKEN
}

# Atualiza a credencial no proxy smolvm da VM em execucao.
push_host_credentials() {
  load_host_token || return 1
  smolvm machine credentials refresh --name "${NAME}"
  unset AGY_ACCESS_TOKEN
}

# Garante o daemon de renovacao automatica rodando no host enquanto a VM estiver ativa.
start_token_refresher() {
  if [ -x "${DIR}/refresh-token.sh" ]; then
    mkdir -p "${STATE_DIR}"
    nohup "${DIR}/refresh-token.sh" --daemon </dev/null >/dev/null 2>&1 &
  fi
}

# Encerra o daemon de renovacao automatica desta VM, se estiver rodando.
stop_token_refresher() {
  local pid
  if [ -r "${REFRESH_PID_FILE}" ]; then
    pid="$(cat "${REFRESH_PID_FILE}" 2>/dev/null || true)"
    if [ -n "${pid}" ] && kill -0 "${pid}" 2>/dev/null; then
      kill "${pid}" 2>/dev/null || true
    fi
    rm -f "${REFRESH_PID_FILE}"
  fi
}
