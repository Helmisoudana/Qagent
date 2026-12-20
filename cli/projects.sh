#!/usr/bin/env bash

create_demo_repo() {
  local kind="$1" destination="$2" source base
  case "$kind" in
    panier) source="$QAGENT_ROOT/demo/panier-app"; base="src/main/java/com/demo/panier" ;;
    banque) source="$QAGENT_ROOT/demo/banque-app"; base="src/main/java/com/demo/banque" ;;
    *) error "Unknown demo project: $kind"; return 2 ;;
  esac

  [[ -d "$source" ]] || { error "Demo source not found: $source"; return 1; }
  [[ ! -e "$destination" ]] || { error "Destination already exists: $destination"; info "Choose another path or remove it manually."; return 1; }
  mkdir -p "$(dirname "$destination")" || return 1
  mkdir -p "$destination" || return 1
  cp -a "$source/." "$destination/"
  rm -rf "$destination/target"
  printf 'target/\n' > "$destination/.gitignore"

  git -C "$destination" init -q || return 1
  git -C "$destination" config core.autocrlf false
  git -C "$destination" config user.name "QAgent Demo"
  git -C "$destination" config user.email "demo@qagent.local"

  if [[ "$kind" == "panier" ]]; then
    git -C "$destination" add .gitignore pom.xml "$base/Article.java" "$base/Panier.java"
    git -C "$destination" commit -q -m "init: panier (articles, panier, total)"
    git -C "$destination" add "$base/CalculateurRemise.java" "$base/ValidateurCodePromo.java"
    git -C "$destination" commit -q -m "feat: remise selon le montant et codes promo"
  else
    git -C "$destination" add .gitignore pom.xml src/main/resources "$base/BanqueApplication.java" "$base/domain" "$base/repository" "$base/config"
    git -C "$destination" commit -q -m "init: projet banque (entites, repositories, configuration)"
    git -C "$destination" add "$base/service/CalculateurFrais.java" "$base/service/CalculateurInterets.java" "$base/service/ValidateurIban.java"
    git -C "$destination" commit -q -m "feat: calcul des frais, des interets et validation IBAN"
    git -C "$destination" add "$base/exception" "$base/service/CompteService.java"
    git -C "$destination" commit -q -m "feat: service des comptes (depot, retrait, virement, mouvements)"
    git -C "$destination" add "$base/web"
    git -C "$destination" commit -q -m "feat: API REST des comptes"
  fi
  success "Demo repository created: $destination"
  git -C "$destination" --no-pager log --oneline
}

choose_demo() {
  printf '\n%bDEMO PROJECTS%b\n\n' "$BOLD$WHITE" "$RESET"
  printf '  %b[1]%b Shopping Cart  %b(panier-app · lightweight · 4 seeded bugs)%b\n' "$CYAN" "$RESET" "$DIM" "$RESET"
  printf '  %b[2]%b Banking System %b(banque-app · Spring Boot · 9 seeded bugs)%b\n' "$CYAN" "$RESET" "$DIM" "$RESET"
  printf '  %b[0]%b Back\n\n' "$RED" "$RESET"
  read -rp "  Select project > " pick
  case "$pick" in
    1) run_demo panier ;;
    2) run_demo banque ;;
    0) return 0 ;;
    *) error "Invalid selection"; return 2 ;;
  esac
}
