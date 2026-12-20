#!/usr/bin/env bash

source "$(dirname "${BASH_SOURCE[0]}")/colors.sh"

show_banner() {

clear

echo -e "${CYAN}${BOLD}"
cat << 'EOF'

  ██████╗      █████╗  ██████╗ ███████╗███╗   ██╗████████╗
  ██╔═══██╗    ██╔══██╗██╔════╝ ██╔════╝████╗  ██║╚══██╔══╝
  ██║   ██║    ███████║██║  ███╗█████╗  ██╔██╗ ██║   ██║
  ██║▄▄ ██║    ██╔══██║██║   ██║██╔══╝  ██║╚██╗██║   ██║
  ╚██████╔╝    ██║  ██║╚██████╔╝███████╗██║ ╚████║   ██║
   ╚══▀▀═╝     ╚═╝  ╚═╝ ╚═════╝ ╚══════╝╚═╝  ╚═══╝   ╚═╝

EOF

echo -e "${RESET}"
echo -e "${WHITE}        AUTONOMOUS AI TEST GENERATION ENGINE${RESET}"
echo -e "${DIM}                   Version 1.0.0${RESET}"
echo ""
echo -e "${CYAN}━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━${RESET}"
echo ""

}