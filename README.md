<!-- Auteur : helmi soudana / QAgent -->
# QAgent

Projet Spring Boot 3 / Java 17 en **architecture hexagonale** qui :

1. lit l'historique **git** (`git log`) d'un projet cible avec JGit,
2. retrouve les classes Java de production (`src/main/java`) ajoutees / modifiees,
3. envoie leur code a un ou plusieurs **agents Ollama locaux**,
4. genere les **tests unitaires** (`*Test`) et **tests d'integration** (`*IT`) dans une sortie structuree.

## Prerequis

- Java 17+, Maven 3.9+
- Ollama lance en local (`ollama serve`) et un modele telecharge, par exemple :
  `ollama pull qwen2.5-coder:7b`

## Lancer

```bash
mvn spring-boot:run
```

Profil de developpement (petit modele 3b, essais de quelques minutes) :

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Tests de QAgent : `mvn test` (unitaires) ou `mvn verify` (unitaires + integration `*IT`).

Swagger UI : http://localhost:8080/swagger-ui.html

## Utilisation

```bash
curl -X POST http://localhost:8080/api/v1/qagent/generate \
  -H "Content-Type: application/json" \
  -d '{
        "repositoryPath": "/chemin/vers/le/projet/cible",
        "ref": "HEAD",
        "maxCommits": 50,
        "mode": "MULTI",
        "generateUnit": true,
        "generateIntegration": true
      }'
```

| Champ | Defaut | Description |
|---|---|---|
| `repositoryPath` | (obligatoire) | Dossier du depot git cible (la racine du depot est retrouvee automatiquement) |
| `ref` | `HEAD` | Branche / tag / commit de depart |
| `maxCommits` | `50` | Nombre max de commits lus |
| `since` | - | Date ISO-8601, ex. `2026-01-01T00:00:00Z` |
| `mode` | `qagent.default-mode` | `SINGLE` (1 agent) ou `MULTI` (pipeline) |
| `generateUnit` / `generateIntegration` | `true` | Types de tests a produire |
| `include` | tous | Motifs glob des fichiers a traiter, ex. `["Calculateur*.java", "**/service/**"]` |

## Modes agents

- **SINGLE** : un agent `GENERALIST` ecrit directement les tests.
- **MULTI** : `ANALYZER` -> `UNIT_TEST_WRITER` / `INTEGRATION_TEST_WRITER` -> `REVIEWER`.

Chaque role peut utiliser un modele Ollama different (voir `qagent.agents` dans `application.yml`).
Un role non configure utilise `qagent.ollama.default-model`.

## Structure de sortie

```
qagent-output/<projet>/<yyyyMMdd-HHmmss>/
  unit/
    src/test/java/<package>/XxxTest.java
  integration/
    src/test/java/<package>/XxxIT.java
  report/
    qagent-report.json
    qagent-report.md
```

Copiez ensuite `unit/src/test/java` et `integration/src/test/java` dans le projet cible.
Les tests d'integration utilisent `@SpringBootTest`, `@WebMvcTest`, `@DataJpaTest`... selon le type de classe
(controleur, repository, service, adaptateur, configuration).

## Architecture hexagonale

```
com.qagent
├── domain                         (aucune dependance framework)
│   ├── model                      CommitInfo, SourceUnit, GeneratedTest, GenerationReport...
│   ├── service                    SourceClassifier, SourceFileFilter, JavaSourceParser
│   └── exception
├── application                    (Java pur, sans annotation Spring)
│   ├── port.in                    GenerateTestsUseCase
│   ├── port.out                   GitHistoryPort, SourceCodeReaderPort, LlmAgentPort, TestOutputPort
│   ├── service                    TestGenerationService + strategy (Single / Multi agents)
│   ├── prompt                     PromptCatalog
│   └── support                    TestCodeSanitizer
└── infrastructure
    ├── adapter.in.web             QAgentController (REST)
    ├── adapter.out.git            JGitHistoryAdapter
    ├── adapter.out.ollama         OllamaAgentAdapter
    ├── adapter.out.filesystem     FileSourceCodeReader, FileSystemTestOutputAdapter
    └── config                     QAgentProperties, BeanConfig
```

Regle : `infrastructure -> application -> domain` (jamais l'inverse).

## Notes

- Le code source est lu **dans le commit resolu a partir de `ref`** (et non dans le dossier de travail) :
  les modifications locales non commitees sont ignorees.
- Les fichiers sont analyses avec JavaParser ; seules les classes contenant au moins une methode
  (hors classe main Spring Boot) sont envoyees aux agents.
- Si le modele n'est pas installe, QAgent s'arrete tout de suite avec l'indication `ollama pull <modele>`.
- L'appel est synchrone : selon la taille du projet et le modele, la generation peut etre longue
  (`qagent.ollama.timeout-seconds` regle le timeout par appel).
- Chaque fichier genere (tests, rapports) porte l'en-tete `Auteur : helmi soudana / QAgent`.
- Les tests generes par un LLM doivent etre relus avant integration.
