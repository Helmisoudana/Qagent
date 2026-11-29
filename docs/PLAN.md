# Plan du projet QAgent

**Matiere :** Test et Validation

**Sujet :** un agent de test autonome qui genere des tests avec un LLM, les execute, les corrige,
puis les ameliore grace au test de mutation.

**Question centrale :** un agent LLM peut-il produire des tests qui **trouvent de vrais bugs**,
et pas seulement des tests qui passent ?

## Pipeline vise

```
1. git log            -> classes modifiees
2. lecture du code    -> au bon ref, analyse avec JavaParser
3. contexte           -> pom, dependances, diff, Javadoc, tests existants
4. LLM                -> ecrit le test
5. compilation        -> erreurs ? renvoyees au LLM pour correction (max N fois)
6. execution          -> echecs ? test faux (corrige) ou bug suspecte (signale)
7. couverture         -> JaCoCo
8. mutation           -> PIT ; mutants survivants renvoyes au LLM
9. rapport            -> tests valides, rejetes, couverture, score de mutation, bugs suspectes
```

## Ou en est le projet

| Element | Etat |
|---|---|
| Lecture de l'historique git et choix des classes modifiees | Fait |
| Generation des tests avec un agent ou plusieurs agents (Ollama) | Fait |
| Projet demo avec 9 bugs, tests de reference et corrige (`demo/`) | Fait |
| Compilation, execution et correction automatique des tests | A faire |
| Couverture (JaCoCo) et test de mutation (PIT) | A faire |
| Detection des bugs suspectes | A faire |
| Evaluation chiffree, tests de QAgent, rapport, soutenance | A faire |

## Les etapes

### Etape 1 - Remettre les bases d'aplomb (semaine 1)

- Installer le modele : `ollama pull qwen2.5-coder:7b`.
- Corriger les problemes trouves a la lecture :
  - lire le code au `ref` demande (via JGit), et non dans le dossier de travail ;
  - utiliser la racine du depot git (`repo.getWorkTree()`) ;
  - remplacer les regex par **JavaParser** (package, classe, type, methodes publiques, interface ou non) ;
  - mieux gerer les nouvelles tentatives vers Ollama (reponse vide, modele introuvable, attente inutile).
- Lancer QAgent une premiere fois sur banque-app et **noter les resultats** : point de depart pour comparer.

**Livrable :** QAgent produit des tests pour banque-app, sans encore les verifier.

### Etape 2 - Donner du contexte au LLM (semaine 2)

- Lire le `pom.xml` du projet cible pour connaitre les bibliotheques de test disponibles
  (JUnit 5, Mockito, AssertJ, H2, Testcontainers, version de Spring Boot).
- Envoyer au LLM les signatures des classes utilisees, le diff recent et la **Javadoc**, qui sert de specification.
- Passer le test existant, s'il y en a un, pour le completer au lieu de le dupliquer.
- Adapter les regles du prompt aux dependances reellement presentes.

**Livrable :** des tests qui inventent moins de methodes et de constructeurs inexistants.

### Etape 3 - Executer et corriger : le coeur du projet (semaines 3 et 4)

- Nouveau port `TestRunnerPort`, implemente par `MavenTestRunnerAdapter`.
- Creer une copie isolee du projet cible (`git worktree`) pour ne jamais le modifier.
- Verifier d'abord que le projet compile sans les nouveaux tests.
- Pour chaque test : `mvn test-compile`, puis `mvn test -Dtest=XxxTest` et lecture des rapports Surefire.
- En cas d'erreur, envoyer les messages du compilateur ou la stack trace a un nouvel agent **FIXER**,
  qui corrige. Au maximum 3 tentatives (configurable).
- Classer chaque test : `PASSED`, `COMPILE_ERROR` ou `REJECTED`.

**Livrable :** QAgent ne livre que des tests qui compilent et qui passent.

### Etape 4 - Couverture et mutation (semaine 5)

- **JaCoCo** mesure la couverture des lignes et des branches, avant et apres, lance en ligne de commande
  sans modifier le pom du projet cible.
- **PIT** genere des mutants (petits bugs artificiels, par exemple `>` devient `>=`)
  et liste ceux que les tests ne detectent pas.
- Une boucle envoie au LLM les mutants survivants, avec la consigne d'ecrire un test qui les detecte.

**Livrable :** couverture et score de mutation pour chaque classe.

### Etape 5 - Detecter les bugs (semaine 6)

- Quand un test echoue, le FIXER compare le comportement observe a la Javadoc et conclut :
  - soit **le test est faux** : il le corrige ;
  - soit **il y a un bug probable dans le code** : il le signale (`FAILED_SUSPECTED_BUG`).
- Un test qui revele un bug n'est **jamais** modifie pour passer : il est range a part et signale.
- Le rapport JSON et Markdown donne, pour chaque classe : les tests, leur statut,
  le nombre de corrections, la couverture, le score de mutation et les **bugs suspectes**.

**Livrable :** QAgent signale par exemple
« bug suspecte dans `CompteService.retirer` : la limite exacte du decouvert est refusee ».

### Etape 6 - Evaluation chiffree (semaine 7)

Comparer **4 configurations** sur banque-app, et si possible sur 1 ou 2 autres petits projets :

1. SINGLE (un seul agent) ;
2. MULTI (plusieurs agents) ;
3. MULTI avec execution et correction ;
4. MULTI avec execution, correction et mutation.

Mesures pour chaque configuration :

| Mesure | Comment |
|---|---|
| Tests qui compilent | % des tests generes |
| Couverture | JaCoCo (lignes et branches) |
| Score de mutation | PIT |
| Bugs detectes | sur 9, methode decrite dans `demo/BUGS.md` |
| Faux positifs | bugs suspectes qui n'en sont pas |
| Temps | duree totale de la generation |

Chaque configuration est lancee **3 fois** (les resultats d'un LLM varient), puis on fait la moyenne.

**Livrable :** le tableau de resultats et les graphiques, qui forment la conclusion du projet.

### Etape 7 - Tester QAgent lui-meme (en continu, finalise en semaine 7)

- Tests unitaires : `SourceClassifier`, `TestCodeSanitizer`, la selection des fichiers modifies,
  la boucle de correction avec un faux LLM simule.
- Tests d'integration : JGit sur un depot temporaire, Ollama avec `MockRestServiceServer`,
  le controleur avec `@WebMvcTest`.
- Mesurer la couverture et le score de mutation de QAgent lui-meme.

**Livrable :** QAgent a sa propre suite de tests.

### Etape 8 - Rapport et soutenance (semaine 8)

**Plan du rapport :**

1. Introduction : cout des tests, limites des tests generes par LLM.
2. Etat de l'art : test boite noire et boite blanche, couverture, mutation, probleme de l'oracle,
   outils existants (EvoSuite, Randoop, generateurs a base de LLM).
3. Conception : architecture hexagonale, pipeline multi-agents, boucle de correction, boucle de mutation.
4. Realisation : technologies et choix techniques.
5. Evaluation : protocole, resultats, analyse bug par bug.
6. Limites et perspectives.
7. Conclusion.

**Demonstration en direct (5 minutes) :**

1. Montrer banque-app et un bug dans le code.
2. Lancer QAgent.
3. Montrer les tests generes, une correction automatique, le score de mutation et le bug suspecte.
4. Montrer le tableau d'evaluation.

## Lien avec le cours

| Notion du cours | Dans l'agent |
|---|---|
| Boite noire : classes d'equivalence, valeurs limites | L'agent d'analyse liste les classes et les limites, le redacteur les teste |
| Boite blanche : couverture d'instructions et de branches | JaCoCo, et l'agent vise les branches non couvertes |
| Qualite des tests : analyse de mutation | PIT et boucle sur les mutants survivants |
| Probleme de l'oracle | L'agent distingue un test faux d'un vrai bug |
| Tests unitaires et d'integration | JUnit avec Mockito, Spring Boot Test |
| Tests de non-regression | Seules les classes modifiees dans git sont testees |
| Validation | Rapport final et campagne d'experimentation chiffree |

## Resume du planning

| Semaine | Etape | Resultat |
|---|---|---|
| 1 | Bases et premier lancement | Point de depart |
| 2 | Contexte du LLM | Tests plus justes |
| 3-4 | Executer et corriger | Tests qui passent |
| 5 | JaCoCo et PIT | Qualite des tests mesuree |
| 6 | Detection des bugs | Bugs signales |
| 7 | Evaluation et tests de QAgent | Resultats chiffres |
| 8 | Rapport et soutenance | Rendu final |

**Si le temps manque :** les etapes 1, 3 et 6 suffisent pour un projet solide.
Les etapes 4 et 5 sont ce qui le rend **fort**.

## Nouvelle configuration prevue

```yaml
qagent:
  execution:
    enabled: true
    max-fix-attempts: 3
    build-tool: auto          # mvnw, sinon mvn
    test-timeout-seconds: 300
  coverage:
    enabled: true
  mutation:
    enabled: true
    max-rounds: 2
  agents:
    fixer:
      model: qwen2.5-coder:7b
      temperature: 0.1
```

> Ce mode lance `mvn` sur le projet cible, donc il execute son code : a utiliser uniquement sur des projets de confiance.
