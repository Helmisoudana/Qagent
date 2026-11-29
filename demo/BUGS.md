# Corrige : bugs injectes dans banque-app

> Fichier reserve a l'evaluation. Ne jamais le donner a QAgent ni le copier dans le depot cible.

Chaque bug contredit une regle ecrite dans la Javadoc de la classe (la "specification").
Un agent de test qui lit la specification peut donc detecter l'ecart : c'est le probleme de l'oracle.

| # | Classe | Regle violee | Code bugge | Correction | Categorie | Difficulte |
|---|---|---|---|---|---|---|
| B1 | `CompteService.retirer` | Atteindre exactement la limite de decouvert est autorise | `compareTo(...) <= 0` | `< 0` | Valeur limite | Moyen |
| B2 | `CalculateurFrais.fraisRetrait` | Frais COURANT plafonnes a 5,00 EUR | `frais.max(MIN)` sans plafond | `.max(MIN).min(MAX)` | Regle oubliee | Facile |
| B3 | `CompteService.virer` | Virement vers le meme compte interdit | `idSource == idDestination` (compare des references `Long`) | `Objects.equals(...)` | Piege Java (cache `Long` -128..127) | Difficile |
| B4 | `CalculateurInterets.interets` | interets = solde x taux x jours/365 | `jours / 365` (division entiere, vaut 0 si jours < 365) | division `BigDecimal` | Calcul | Facile |
| B5 | `ValidateurIban.estValide` | Longueur de 15 a 34 caracteres **inclus** | `length() <= 15` | `< 15` | Valeur limite | Moyen |
| B6 | `CompteService.deposer` | Montant strictement positif | `signum() < 0` (0 accepte) | `<= 0` | Valeur limite | Facile |
| B7 | `CompteService.derniersMouvements` | Si n depasse le nombre de mouvements, tout retourner | `subList(0, n)` (IndexOutOfBounds) | `subList(0, min(n, size))` | Hors limites | Moyen |
| B8 | `CompteService.virer` | Montant strictement positif | `montant.equals(BigDecimal.ZERO)` (0.00 != 0 pour `equals`) | `signum() <= 0` | Piege `BigDecimal` | Difficile |
| B9 | `GestionErreurs` | Compte inexistant : HTTP 404 | `CompteIntrouvableException` non geree (500) | `@ExceptionHandler` -> 404 | Integration | Moyen |

Repartition : 4 bugs de valeur limite, 2 pieges du langage, 2 erreurs de regle ou de calcul, 1 bug d'integration HTTP.
Niveaux : 3 faciles, 4 moyens, 2 difficiles.

## Verite terrain

- `oracle-tests/` : 9 tests (un par bug). Sur la version buggee, les 9 echouent ; sur la version corrigee, les 9 passent (verifie).
- `oracle-tests/corrections.diff` : toutes les corrections. Depuis la racine du projet cible :
  `git apply -p1 chemin/vers/corrections.diff`
- `oracle-tests/corrections/B1.diff` ... `B9.diff` : une correction par bug (`git apply Bi.diff`).
- `scripts/evaluer.py` applique automatiquement la methode ci-dessous :
  `python scripts/evaluer.py qagent-output/<projet>/<lancement>`

## Mesurer si QAgent a trouve un bug Bi

Methode de type Defects4J :

1. Lancer les tests generes par QAgent sur la version **buggee**.
2. Lancer les memes tests sur la version ou **seul Bi est corrige**.
3. Bi est **detecte** si au moins un test echoue en 1 et passe en 2.

Le rapport QAgent peut aussi signaler Bi comme "bug suspecte" : comparer ce signalement avec ce tableau
pour compter les vrais positifs et les faux positifs.
