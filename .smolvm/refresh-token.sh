#!/usr/bin/env bash
# Renova o access_token OAuth do agy no host e atualiza o proxy da VM smolvm sem sair dela.
# Uso:
#   .smolvm/refresh-token.sh           # renovacao unica imediata
#   .smolvm/refresh-token.sh --daemon  # loop em segundo plano enquanto a VM estiver rodando
set -euo pipefail
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"

log_msg() {
  mkdir -p "${STATE_DIR}"
  printf '[%s] [%s] %s\n' "$(date -Is)" "${NAME}" "$1" >> "${REFRESH_LOG}"
}

vm_running() {
  local line
  line="$(vm_line)"
  [[ "${line}" == *running* ]]
}

run_once() {
  vm_running || {
    echo "erro: VM '${NAME}' nao esta em execucao" >&2
    return 1
  }
  push_host_credentials
}

run_daemon() {
  mkdir -p "${RUNTIME_DIR}" "${STATE_DIR}"
  exec 9>"${REFRESH_LOCK}"
  flock -n 9 || exit 0
  printf '%s\n' "$$" > "${REFRESH_PID_FILE}"
  trap 'rm -f "${REFRESH_PID_FILE}"' EXIT

  log_msg "refresher iniciado (pid=$$)"
  local secret expiry_epoch now refresh_at wait_secs chunk

  while vm_running; do
    if ! secret="$(read_host_secret)"; then
      log_msg "aviso: credencial ausente no keyring; nova tentativa em 30s"
      sleep 30
      continue
    fi

    expiry_epoch="$(secret_expiry_epoch "${secret}" || echo 0)"
    now="$(date +%s)"
    # Dispara 9s antes do vencimento (dentro da janela expiryDelta=10s do Go oauth2, mas antes da expiracao real).
    refresh_at=$((expiry_epoch - OAUTH_EXPIRY_DELTA + 1))

    if [ "${now}" -ge "${refresh_at}" ]; then
      if push_host_credentials >/dev/null 2>&1; then
        secret="$(read_host_secret || true)"
        expiry_epoch="$(secret_expiry_epoch "${secret}" || echo 0)"
        log_msg "token renovado e aplicado no proxy smolvm (nova expiracao epoch=${expiry_epoch})"
        sleep 10
      else
        log_msg "aviso: falha ao renovar/aplicar token; nova tentativa em 30s"
        sleep 30
      fi
      continue
    fi

    wait_secs=$((refresh_at - now))
    chunk=$((wait_secs > 30 ? 30 : wait_secs))
    sleep "${chunk}"
  done

  log_msg "VM nao esta mais rodando; encerrando refresher"
}

case "${1:-}" in
  "")
    run_once
    ;;
  --daemon)
    run_daemon
    ;;
  *)
    echo "uso: $0 [--daemon]" >&2
    exit 2
    ;;
esac
