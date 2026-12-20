#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BIN_DIR="${HOME}/.local/bin"
mkdir -p "$BIN_DIR"
chmod +x "$ROOT/bin/qagent"
for file in "$ROOT"/cli/*.sh; do chmod +x "$file"; done
ln -sfn "$ROOT/bin/qagent" "$BIN_DIR/qagent"

if [[ ":$PATH:" != *":$BIN_DIR:"* ]]; then
  PROFILE_FILE="$HOME/.bashrc"
  [[ -f "$HOME/.zshrc" && "${SHELL:-}" == */zsh ]] && PROFILE_FILE="$HOME/.zshrc"
  if ! grep -Fq 'export PATH="$HOME/.local/bin:$PATH"' "$PROFILE_FILE" 2>/dev/null; then
    printf '\n# QAgent CLI\nexport PATH="$HOME/.local/bin:$PATH"\n' >> "$PROFILE_FILE"
  fi
fi

printf '\nQAgent CLI installed.\n'
printf 'If needed, run: export PATH="$HOME/.local/bin:$PATH"\n'
printf 'Then: qagent doctor\n'
printf 'Then: qagent\n\n'
