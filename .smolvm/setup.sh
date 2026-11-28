#!/usr/bin/env bash
# Bootstrap idempotente do ambiente (build da imagem e pos-provisionamento Lima).
set -euo pipefail

WORKSPACE="${WORKSPACE:-/workspace}"
PROFILE_D="${HOME}/.config/dev-env.sh"
MARK_BEGIN="# >>> dev-env >>>"

# Diretorios XDG
export XDG_CONFIG_HOME="${XDG_CONFIG_HOME:-${HOME}/.config}"
export XDG_DATA_HOME="${XDG_DATA_HOME:-${HOME}/.local/share}"
export XDG_CACHE_HOME="${XDG_CACHE_HOME:-${HOME}/.cache}"
export XDG_STATE_HOME="${XDG_STATE_HOME:-${HOME}/.local/state}"
mkdir -p "${XDG_CONFIG_HOME}" "${XDG_DATA_HOME}" "${XDG_CACHE_HOME}" "${XDG_STATE_HOME}" "${HOME}/.local/bin"

# Variaveis de ambiente padrao (sobrescritas a cada execucao)
cat > "${PROFILE_D}" <<ENVEOF
export XDG_CONFIG_HOME="\${XDG_CONFIG_HOME:-\$HOME/.config}"
export XDG_DATA_HOME="\${XDG_DATA_HOME:-\$HOME/.local/share}"
export XDG_CACHE_HOME="\${XDG_CACHE_HOME:-\$HOME/.cache}"
export XDG_STATE_HOME="\${XDG_STATE_HOME:-\$HOME/.local/state}"
export PATH="\$HOME/.local/bin:\$PATH"
if [ -d /opt/liberica-nik/bin ]; then
  export JAVA_HOME="/opt/liberica-nik"
  export GRAALVM_HOME="/opt/liberica-nik"
  export PATH="\$JAVA_HOME/bin:\$PATH"
fi
if [ -d /opt/gradle-9.9.2/bin ]; then
  export GRADLE_HOME="/opt/gradle-9.9.2"
  export PATH="\$GRADLE_HOME/bin:\$PATH"
fi
if command -v podman >/dev/null 2>&1; then
  export KIND_EXPERIMENTAL_PROVIDER="podman"
  export PODMAN_SOCK="\${PODMAN_SOCK:-/tmp/podman-\$(id -u).sock}"
  export DOCKER_HOST="\${DOCKER_HOST:-unix://\$PODMAN_SOCK}"
  export TESTCONTAINERS_RYUK_DISABLED="\${TESTCONTAINERS_RYUK_DISABLED:-true}"
fi
export TZ="\${TZ:-UTC}"
export EDITOR="\${EDITOR:-vi}"
# O proxy do host injeta Authorization via set_header; manter o placeholder em env faz `env` vaza-lo no body JSON e gerar 403 do smolvm.
unset AGY_ACCESS_TOKEN
ENVEOF

# Carrega no shell apenas uma vez
if ! grep -qF "${MARK_BEGIN}" "${HOME}/.bashrc" 2>/dev/null; then
  {
    echo "${MARK_BEGIN}"
    echo '[ -f "$HOME/.config/dev-env.sh" ] && . "$HOME/.config/dev-env.sh"'
    echo "# <<< dev-env <<<"
  } >> "${HOME}/.bashrc"
fi

# Git: defaults seguros, sem credenciais
git config --global init.defaultBranch main
git config --global --add safe.directory "${WORKSPACE}" 2>/dev/null || true

# Permissoes do workspace (best effort: pode ser mount somente leitura/virtiofs)
if [ -d "${WORKSPACE}" ] && [ -w "${WORKSPACE}" ]; then
  :
elif [ -d "${WORKSPACE}" ]; then
  echo "aviso: ${WORKSPACE} nao e gravavel por $(id -un)" >&2
fi

echo "setup.sh: ok"
