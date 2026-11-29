#!/usr/bin/env bash
# Uso: .smolvm/stop.sh — para a VM e encerra o refresher de credenciais.
set -euo pipefail
# shellcheck source=lib.sh
source "$(dirname "${BASH_SOURCE[0]}")/lib.sh"
stop_token_refresher
smolvm machine stop --name "${NAME}"
