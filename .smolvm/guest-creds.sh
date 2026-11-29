#!/usr/bin/env bash
# Escreve, DENTRO da VM, o arquivo de token sintetico (fallback em arquivo do agy, sem keyring)
# e sanitiza sessoes antigas que tenham gravado o placeholder do smolvm (evita 403 ao retomar sessoes).
set -euo pipefail
NAME="${AGY_VM_NAME:-agy}"
smolvm machine exec --name "${NAME}" -- env -u BASH_ENV bash -c '
set -euo pipefail
case "${AGY_ACCESS_TOKEN:-}" in "") echo "erro: AGY_ACCESS_TOKEN ausente na VM" >&2; exit 1;; esac
cli_dir="$HOME/.gemini/antigravity-cli"
f="${cli_dir}/antigravity-oauth-token"
umask 077
mkdir -p "${cli_dir}"

# set_header="authorization" no Smolfile substitui o header no proxy do host; nao gravar o placeholder aqui evita vaza-lo em leituras do arquivo.
base='\''{"token":{"access_token":"smolvm-managed","token_type":"Bearer","refresh_token":"fake-refresh","expiry":"2099-01-01T00:00:00Z","expires_in":3599},"auth_method":"consumer","id_token_email":"sandbox@example.com","writer_id":""}'\''
if [ -s "$f" ] && jq -e ".token.access_token == \"smolvm-managed\"" "$f" >/dev/null 2>&1; then
  tmp="$(mktemp "${f}.XXXXXX")"
  jq --argjson base "$base" ". * \$base" "$f" > "$tmp" && mv "$tmp" "$f"
else
  printf "%s\n" "$base" > "$f"
fi
echo "token sintetico escrito em $f"

if command -v node >/dev/null 2>&1; then
  node -e '\''
    const fs = require("fs");
    const path = require("path");
    const cliDir = process.argv[1];
    const wsBrain = "/workspace/.brain";
    const raw = (process.env.AGY_ACCESS_TOKEN || "").replace(/^Bearer\s+/i, "");
    const esc = (s) => s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    const prefix = "SMOL_" + "PLACEHOLDER_";
    const patterns = [new RegExp(prefix + "[A-Za-z0-9_.*=-]*", "g")];
    if (raw.length >= 12) {
      patterns.push(new RegExp(esc(raw), "g"));
      const m = raw.match(/^([A-Za-z0-9_-]{4,}[_-])[A-Za-z0-9_=-]{8,}$/);
      if (m && /(smol|placeholder|cred)/i.test(m[1])) {
        patterns.push(new RegExp(esc(m[1]) + "[A-Za-z0-9_=-]{4,}", "g"));
      }
    }
    const redactSameLen = (s) => (s.length >= 12 ? "REDACTED_" + "X".repeat(s.length - 9) : "X".repeat(s.length));
    let sanitized = 0;
    const scrubFile = (filePath) => {
      let st;
      try {
        st = fs.statSync(filePath);
      } catch {
        return;
      }
      if (!st.isFile() || st.size > 64 * 1024 * 1024) return;
      const buf = fs.readFileSync(filePath);
      let text = buf.toString("latin1");
      let changed = false;
      for (const re of patterns) {
        re.lastIndex = 0;
        if (re.test(text)) {
          re.lastIndex = 0;
          text = text.replace(re, (match) => {
            changed = true;
            return redactSameLen(match);
          });
        }
      }
      if (changed) {
        try {
          const tmp = `${filePath}.tmp.${process.pid}`;
          fs.writeFileSync(tmp, Buffer.from(text, "latin1"));
          fs.chmodSync(tmp, st.mode);
          fs.renameSync(tmp, filePath);
          sanitized += 1;
        } catch {
          // Ignora caminhos somente-leitura
        }
      }
    };
    const skipCliDirs = new Set(["bin", "builtin", "daemon"]);
    const walk = (dir, skipSet) => {
      if (!fs.existsSync(dir)) return;
      for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
        if (skipSet && skipSet.has(entry.name)) continue;
        const full = path.join(dir, entry.name);
        if (entry.isDirectory()) walk(full, null);
        else if (entry.isFile() && entry.name !== "antigravity-oauth-token") scrubFile(full);
      }
    };
    walk(cliDir, skipCliDirs);
    walk(wsBrain, null);
    if (sanitized > 0) {
      console.log(`sessoes sanitizadas (placeholders removidos): ${sanitized} arquivo(s)`);
    }
  '\'' "${cli_dir}"
fi
'
