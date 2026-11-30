# Demo QAgent : banque-app

Petite application Spring Boot (comptes bancaires) qui sert de **projet cible** a QAgent.
Elle contient **9 bugs injectes volontairement** et ne contient **aucun test** : c'est a QAgent de les ecrire.

## Contenu

```
demo/
  banque-app/      Le projet cible (Spring Boot 3, JPA + H2, API REST), sans tests
  oracle-tests/    Tests de reference (un par bug) + corrections.diff : verite terrain, reserves a l'evaluation
  BUGS.md          Le corrige : liste des bugs, regle violee, correction, difficulte
  init-demo.ps1    Cree le depot git cible avec un historique de 4 commits
```

## Fonctionnalites de banque-app

| Classe | Role | Type de test attendu |
|---|---|---|
| `CalculateurFrais` | Frais de retrait (COURANT : 1 %, min 1 EUR, max 5 EUR ; EPARGNE : 2 EUR) | Unitaire |
| `CalculateurInterets` | Interets simples au prorata des jours | Unitaire |
| `ValidateurIban` | Validation ISO 13616 (modulo 97) | Unitaire, parametre |
| `CompteService` | Ouverture, depot, retrait, virement, mouvements | Unitaire (Mockito) + integration |
| `CompteController` + `GestionErreurs` | API REST `/api/comptes` | Integration (`@WebMvcTest`) |

> Une demo plus legere existe : **panier-app** (Java pur, 4 bugs, ~2 min), voir [PANIER-BUGS.md](PANIER-BUGS.md).

Les regles metier sont ecrites dans la Javadoc de chaque classe : c'est la specification que l'agent doit verifier.

## Lancer la demo

1. Creer le depot cible (par defaut `Bureau\banque-demo`) :
   ```powershell
   powershell -ExecutionPolicy Bypass -File demo\init-demo.ps1
   ```
2. Demarrer Ollama et QAgent (`mvn spring-boot:run` a la racine de QAgent).
3. Lancer la generation :
   ```bash
   curl -X POST http://localhost:8080/api/v1/qagent/generate -H "Content-Type: application/json" -d "{\"repositoryPath\": \"C:/Users/<vous>/Desktop/banque-demo\", \"mode\": \"MULTI\"}"
   ```
4. Comparer le resultat avec `BUGS.md` (voir la methode de mesure dans ce fichier).

## Verifier la verite terrain

Copier `oracle-tests/src/test` dans une copie de `banque-app`, puis :

```bash
mvn test -Dtest=Oracle*
```

- Version buggee : 9 tests, 9 echecs.
- Apres `git apply -p1 ../oracle-tests/corrections.diff` : 9 tests, 9 succes.
