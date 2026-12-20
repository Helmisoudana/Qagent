#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${1:-$HOME/Desktop/banque-demo}"
[[ ! -e "$DEST" ]] || { echo "Destination already exists: $DEST" >&2; exit 1; }
mkdir -p "$DEST"
cp -a "$ROOT/demo/banque-app/." "$DEST/"
rm -rf "$DEST/target"
printf 'target/\n' > "$DEST/.gitignore"
git -C "$DEST" init -q
git -C "$DEST" config user.name "QAgent Demo"
git -C "$DEST" config user.email "demo@qagent.local"
BASE=src/main/java/com/demo/banque
git -C "$DEST" add .gitignore pom.xml src/main/resources "$BASE/BanqueApplication.java" "$BASE/domain" "$BASE/repository" "$BASE/config"
git -C "$DEST" commit -q -m "init: projet banque (entites, repositories, configuration)"
git -C "$DEST" add "$BASE/service/CalculateurFrais.java" "$BASE/service/CalculateurInterets.java" "$BASE/service/ValidateurIban.java"
git -C "$DEST" commit -q -m "feat: calcul des frais, des interets et validation IBAN"
git -C "$DEST" add "$BASE/exception" "$BASE/service/CompteService.java"
git -C "$DEST" commit -q -m "feat: service des comptes (depot, retrait, virement, mouvements)"
git -C "$DEST" add "$BASE/web"
git -C "$DEST" commit -q -m "feat: API REST des comptes"
echo "Demo repository created: $DEST"
git -C "$DEST" --no-pager log --oneline
