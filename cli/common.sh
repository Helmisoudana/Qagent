#!/usr/bin/env bash
# Shared terminal helpers for QAgent CLI.

QAGENT_VERSION="1.0.0"
QAGENT_API_URL="${QAGENT_API_URL:-http://localhost:8080}"
QAGENT_PROFILE="${QAGENT_PROFILE:-groq}"
QAGENT_ROOT="${QAGENT_ROOT:-$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)}"
QAGENT_DEMO_HOME="${QAGENT_DEMO_HOME:-${HOME}/.qagent/demos}"
QAGENT_PID_FILE="$QAGENT_ROOT/.qagent-cli.pid"
QAGENT_LOG_FILE="$QAGENT_ROOT/qagent-cli.log"

# Respect NO_COLOR (https://no-color.org/) and non-interactive output.
if [[ -n "${NO_COLOR:-}" || ! -t 1 ]]; then
  RESET='' BOLD='' DIM='' RED='' GREEN='' YELLOW='' BLUE='' MAGENTA='' CYAN='' WHITE='' GRAY=''
else
  RESET=$'\033[0m'; BOLD=$'\033[1m'; DIM=$'\033[2m'
  RED=$'\033[31m'; GREEN=$'\033[32m'; YELLOW=$'\033[33m'
  BLUE=$'\033[34m'; MAGENTA=$'\033[35m'; CYAN=$'\033[36m'
  WHITE=$'\033[97m'; GRAY=$'\033[90m'
fi

success() { printf '%b✔%b %s\n' "$GREEN" "$RESET" "$*"; }
info()    { printf '%bℹ%b %s\n' "$CYAN" "$RESET" "$*"; }
warn()    { printf '%b⚠%b %s\n' "$YELLOW" "$RESET" "$*"; }
error()   { printf '%b✖%b %s\n' "$RED" "$RESET" "$*" >&2; }
step()    { printf '\n%b➜ %s%b\n' "$BOLD$CYAN" "$*" "$RESET"; }

pause() {
  [[ -t 0 ]] || return 0
  printf '\n%bPress Enter to continue...%b' "$DIM" "$RESET"
  read -r _ || true
}

require_command() {
  local cmd="$1" label="${2:-$1}"
  if command -v "$cmd" >/dev/null 2>&1; then
    success "$label found"
    return 0
  fi
  error "$label is required but was not found in PATH."
  return 1
}

api_ready() {
  curl -fsS --connect-timeout 2 --max-time 4 "$QAGENT_API_URL/v3/api-docs" >/dev/null 2>&1
}

show_banner() {
  clear 2>/dev/null || true
  printf '%b' "$CYAN$BOLD"
  cat <<'BANNER'
   ██████╗      █████╗  ██████╗ ███████╗███╗   ██╗████████╗
  ██╔═══██╗    ██╔══██╗██╔════╝ ██╔════╝████╗  ██║╚══██╔══╝
  ██║   ██║    ███████║██║  ███╗█████╗  ██╔██╗ ██║   ██║
  ██║▄▄ ██║    ██╔══██║██║   ██║██╔══╝  ██║╚██╗██║   ██║
  ╚██████╔╝    ██║  ██║╚██████╔╝███████╗██║ ╚████║   ██║
   ╚══▀▀═╝     ╚═╝  ╚═╝ ╚═════╝ ╚══════╝╚═╝  ╚═══╝   ╚═╝
BANNER
  printf '%b' "$RESET"
  printf '       %bAUTONOMOUS AI TEST GENERATION ENGINE%b\n' "$WHITE$BOLD" "$RESET"
  printf '                    %bVersion %s · Groq edition%b\n' "$DIM" "$QAGENT_VERSION" "$RESET"
  printf '%b━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━%b\n\n' "$CYAN" "$RESET"
}
