#!/usr/bin/env bash

RESET='\033[0m'
BOLD='\033[1m'
DIM='\033[2m'

RED='\033[31m'
GREEN='\033[32m'
YELLOW='\033[33m'
BLUE='\033[34m'
MAGENTA='\033[35m'
CYAN='\033[36m'
WHITE='\033[97m'

BG_BLUE='\033[44m'
BG_GREEN='\033[42m'

success() {
    echo -e "${GREEN}✔${RESET} $1"
}

error() {
    echo -e "${RED}✖${RESET} $1"
}

info() {
    echo -e "${CYAN}ℹ${RESET} $1"
}

step() {
    echo -e "\n${BOLD}${BLUE}➜ $1${RESET}"
}

warning() {
    echo -e "${YELLOW}⚠ $1${RESET}"
}