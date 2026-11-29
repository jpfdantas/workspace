# Sandbox `smolvm` para o Antigravity CLI (`agy`)

Imagem Debian trixie com Podman, ferramentas basicas e o `agy`.
O `Smolfile` e a imagem **nao contem segredos nem caminhos pessoais**.

Rode todos os comandos **a partir da raiz do repositorio** (o mount `.:/workspace` e relativo ao diretorio atual).

## 1. Build da imagem
Feito automaticamente pelo `.smolvm/start.sh` (equivale a):
```bash
podman build -t localhost/dev-sandbox:latest -f .devcontainer/Containerfile .
```
> Se o Podman reclamar de `registries.conf must be in v2 format`, converta seu
> `~/.config/containers/registries.conf` para `unqualified-search-registries = ["docker.io"]`.

## 2. Ciclo de vida da VM
```bash
.smolvm/start.sh          # builda, cria (se preciso), inicia, ativa renovacao automatica e entra na VM
.smolvm/refresh-token.sh  # renovacao manual imediata do token (se preciso fora do start.sh)
.smolvm/stop.sh           # encerra o refresher e para a VM
.smolvm/delete.sh         # encerra o refresher, para e deleta a VM
```
Veja "Credenciais OAuth" abaixo. Para aplicar uma imagem nova do zero: `delete.sh` e depois `start.sh`.

## 3. Executar o `agy` headless
```bash
smolvm machine exec --name agy -- \
  env -u AGY_ACCESS_TOKEN agy -p "sua tarefa"
```
(O `agy` dentro da imagem tambem possui wrapper que remove `AGY_ACCESS_TOKEN` automaticamente.)

## Credenciais OAuth (nada de segredo dentro da VM)
O `agy` usa OAuth da conta Google (sem API key). No host o `agy` guarda o OAuth (incluindo o `refresh_token`) no keyring (Secret Service). A VM so tem o arquivo
`~/.gemini/antigravity-cli/antigravity-oauth-token` **sintetico** (`"smolvm-managed"` + `refresh_token` falso). O `Smolfile` declara a credencial
`AGY_ACCESS_TOKEN`: o `smolvm` injeta o header `Authorization: Bearer <token>` real do host,
apenas em HTTPS para `cloudcode-pa.googleapis.com`, `daily-cloudcode-pa.googleapis.com`, `generativelanguage.googleapis.com` e `www.googleapis.com`.

```bash
agy               # no HOST: necessario apenas no primeiro login (ou se o refresh_token for revogado)
.smolvm/start.sh  # renova o token automaticamente se expirado, sobe a VM, inicia o daemon de renovacao e entra
```
- **Renovacao automatica**: ao subir ou rodar em segundo plano no host, `.smolvm/refresh-token.sh --daemon` verifica a expiracao do `access_token` no keyring, renova via `agy models` no host usando o `refresh_token` antes do vencimento e aplica na VM em execucao com `smolvm machine credentials refresh`. O log sem segredos fica em `~/.local/state/smolvm/agy-token-refresh.log`.
- **Retomada de sessoes sem 403**: o proxy do `smolvm` retorna `403` se qualquer placeholder de credencial aparecer no body JSON (como em historicos de sessoes gravadas quando `AGY_ACCESS_TOKEN` ainda estava no ambiente ou em arquivos de logs antigos). Para evitar isso:
  1. `Containerfile` (`BASH_ENV` + `CMD env -u AGY_ACCESS_TOKEN`) e `setup.sh` (`dev-env.sh` + wrapper do `agy`) impedem que `AGY_ACCESS_TOKEN` entre no processo do `agy` ou em subshells.
  2. `guest-creds.sh` sanitiza automaticamente eventuais placeholders vazados em `~/.gemini/antigravity-cli/` (excluindo `bin/`, `builtin/`, `daemon/` e `antigravity-oauth-token`) e `/workspace/.brain/` (preservando o tamanho binario dos `.pb`), permitindo retomar sessoes anteriores normalmente.

O token real nunca e impresso nem gravado em disco pelos scripts. Refresh token real nunca sai do host.

**Nao monte o seu `~/.gemini` real.**

## Montagens pessoais (opcionais, via flags no `create`)
Nada de caminho do seu `/home` entra no `Smolfile`. Adicione no `machine create`:
```bash
  -v "$HOME/.gradle:/root/.gradle"            # cache do Gradle (leitura e escrita)
# -v "$HOME/.gemini-sandbox:/root/.gemini:ro" # APENAS uma copia dedicada de credenciais
```
Para ajustes persistentes e pessoais, use `.smolvm/*.local` ou `Smolfile.local`
(ignorados pelo git) e passe com `-s .smolvm/Smolfile.local`.

## Notas
- Egress restrito por `allow_hosts` (resolvido no start da VM; CDNs com IP rotativo podem exigir ajuste).
- Podman dentro da VM: o storage rootless fica em `/var/lib/containers/<usuario>` (volume ext4 da VM), e o helper `/usr/local/bin/vm-container-prep.sh` (via `sudo` restrito em `/etc/sudoers.d/dev-container-prep`) ajusta `/dev/net/tun` para `0666` no boot/setup para que `pasta`/Testcontainers/Compose operem normalmente. Alteracoes em `.devcontainer/Containerfile` exigem recriar a VM no host (`.smolvm/delete.sh && .smolvm/start.sh`).
- Limpeza: `.smolvm/delete.sh`.

## Decisoes e Contexto de Operacao
- **Dimensionamento da VM (`Smolfile`)**: configurado para metade do host de referencia (16 threads / 32 GiB -> `cpus = 8`, `memory = 16384` MiB) para evitar travamentos sob carga de build/containers. Alteracoes de CPU/memoria exigem recriar a VM (`.smolvm/delete.sh && .smolvm/start.sh`).
- **Renovacao sem segredos no repositorio**: o refresh no host usa `timeout 30s agy models` (acionado 9s antes da expiracao, dentro da janela `expiryDelta=10s` do `golang.org/x/oauth2`, e em `load_host_token()` caso ja expirado), evitando embutir `client_id`/`client_secret` OAuth no codigo (compativel com `gitleaks`).
- **Isolamento do placeholder `AGY_ACCESS_TOKEN`**:
  - O `Containerfile` define `BASH_ENV` apontando para `~/.config/dev-env.sh` e `CMD ["env", "-u", "AGY_ACCESS_TOKEN", "sleep", "infinity"]`; o `setup.sh` usa heredoc literal (`<<'ENVEOF'`) para nao expandir comandos em comentarios e cria wrapper em `~/.local/bin/agy`.
  - O `guest-creds.sh` executa com `env -u BASH_ENV` para conseguir ler `AGY_ACCESS_TOKEN` (validar a injecao do `smolvm` e derivar o prefixo de placeholder), preserva metadados nao-sensiveis em `antigravity-oauth-token` (`user_tier`, etc.) e substitui placeholders vazados em `conversations/*.pb` mantendo exatamente o mesmo comprimento em bytes para preservar o framing protobuf.
