<!-- Auteur : helmi soudana / QAgent -->
# Demo legere : panier-app

Petit panier d'achat en **Java pur** (pas de Spring, pas de base de donnees) : 4 classes, **4 bugs injectes**.
Un lancement de QAgent dure quelques minutes : ideal pour une demonstration en soutenance.

| Classe | Role |
|---|---|
| `Article` | Article du catalogue (nom, prix) |
| `Panier` | Ajout, retrait, nombre d'articles, total |
| `CalculateurRemise` | Remise de 0 %, 5 % ou 10 % selon le montant |
| `ValidateurCodePromo` | Code promo `PROMO` + 3 chiffres, casse ignoree |

Les regles sont ecrites dans la Javadoc : c'est la specification que QAgent doit verifier.

## Le corrige (a ne pas montrer a l'agent)

| Bug | Classe / methode | Regle (Javadoc) | Code bugge | Correction | Type |
|---|---|---|---|---|---|
| B1 | `CalculateurRemise.remise` | 5 % de 50,00 a 100,00 EUR **inclus** (100,00 -> 5,00) | `compareTo(SEUIL_HAUT) >= 0` | `> 0` | Valeur limite |
| B2 | `Panier.ajouter` | Quantite d'au moins 1 | `quantite < 0` (0 accepte) | `quantite < 1` | Valeur limite |
| B3 | `Panier.total` | Total = somme de prix x quantite | la quantite est oubliee | `prix.multiply(quantite)` | Calcul |
| B4 | `ValidateurCodePromo.estValide` | La casse est ignoree (`promo123` valide) | pas de mise en majuscules | `toUpperCase()` | Regle oubliee |

Verite terrain : `panier-oracle/` (un test par bug) et `panier-oracle/corrections/B1.diff` ... `B4.diff`.

## Resultat obtenu (Groq, gpt-oss-120b)

**4 bugs sur 4 detectes** en moins de 2 minutes, 3 fichiers de test sur 3 compilent (essai 23 de `docs/RESULTATS.md`).

## Lancer la demo en une commande (soutenance)

```bash
powershell -ExecutionPolicy Bypass -File demo\lancer-demo.ps1
```

Le script cree `panier-demo` s'il n'existe pas, demarre QAgent (profil `groq`, ou `-Profil gemini` / `-Profil dev`)
dans une fenetre a part, analyse le projet, affiche le resume en couleur et ouvre `suspected-bugs/` et le rapport.

## Lancer la demo etape par etape

```bash
powershell -ExecutionPolicy Bypass -File demo\init-panier.ps1
```

Puis, QAgent lance :

```bash
curl -X POST http://localhost:8080/api/v1/qagent/generate -H "Content-Type: application/json" -d "{\"repositoryPath\": \"C:/Users/<vous>/Desktop/panier-demo\", \"mode\": \"SINGLE\", \"generateIntegration\": false}"
```

Evaluation (bugs detectes sur 4) :

```bash
python scripts/evaluer.py qagent-output/panier-demo/<date> --demo demo/panier-app --patches demo/panier-oracle/corrections
```
