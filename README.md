<!-- Auteur : helmi soudana / QAgent -->
# QAgent

Agent de test autonome (matiere **Test et Validation**) : il lit l'historique git d'un projet Java,
**genere des tests** unitaires et d'integration avec un LLM, les **execute et les corrige**, mesure leur qualite
(**couverture JaCoCo**, **analyse de mutation PIT**) et **signale les bugs** qu'ils revelent.

Explication detaillee des agents et du pipeline : [docs/QAgent-agents-pipeline.pdf](docs/QAgent-agents-pipeline.pdf).
Resultats des essais : [docs/RESULTATS.md](docs/RESULTATS.md).

## Ce que fait QAgent

1. lit les classes modifiees dans `git log` (au commit demande) ;
2. un agent LLM ecrit les tests (JUnit 5, Mockito, Spring Boot Test) ;
3. chaque test est compile et execute dans une copie isolee du projet (le projet cible n'est jamais modifie) ;
4. en cas d'echec, un agent **JUGE** dit, d'apres la Javadoc seule, si c'est le test ou le code qui a tort :
   test faux -> corrige par l'agent **FIXER** ; code faux -> **bug suspecte** ;
5. couverture et score de mutation des tests valides ;
6. rapport JSON et Markdown.

## Prerequis

- Java 17+ et Maven 3.9+ (le projet cible doit etre un projet Maven)
- un LLM : **Groq** (gratuit, recommande) ou **Ollama** en local

## Lancer

### Avec Groq (recommande)

1. Creer une cle sur https://console.groq.com
2. Creer a la racine le fichier `qagent-secrets.properties` (ignore par git) :
   ```
   qagent.openai.api-key=votre_cle
   ```
3. Construire et lancer :
   ```bash
   mvn package -DskipTests
   java -jar target/qagent-1.0.0.jar --spring.profiles.active=groq
   ```

### Avec Ollama en local

```bash
ollama pull qwen2.5-coder:7b
mvn package -DskipTests
java -jar target/qagent-1.0.0.jar
```

Petit GPU : profil `dev` (`--spring.profiles.active=dev`, modele 3b, plus rapide mais tests moins bons).

## Generer les tests

Deux projets de demonstration :

- **`demo/panier-app`** (leger, recommande pour une demo) : Java pur, 4 classes, 4 bugs, environ 2 minutes avec Groq.
  Voir [demo/PANIER-BUGS.md](demo/PANIER-BUGS.md) ; depot cree par `demo\init-panier.ps1`.
- **`demo/banque-app`** (complet) : Spring Boot, 9 bugs, environ 17 minutes. Voir [demo/README.md](demo/README.md).

Exemple sur banque-app :

```bash
curl -X POST http://localhost:8080/api/v1/qagent/generate -H "Content-Type: application/json" -d "{\"repositoryPath\": \"C:/Users/<vous>/Desktop/banque-demo\", \"mode\": \"SINGLE\"}"
```

| Champ | Defaut | Description |
|---|---|---|
| `repositoryPath` | (obligatoire) | Dossier du depot git cible |
| `mode` | selon le profil | `SINGLE` (1 agent) ou `MULTI` (analyseur -> redacteur -> relecteur) |
| `generateUnit` / `generateIntegration` | `true` | Types de tests a produire |
| `include` | tous | Fichiers a traiter, ex. `["CompteService.java"]` |
| `maxCommits` / `ref` | `50` / `HEAD` | Historique lu |
| `unpushedOnly` | `false` | Seulement les commits **pas encore pousses** (`git log origin/<branche>..HEAD`) : a lancer avant un `git push` |

Swagger UI : http://localhost:8080/swagger-ui.html

## Resultat

```
qagent-output/<projet>/<date>/
  unit/ , integration/      tests valides (a copier dans src/test/java du projet)
  suspected-bugs/           tests qui revelent un bug du code (a lire en premier)
  rejected/                 tests non corriges + message d'erreur
  to-review/                versions completes des tests dont des methodes ont ete retirees
  report/qagent-report.md   statuts, couverture, score de mutation, bugs suspectes
```

| Statut | Signification |
|---|---|
| `PASSED` | compile et passe |
| `SUSPECTED_BUG` | echoue a cause d'un bug probable du code |
| `FAILED` / `COMPILE_ERROR` | n'a pas pu etre corrige |

Pour mesurer les bugs trouves sur banque-app : `python scripts/evaluer.py qagent-output/banque-demo/<date>`.

## Tests de QAgent

```bash
mvn verify
```

Tests unitaires et d'integration (Maven reel, faux serveurs LLM).

## Architecture

Architecture hexagonale : `domain` (modeles) <- `application` (pipeline, agents, ports) <- `infrastructure`
(REST, JGit, Ollama / Groq, Maven, JaCoCo, PIT). Detail dans le PDF.

> QAgent execute le code du projet cible avec Maven : a utiliser sur des projets de confiance.
> Avec Groq, le code analyse est envoye a Groq. Les tests generes par un LLM doivent etre relus.
