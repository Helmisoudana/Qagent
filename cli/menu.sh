#!/usr/bin/env bash

show_menu() {
  while true; do
    show_banner
    printf '  %b[1]%b Explore demo projects\n' "$CYAN" "$RESET"
    printf '  %b[2]%b Run multi-agent generation\n' "$CYAN" "$RESET"
    printf '  %b[3]%b Run single-agent generation\n' "$CYAN" "$RESET"
    printf '  %b[4]%b Analyze an existing Java project\n' "$CYAN" "$RESET"
    printf '  %b[5]%b View latest reports\n' "$CYAN" "$RESET"
    printf '  %b[6]%b System diagnostics\n' "$CYAN" "$RESET"
    printf '  %b[0]%b Exit\n\n' "$RED" "$RESET"
    read -rp "  qagent > " choice || return 0
    case "$choice" in
      1) choose_demo; pause ;;
      2) custom_project MULTI; pause ;;
      3) custom_project SINGLE; pause ;;
      4) custom_project; pause ;;
      5) show_reports; pause ;;
      6) check_environment; pause ;;
      0) printf '\n'; success "Thanks for using QAgent"; return 0 ;;
      *) error "Invalid option"; sleep 1 ;;
    esac
  done
}

custom_project() {
  local forced_mode="${1:-}" repository mode integration
  printf '\n'
  read -r -e -p "  Path to Maven Git repository > " repository
  [[ -n "$repository" ]] || { warn "No path supplied"; return 1; }
  if [[ -n "$forced_mode" ]]; then mode="$forced_mode"; else
    read -rp "  Mode [1=SINGLE, 2=MULTI] > " pick
    case "$pick" in 1) mode=SINGLE;; 2) mode=MULTI;; *) error "Invalid mode"; return 2;; esac
  fi
  read -rp "  Generate integration tests too? [y/N] > " answer
  [[ "$answer" =~ ^[Yy]$ ]] && integration=true || integration=false
  run_generation "$repository" "$mode" "$integration" true
}

show_reports() {
  local root="$QAGENT_ROOT/qagent-output"
  step "Recent QAgent reports"
  if [[ ! -d "$root" ]]; then info "No output directory yet: $root"; return 0; fi
  find "$root" -type f \( -name qagent-report.md -o -name qagent-report.json \) -printf '%T@ %p\n' 2>/dev/null | sort -rn | head -20 | cut -d' ' -f2-
  info "Reports are stored under qagent-output/<project>/<run>/report/"
}
