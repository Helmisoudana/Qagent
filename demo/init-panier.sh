#!/usr/bin/env bash
set -Eeuo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DEST="${1:-$HOME/Desktop/panier-demo}"
[[ ! -e "$DEST" ]] || { echo "Destination already exists: $DEST" >&2; exit 1; }
mkdir -p "$DEST"
cp -a "$ROOT/demo/panier-app/." "$DEST/"
rm -rf "$DEST/target"
printf 'target/\n' > "$DEST/.gitignore"
git -C "$DEST" init -q
git -C "$DEST" config user.name "QAgent Demo"
git -C "$DEST" config user.email "demo@qagent.local"
BASE=src/main/java/com/demo/panier
git -C "$DEST" add .gitignore pom.xml "$BASE/Article.java" "$BASE/Panier.java"
git -C "$DEST" commit -q -m "init: panier (articles, panier, total)"
git -C "$DEST" add "$BASE/CalculateurRemise.java" "$BASE/ValidateurCodePromo.java"
git -C "$DEST" commit -q -m "feat: remise selon le montant et codes promo"
echo "Demo repository created: $DEST"
git -C "$DEST" --no-pager log --oneline
