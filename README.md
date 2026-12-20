<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="assets/qagent-logo-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="assets/qagent-logo-light.png">
  <img alt="QAgent" src="assets/qagent-logo-light.png" width="520">
</picture>

**Agent de test autonome pour projets Java : il lit votre historique git, écrit les tests, les exécute, les corrige et signale les vrais bugs.**
**Tout LLM (Ollama local, Groq, Gemini) · Java 17 · Spring Boot · aucune donnée n'est obligée de quitter votre machine.**

<p>
  <a href="https://github.com/<votre-user>/QAgent/actions"><img alt="CI" src="https://img.shields.io/github/actions/workflow/status/<votre-user>/QAgent/ci.yml?branch=main&style=flat-square&label=CI"></a>
  <img alt="Java 17+" src="https://img.shields.io/badge/Java-17%2B-ED8B00?style=flat-square&logo=openjdk&logoColor=white">
  <img alt="Spring Boot 3.3" src="https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=flat-square&logo=springboot&logoColor=white">
  <img alt="Maven" src="https://img.shields.io/badge/build-Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white">
  <img alt="LLM" src="https://img.shields.io/badge/LLM-Ollama%20%7C%20Groq%20%7C%20Gemini-6366F1?style=flat-square">
  <img alt="Architecture" src="https://img.shields.io/badge/architecture-hexagonale-14B8A6?style=flat-square">
</p>

<p>
  <a href="#démarrage-rapide">Démarrage rapide</a> ·
  <a href="#comment-ça-marche">Comment ça marche</a> ·
  <a href="#résultats-mesurés">Résultats</a> ·
  <a href="#utilisation-de-lapi">API</a> ·
  <a href="docs/RESULTATS.md">Journal d'essais</a> ·
  <a href="docs/QAgent-agents-pipeline.pdf">Pipeline (PDF)</a>
</p>
<p align="center">
  <img src="assets/qagent-demo.gif" alt="Démonstration animée de QAgent CLI" width="900">
</p>


<sub>QAgent sur le projet de démonstration <code>panier-app</code> : 4 bugs injectés, 4 détectés en moins de 2 minutes (Groq, <code>gpt-oss-120b</code>).</sub>

</div>

---

## Pourquoi QAgent ?

Un LLM qui écrit des tests « copie » souvent le comportement du code, **bugs compris** : les tests passent, le bug reste.
QAgent s'attaque à ce *problème de l'oracle* : les valeurs attendues viennent de la **spécification (Javadoc)**, jamais du code.
Quand un test échoue, un agent **JUGE** décide, d'après la spécification seule, si c'est le **test** ou le **code** qui a tort.

| Ce que vous obtenez | Comment |
| --- | --- |
| **Des tests qui compilent et passent** | Boucle compiler → exécuter → corriger, dans une copie isolée du projet |
| **Des bugs signalés, pas masqués** | Agent JUGE : test faux → corrigé ; code faux → `SUSPECTED_BUG` |
| **Une mesure de qualité réelle** | Couverture JaCoCo + analyse de mutation PIT + tours d'amélioration |
| **Une localisation des bugs** | Les mutants survivants sont comparés à la spécification par l'agent LOCALISATEUR |
| **Le choix du modèle** | Ollama en local (gratuit, privé) ou API compatible OpenAI (Groq, Gemini) |

---

## Démarrage rapide

**Prérequis** : Java 17+, Maven 3.9+ (le projet analysé doit être un projet Maven), et un LLM.

```bash
git clone https://github.com/<votre-user>/QAgent.git && cd QAgent
mvn package -DskipTests
```

<table>
<tr>
<th>☁️ Groq (gratuit, recommandé)</th>
<th>🖥️ Ollama (100 % local)</th>
</tr>
<tr>
<td>

1. Créez une clé sur [console.groq.com](https://console.groq.com)
2. Créez `qagent-secrets.properties` à la racine (ignoré par git) :
   ```properties
   qagent.openai.api-key=VOTRE_CLE
   ```
3. Lancez :
   ```bash
   java -jar target/qagent-1.0.0.jar \
     --spring.profiles.active=groq
   ```

</td>
<td>

1. Installez [Ollama](https://ollama.com), puis :
   ```bash
   ollama pull qwen2.5-coder:7b
   ```
2. Lancez :
   ```bash
   java -jar target/qagent-1.0.0.jar
   ```
3. Petit GPU : ajoutez `--spring.profiles.active=dev` (modèle 3b, plus rapide, tests moins bons)

</td>
</tr>
</table>

### Essayer en 2 minutes

Le dépôt contient un projet cible prêt à l'emploi, `demo/panier-app` (Java pur, 4 classes, **4 bugs injectés**) :

```powershell
# Windows : crée le dépôt cible, démarre QAgent, analyse, ouvre les bugs trouvés
demo.bat
```

Étape par étape : voir [demo/PANIER-BUGS.md](demo/PANIER-BUGS.md). Une démo plus complète (`banque-app`, Spring Boot, 9 bugs) est décrite dans [demo/README.md](demo/README.md).

---

## Comment ça marche

```mermaid
flowchart LR
    A[(Dépôt git cible)] -->|JGit| B[Classes modifiées<br/>+ Javadoc]
    B --> C[Agent rédacteur<br/>JUnit 5 · Mockito]
    C --> D[Compile + exécute<br/>copie isolée · Maven]
    D -->|échec| E{JUGE<br/>qui a tort ?}
    E -->|test faux| F[FIXER] --> D
    E -->|code faux| G[SUSPECTED_BUG]
    D -->|succès| H[JaCoCo + PIT<br/>couverture · mutation]
    H --> I[LOCALISATEUR<br/>mutants vs spécification]
    G --> R[Rapport<br/>JSON + Markdown]
    I --> R
```

1. **Lit** les classes modifiées dans `git log` (au commit demandé, ou seulement les commits non poussés).
2. **Écrit** les tests (JUnit 5, Mockito, Spring Boot Test) avec un agent unique (`SINGLE`) ou un pipeline `MULTI` : analyseur → rédacteur → relecteur.
3. **Exécute** chaque test dans une copie isolée du projet : le projet cible n'est jamais modifié.
4. **Départage** les échecs (JUGE) puis **corrige** les tests faux (FIXER, après des réparations mécaniques sans IA : imports, préfixes de classe).
5. **Mesure** couverture et score de mutation, puis **localise** les bugs via les mutants survivants.
6. **Rapporte** : statut de chaque test, bugs suspectés, couverture, mutation.

### Les huit rôles d'agents

| Rôle | Mission |
| --- | --- |
| `ANALYZER` | Analyse la classe et son contexte avant l'écriture |
| `UNIT_TEST_WRITER` / `INTEGRATION_TEST_WRITER` | Écrivent les tests unitaires / d'intégration |
| `REVIEWER` | Relit les tests produits (mode `MULTI`) |
| `GENERALIST` | Fait tout en un seul passage (mode `SINGLE`) |
| `FIXER` | Corrige un test à partir des erreurs de compilation ou d'exécution |
| `JUDGE` | Décide, d'après la spécification seule, si le test ou le code est faux |
| `LOCALIZER` | Compare une ligne et sa version mutée à la spécification pour localiser un bug |

Chaque rôle a ses propres réglages (modèle, température, contexte) dans `application.yml`. On peut donc, par exemple, confier le JUGE à un petit modèle local et la rédaction à un grand modèle distant.

---

## Résultats mesurés

Tous les chiffres viennent du [journal d'essais](docs/RESULTATS.md) (essais 0 à 24), évalués par [`scripts/evaluer.py`](scripts/evaluer.py) contre une vérité terrain (`demo/*-oracle`).

| Projet cible | Modèle | Fichiers qui compilent | Bugs trouvés | Durée |
| --- | --- | --- | --- | --- |
| `panier-app` (4 bugs) | Groq `gpt-oss-120b` | 3 / 3 | **4 / 4** | **1 min 49** |
| `panier-app` (4 bugs) | Gemini `gemini-3-flash-preview` | 2 / 3 | 3 / 4 | 4 min 30 |
| `banque-app` (9 bugs, Spring Boot) | Groq `gpt-oss-120b` | 11 / 12 | **5 / 9** trouvés ou localisés | 17 min 37 |

Ce qui a fait progresser les résultats : donner à l'agent le **contexte des dépendances**, les **réparations sans IA**, la **règle d'oracle** dans les prompts (essai 22 → 23 : de 2/4 à 4/4), et l'exécution correcte des classes `@Nested`.

### Limites connues

- Une méthode de test paramétrée est jugée **en bloc** : un cas faux caché parmi de vrais cas peut produire un faux positif.
- Les pièges Java subtils (`Long` vs `long`, `BigDecimal.equals`) restent difficiles : B3 et B8 de `banque-app` ne sont pas détectés.
- La mutation mesure la fidélité au code **actuel**, pas la conformité à la spécification : d'où l'agent LOCALISATEUR.
- Les tests générés par un LLM **doivent être relus** avant d'être intégrés.

---

## Utilisation de l'API

QAgent expose une API REST (Swagger UI : <http://localhost:8080/swagger-ui.html>).

```bash
curl -X POST http://localhost:8080/api/v1/qagent/generate \
  -H "Content-Type: application/json" \
  -d '{"repositoryPath": "C:/Users/vous/Desktop/panier-demo", "mode": "SINGLE", "generateIntegration": false}'
```

| Champ | Défaut | Description |
| --- | --- | --- |
| `repositoryPath` | *(obligatoire)* | Dossier du dépôt git cible |
| `mode` | selon le profil | `SINGLE` (1 agent) ou `MULTI` (analyseur → rédacteur → relecteur) |
| `generateUnit` / `generateIntegration` | `true` | Types de tests à produire |
| `include` | tous | Fichiers à traiter, ex. `["CompteService.java"]` |
| `maxCommits` / `ref` / `since` | `50` / `HEAD` / – | Historique lu |
| `execute` | `true` | Compiler, exécuter et corriger les tests |
| `unpushedOnly` | `false` | Seulement les commits **pas encore poussés** : à lancer avant un `git push` |

### Sortie

```text
qagent-output/<projet>/<date>/
├── unit/  integration/        tests validés (à copier dans src/test/java)
├── suspected-bugs/            tests qui révèlent un bug du code → à lire en premier
├── rejected/                  tests non corrigés + message d'erreur
├── to-review/                 versions complètes des tests dont des méthodes ont été retirées
└── report/qagent-report.md    statuts, couverture, mutation, bugs suspectés
```

| Statut | Signification |
| --- | --- |
| `PASSED` | Compile et passe : prêt à être intégré |
| `SUSPECTED_BUG` | Échoue à cause d'un bug probable du code |
| `FAILED` | Compile, mais des tests échouent encore après les corrections |
| `COMPILE_ERROR` | Ne compile pas après toutes les tentatives |
| `NOT_RUN` | Exécution désactivée ou impossible : test non vérifié |

---

## Configuration

| Profil | Fournisseur | Activation |
| --- | --- | --- |
| *(défaut)* | Ollama local, `qwen2.5-coder:7b` | – |
| `dev` | Ollama local, modèle 3b | `--spring.profiles.active=dev` |
| `cloud` | Ollama Cloud (`:cloud`) | `--spring.profiles.active=cloud` |
| `groq` | Groq (API compatible OpenAI) | `--spring.profiles.active=groq` |
| `gemini` | Google Gemini (API compatible OpenAI) | `--spring.profiles.active=gemini` |

Réglages principaux (`application.yml`) : `qagent.default-mode`, `qagent.execution.max-fix-attempts`, `qagent.quality.mutation-enabled`, `qagent.agents.<rôle>.model`. Les clés d'API ne sont **jamais** écrites dans les fichiers du dépôt : fichier local `qagent-secrets*.properties` (ignoré par git) ou variable d'environnement `QAGENT_OPENAI_APIKEY`.

---

## Architecture

Architecture hexagonale : `domain` ← `application` ← `infrastructure`.

```text
src/main/java/com/qagent/
├── domain/           modèles (SourceUnit, GeneratedTest, QualityReport…) et règles pures
├── application/      cas d'usage, boucles (TestExecutionLoop, QualityLoop), stratégies SINGLE / MULTI,
│                     catalogue de prompts, ports (LlmAgentPort, TestRunnerPort, GitHistoryPort…)
└── infrastructure/   adaptateurs : REST, JGit, Ollama / OpenAI-compatible, Maven, JaCoCo, PIT, JavaParser
```

Changer de LLM revient à changer d'adaptateur de sortie : le cœur métier n'en sait rien. Détail complet : [docs/QAgent-agents-pipeline.pdf](docs/QAgent-agents-pipeline.pdf) et [rapport](docs/QAgent-rapport.pdf).

| Brique | Technologie |
| --- | --- |
| Application | Java 17, Spring Boot 3.3, Spring Web / Validation |
| Historique git | Eclipse JGit |
| Analyse de code | JavaParser |
| Exécution et qualité | Maven, JaCoCo, PIT (mutation) |
| API et documentation | springdoc-openapi (Swagger UI) |

## Tests

```bash
mvn verify      # tests unitaires + tests d'intégration (vrai Maven, faux serveurs LLM)
```

## Sécurité et confidentialité

- QAgent **exécute le code du projet cible** avec Maven : à utiliser sur des projets de confiance.
- Avec Groq, Gemini ou Ollama Cloud, **le code analysé est envoyé au fournisseur** : à réserver aux projets non confidentiels. Avec Ollama local, rien ne quitte votre machine.
- Le projet cible n'est jamais modifié : tout se passe dans une copie isolée.

## Documentation

[Pipeline et agents (PDF)](docs/QAgent-agents-pipeline.pdf) · [Rapport (PDF)](docs/QAgent-rapport.pdf) · [Journal des essais](docs/RESULTATS.md) · [Plan du projet](docs/PLAN.md) · [Démos](demo/README.md)

## Contribuer

Les issues et pull requests sont les bienvenues : forkez, créez une branche, lancez `mvn verify`, puis ouvrez une PR.

## Licence

Ce projet est distribué sous licence [MIT](LICENSE) 

## Auteur

**Helmi Soudana** — projet réalisé dans le cadre de la matière *Test et Validation*.

**Haroun Moussa** — projet réalisé dans le cadre de la matière *Test et Validation*.