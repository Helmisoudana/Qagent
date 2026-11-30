# Journal des resultats

Chaque lancement de QAgent sur banque-app est evalue avec `python scripts/evaluer.py <lancement>`
(methode decrite dans `demo/BUGS.md`). Ce journal sert de base au chapitre "Evaluation" du rapport.

## Essai 0 : point de depart (etape 1)

| Parametre | Valeur |
|---|---|
| Date | 2026-11-29 |
| Version QAgent | etape 1 (generation seule, sans compilation ni correction) |
| Modele | `qwen2.5:3b` (profil `dev`, 100 % sur GPU GTX 1650, ~49 tokens/s) |
| Mode | SINGLE, tests unitaires seulement |
| Classes | `CalculateurFrais`, `CalculateurInterets`, `ValidateurIban` (filtre `include`) |

| Mesure | Resultat |
|---|---|
| Classes traitees | 3 |
| Fichiers de test generes | 2 (`ValidateurIban` : le modele a boucle jusqu'au timeout) |
| Fichiers qui compilent | **0 / 2** |
| Bugs detectes | **0 / 9** |
| Duree de generation | 26 s et 37 s pour les deux classes reussies |

Erreurs de compilation relevees :

- `CalculateurFraisTest` : deux methodes de test portent le meme nom.
- `CalculateurInteretsTest` : `thenReturn(int)` sur une methode qui retourne un `BigDecimal`.

Constats :

1. Sans compilation ni correction, un petit modele ne produit aucun test exploitable :
   c'est la motivation directe de l'etape 3 (boucle compiler -> executer -> corriger).
2. Un petit modele peut boucler sans fin. Sans limite de longueur de reponse, la generation continue
   sur le GPU meme apres le timeout du client et bloque Ollama pour les requetes suivantes.
   Correction : option `max-tokens` (`num_predict` d'Ollama), 2048 en profil `dev`, 4096 sinon.

## Essai 1 : petit modele, apres la limite max-tokens

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5:3b` (profil `dev`) |
| Mode / classes | SINGLE, unitaires, les 3 memes classes |
| Lancement | `qagent-output/banque-demo/20261129-205112` |

| Mesure | Resultat |
|---|---|
| Fichiers generes | 3 / 3, en **2 min 11 s** au total (plus de blocage) |
| Fichiers qui compilent | **0 / 3** |
| Bugs detectes | **0 / 9** |

- 2 fichiers coupes par la limite de 2048 tokens : le modele ecrit 190 a 230 lignes de tests repetitifs.
- 1 fichier avec deux methodes de meme nom.
- Erreur de fond : le modele "mocke" la classe qu'il teste (`when(validateurIban.estValide(...))`),
  le test ne verifie donc rien.

## Essai 2 : modele 7b sur une classe

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5-coder:7b` (profil par defaut, 58 % CPU / 42 % GPU) |
| Mode / classe | SINGLE, unitaires, `CalculateurFrais` |
| Lancement | `qagent-output/banque-demo/20261129-205404` |

| Mesure | Tel que genere | Apres ajout d'un seul `import` manquant |
|---|---|---|
| Duree | 3 min 10 s | - |
| Compile | **non** (`cannot find symbol CompteType`) | **oui** |
| Methodes de test | - | 7 : 3 passent, 4 echouent |
| Bugs detectes | 0 / 9 | **1 / 9 (B2, plafond des frais)** |

Analyse des 4 echecs sur la version buggee :

- 1 **vrai bug** : `1000 EUR -> frais 5.00` echoue car le plafond n'est pas applique (B2).
- 3 **faux positifs** : un `@ParameterizedTest` mal ecrit (`"null"` n'est pas converti en `null`,
  `"IllegalArgumentException"` n'est pas un nom de classe complet) : c'est le test qui est faux.

Constats :

1. Le 7b ecrit des tests nettement meilleurs que le 3b et vise la bonne valeur limite,
   mais une seule erreur de compilation triviale annule tout : la boucle de correction (etape 3)
   a un effet immediat.
2. Les 3 faux positifs illustrent le **probleme de l'oracle** : il faut distinguer un test faux
   (a corriger) d'un vrai bug (a signaler). C'est le role de l'agent FIXER (etapes 3 et 5).

## Essais 3 a 6 : boucle executer -> corriger (etapes 2 et 3)

Classes : `CalculateurFrais` (essais 3-4), puis les 3 calculateurs (essais 5-6). Mode SINGLE, tests unitaires.

| Essai | Modele | Changement teste | Duree | Resultat |
|---|---|---|---|---|
| 3 | `qwen2.5-coder:7b` | boucle FIXER (sans contexte) | ~18 min / classe (interrompu) | 3 corrections, toujours `COMPILE_ERROR` |
| 3 bis | `qwen2.5-coder:3b` | idem | 3 min 11 s | `COMPILE_ERROR` : mock d'un enum, methode `getType()` inventee |
| 4 | `qwen2.5-coder:3b` | + signatures des dependances | 3 min 05 s | **compile** ; 23/25 cas passent ; 2 cas faux (minimum de 1,00 EUR ignore) non corriges |
| 5 | `qwen2.5-coder:3b` | + elagage, 3 classes | 9 min | 3 x `COMPILE_ERROR` : fichiers **coupes** a 2048 tokens |
| 6 | `qwen2.5-coder:3b` | + taille imposee, 3072 tokens | 5 min 24 s | 3 x `COMPILE_ERROR` (voir ci-dessous) |

Erreurs de l'essai 6 :

- `CalculateurFraisTest` : constantes `FRAIS_MIN_COURANT`... utilisees sans le prefixe `CalculateurFrais.`
  (une correction triviale que le FIXER 3b n'a pas faite : "no change").
- `CalculateurInteretsTest` : 231 lignes malgre la consigne "moins de 150", coupe a 3072 tokens.
- `ValidateurIbanTest` : code de remplissage invente (`mockCollaborator.someMethod()`).

Constats :

1. Le **contexte des dependances** est decisif : sans lui le test ne compile jamais (essai 3 bis),
   avec lui il compile et 23 cas sur 25 passent (essai 4).
2. Le modele **3b est le facteur limitant** : il ignore les consignes de taille, invente du code
   de remplissage et son FIXER ne corrige pas des erreurs simples. Il est rapide (~30 s par appel)
   mais pas assez fiable ; le 7b ecrit de meilleurs tests (essai 2) mais coute ~4 min par appel
   sur un GPU de 4 Go.
3. Beaucoup d'erreurs restantes sont **mecaniques** (import manquant, prefixe de classe manquant) :
   elles pourraient etre corrigees sans IA, avant d'appeler le FIXER.

## Essai 7 : modele 7b sur une classe (boucle complete)

`CalculateurFrais`, `qwen2.5-coder:7b`, 10 min 36 s : `COMPILE_ERROR` apres 3 corrections.
Le test etait juste mais il manquait deux imports (`BigDecimal`, `CompteType`) que meme le FIXER 7b
n'a pas ajoutes. Avec ces deux imports ajoutes a la main : compile, 2 tests passent, 3 cas faux
(`@CsvSource` avec un nom de classe d'exception). Motivation directe des reparations sans IA.

## Essai 8 : reparations sans IA (option A)

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5-coder:3b` (profil `dev`) |
| Classes | les 3 calculateurs, SINGLE, unitaires |
| Lancement | `qagent-output/banque-demo/20261129-223038` |
| Duree | 4 min 48 s |

| Test | Statut | Reparations sans IA | Corrections FIXER | Methodes retirees |
|---|---|---|---|---|
| `CalculateurFraisTest` | **PASSED** | 2 (`CalculateurFrais.FRAIS_MIN_COURANT`, `FRAIS_MAX_COURANT`) | 1 | 4 |
| `CalculateurInteretsTest` | **PASSED** | 0 | 2 | 5 |
| `ValidateurIbanTest` | **PASSED** | 0 | 2 | 1 |

Evaluation (`evaluer.py`) : 3/3 fichiers compilent, 10 methodes de test passent, **0 bug detecte sur 9**.

**Constat majeur (probleme de l'oracle)** : parmi les methodes retirees, `interets_shouldCalculateCorrectly`
echouait avec `expected: <6.00> but was: <0.00>`. C'est exactement l'exemple de la Javadoc
(1000 EUR a 3 % pendant 73 jours = 6.00) et exactement le **bug B4** (division entiere `jours / 365`).
Le test avait trouve le bug, mais le FIXER 3b ne l'a pas classe `BUG` : l'elagage l'a supprime.

Conclusion : supprimer automatiquement un test en echec est dangereux. Un test qui echoue et que l'IA
ne sait pas expliquer doit etre **conserve pour revue**, pas supprime ; et le verdict BUG / TEST_ERROR
merite une etape dediee, plus simple pour un petit modele (etape 5).

## Essai 9 : agent JUGE (oracle) et to-review

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5-coder:3b` (profil `dev`) |
| Classes | les 3 calculateurs, SINGLE, unitaires |
| Lancement | `qagent-output/banque-demo/20261129-224423` |
| Duree | **4 min 01 s** |

| Test | Statut | Agents | Detail |
|---|---|---|---|
| `CalculateurFraisTest` | PASSED | GENERALIST, FIXER | 3 reparations sans IA ; 5 methodes retirees (mock d'un enum), gardees dans `to-review/` |
| `CalculateurInteretsTest` | FAILED | GENERALIST, FIXER | toutes les methodes "mockent" un `BigDecimal` : erreur Mockito, non corrigee |
| `ValidateurIbanTest` | **SUSPECTED_BUG** | GENERALIST, **JUDGE** | 2 methodes signalees par le JUGE |

Evaluation (`evaluer.py`) : 2/2 fichiers livres compilent, 15 methodes, 4 en echec sur la version buggee,
**1 bug detecte sur 9 : B5** (IBAN norvegien de 15 caracteres refuse).

**Premier bug trouve de bout en bout sans aide** : le test attend `NO93 8601 1117 947` valide (exemple de
la Javadoc), le code le refuse ; le JUGE l'attribue au code, le test est conserve dans `suspected-bugs/`.

Analyse des verdicts du JUGE (2 methodes, 4 cas en echec) :

| Cas | Entree | Verdict du JUGE | Realite |
|---|---|---|---|
| `estValide_validIban...[2]` | `NO93 8601 1117 947` attendu valide | CODE | **vrai positif (B5)** |
| `estValide_invalidIban...[2]` | `FR76 ... 7890 1890` attendu invalide | CODE | **faux positif** : par hasard cette cle est valide (modulo 97 = 1), c'est le test qui a tort |

Constats :

1. Le JUGE, avec la specification seule, permet de **garder un test qui revele un bug** au lieu de le
   supprimer (essai 8 : B4 perdu ; essai 9 : B5 trouve).
2. Le JUGE 3b fait aussi des **faux positifs**, avec des justifications parfois incoherentes : il faudra
   mesurer precision et rappel du JUGE (etape 6) et comparer avec le 7b.
3. Le 3b "mocke" encore des objets valeur (`@Mock CompteType`, `@Mock BigDecimal` + `when(x).thenReturn(...)`)
   malgre la consigne : les erreurs Mockito sont bien reconnues comme venant du test (pas de JUGE),
   mais le FIXER 3b ne sait pas les corriger.

## Essai 10 : regle "pas de mock sur les objets valeur"

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5-coder:3b` (profil `dev`) |
| Classes | les 3 calculateurs, SINGLE, unitaires |
| Lancement | `qagent-output/banque-demo/20261129-225440` |
| Duree | **2 min 44 s** |

| Test | Statut | Corrections sans IA | Methodes signalees comme bug |
|---|---|---|---|
| `CalculateurFraisTest` | SUSPECTED_BUG | `@Mock CompteType` retire, `when(compteType)` -> affectation, 2 constantes prefixees | `fraisRetrait_nominal` |
| `CalculateurInteretsTest` | SUSPECTED_BUG | - | 6 methodes |
| `ValidateurIbanTest` | SUSPECTED_BUG | import `ExtendWith` | `true_when_valid_with_different_pays` |

Evaluation : 3/3 fichiers compilent, 24 methodes, 8 en echec sur la version buggee,
**2 bugs detectes sur 9 : B2 (plafond des frais) et B5 (IBAN de 15 caracteres)**.
Avec `--with-review` : 4/4 fichiers, 2 bugs (les methodes retirees n'en revelaient pas d'autre).

Precision des bugs signales (par methode) : **2 vrais / 8 signales**.
Les 6 faux positifs de `CalculateurInteretsTest` ont tous la meme cause : le modele a "mocke" la classe
testee elle-meme (`@Mock CalculateurInterets`), donc chaque appel renvoie `null`
(`expected: <6.00> but was: <null>`) ; le JUGE, qui ne voit que la specification, a accuse le code.
Correction ajoutee (sans IA) : `@Mock` sur la classe testee -> `@InjectMocks`, suppression des
`when(classeTestee.methode(...))`, ajout de `@ExtendWith(MockitoExtension.class)` si besoin.

## Essai 11 : regle "tester la vraie classe"

| Parametre | Valeur |
|---|---|
| Modele | `qwen2.5-coder:3b` (profil `dev`) |
| Lancement | `qagent-output/banque-demo/20261129-230308` |
| Duree | 7 min 33 s |

| Test | Statut | Corrections sans IA | Methodes signalees comme bug |
|---|---|---|---|
| `CalculateurFraisTest` | SUSPECTED_BUG | 8 (mock d'enum, constantes, imports) | 4 |
| `CalculateurInteretsTest` | SUSPECTED_BUG | 4 (`@Mock BigDecimal`, 3 `when(variable)`) | 5 |
| `ValidateurIbanTest` | COMPILE_ERROR | - | - |

Evaluation : 2/2 fichiers livres compilent, 18 methodes, 11 en echec ; **1 bug detecte : B4**
(1000 EUR a 3 % pendant 73 jours = 6.00, division entiere).
Precision des bugs signales : **1 vrai / 9 signales**.

## Synthese des essais 8 a 11 (modele 3b, 3 calculateurs)

| Essai | Bugs detectes | Methodes signalees (vrais / total) | Duree |
|---|---|---|---|
| 8 | 0 (B4 trouve puis supprime par l'elagage) | - | 4 min 48 s |
| 9 | B5 | 1 / 2 | 4 min 01 s |
| 10 | B2, B5 | 2 / 8 | 2 min 44 s |
| 11 | B4 | 1 / 9 | 7 min 33 s |
| **Union 9-11** | **B2, B4, B5 (3 / 3 bugs de ces classes)** | | |

Constats :

1. Les 3 bugs des calculateurs (B2, B4, B5) ont tous ete trouves au moins une fois : la chaine
   complete (contexte, reparations sans IA, boucle, JUGE) fonctionne de bout en bout.
2. **Forte variance d'un essai a l'autre** (le LLM n'est pas deterministe) : l'evaluation finale doit
   faire plusieurs lancements et rapporter moyenne et union (etape 6).
3. **Le JUGE 3b manque de precision** : il accuse trop souvent le code. Piste : un modele plus fort
   pour le seul role JUGE (reponses tres courtes, donc peu couteux), ou un vote sur plusieurs reponses.

## Essai 12 : JUGE en 7b (ecrivain et FIXER en 3b)

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER `qwen2.5-coder:3b`, **JUGE `qwen2.5-coder:7b`** |
| Lancement | `qagent-output/banque-demo/20261129-231431` |
| Duree | 11 min 00 s (chargement alterne des deux modeles sur un GPU de 4 Go) |

| Test | Statut |
|---|---|
| `CalculateurFraisTest` | PASSED (2 methodes retirees, gardees dans `to-review/`) |
| `CalculateurInteretsTest` | COMPILE_ERROR (variable `expected` inexistante) |
| `ValidateurIbanTest` | COMPILE_ERROR (deux methodes de meme nom) |

Evaluation : 0 bug detecte (avec ou sans `--with-review`).

Verdicts du JUGE 7b (9 methodes, toutes jugees `TEST`) :

| Methode | Echec | Verdict | Realite |
|---|---|---|---|
| 5 methodes de `CalculateurInteretsTest` | `NullPointerException` (classe testee non initialisee) | TEST | correct |
| 2 methodes de `CalculateurFraisTest` | valeurs attendues fausses (`1.4899...` en double) | TEST | correct |
| `estValide_validNorwayWithLength` | test mal ecrit | TEST | correct |
| `estValide_validNorway` | `NO93 8601 1117 947` attendu valide, refuse | TEST | **faux negatif : c'est B5** |

Pour le faux negatif, le JUGE affirme que "la specification ne donne aucun exemple d'IBAN norvegien",
alors que la specification envoyee contient "15 (Norvege)" et "Exemples valides : ..., NO93 8601 1117 947"
(verifie) : erreur du modele, pas de QAgent.

## Comparaison du JUGE 3b et du JUGE 7b

| JUGE | Essais | Methodes accusees (CODE) | Vrais bugs parmi elles | Faux positifs | Bugs manques connus |
|---|---|---|---|---|---|
| 3b | 9, 10, 11 | 19 | 4 | 15 | - |
| 7b | 12 | 0 | 0 | 0 | 1 (B5) |

Le JUGE 3b est **trop accusateur** (bonne detection, mauvaise precision) ; le JUGE 7b est **trop prudent**
(aucun faux positif, mais il rate un bug pourtant ecrit dans la specification). Grace a `to-review/`,
un test juge `TEST` a tort n'est jamais perdu : il reste disponible pour une relecture humaine.
Pistes : vote de plusieurs reponses, ou demander au JUGE de citer la phrase exacte de la specification.

## Essai 13 : citation exigee du JUGE (premiere version)

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE 7b |
| Lancement | `qagent-output/banque-demo/20261129-233405` |
| Duree | 11 min 07 s |

Resultat : `CalculateurFraisTest` et `ValidateurIbanTest` PASSED (methodes en echec retirees, gardees dans
`to-review/`), `CalculateurInteretsTest` COMPILE_ERROR ; **0 bug detecte**.

Defaut de QAgent mis en evidence : le JUGE 7b a cite la specification mais en suivant la numerotation du prompt
(`2. "..."` au lieu de `QUOTE: "..."`) ; l'analyseur n'a trouve aucune citation et a rejete les 5 accusations.
L'une etait juste et designait **B4** : `"interets = solde x (tauxAnnuelPourcent / 100) x (jours / 365)"`.

Corrections : l'analyseur prend le premier texte entre guillemets s'il n'y a pas de ligne `QUOTE:` ; le prompt
donne un exemple exact du format (sans numerotation) ; la preuve "le test utilise un exemple cite par la
specification" s'applique aussi quand une accusation CODE est rejetee.

## Essai 14 : format de citation explicite

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE 7b |
| Lancement | `qagent-output/banque-demo/20261129-234753` |
| Duree | 9 min 48 s |

Resultat livre : 2 tests PASSED, 1 COMPILE_ERROR, 0 bug detecte.
Avec `--with-review` (versions completes) : **B5 detecte** par `estValide_validIban` (methode retiree).

Deux defauts mis en evidence :

1. **Le JUGE recopie l'exemple du prompt** : 4 reponses reprennent mot pour mot la phrase d'exemple
   ("The test expects the cap of the specification but the code returns 10.00."), y compris pour un IBAN.
   Un exemple trop realiste influence un petit modele. Correction : format avec des emplacements neutres (`<...>`).
2. La preuve "le test utilise un exemple de la specification" ne voyait pas l'exemple norvegien car il etait
   dans une ligne de `@CsvSource` (`"NO93 8601 1117 947, true"`). Correction : comparaison cellule par cellule.
   Limite connue : la preuve ne verifie pas que le test attend la meme chose que la specification pour cet exemple.

## Essai 15 : format neutre et exemples dans les @CsvSource

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE 7b |
| Lancement | `qagent-output/banque-demo/20261130-000204` |
| Duree | 10 min 00 s |

| Test | Statut | Bug signale |
|---|---|---|
| `CalculateurFraisTest` | PASSED (4 methodes retirees, gardees dans `to-review/`) | - |
| `CalculateurInteretsTest` | COMPILE_ERROR | - |
| `ValidateurIbanTest` | **SUSPECTED_BUG** | `estValide_validIbanWithSpacesAndCase` |

| Evaluation | Bugs detectes |
|---|---|
| Tests livres | **B5** |
| Avec `to-review/` | **B2, B5** |

Precision des bugs signales : **1 vrai / 1 signale, 0 faux positif**.

- B5 : le JUGE 7b a dit `TEST`, mais le verdict a ete **renverse sans IA** car le test utilise les exemples
  de la specification (ligne de `@CsvSource`). Le message cite l'exemple francais (premier exemple trouve dans
  la methode) alors que le cas en echec est l'exemple norvegien : limite du message, pas de la decision.
- B2 : le test `fraisRetrait_nominal` (1000 EUR -> 5,00 EUR) revelait le bug, mais le JUGE 7b l'a juge `TEST`
  ("incorrect according to the specification", alors que c'est exactement le plafond). Le test n'est pas perdu :
  il est dans `to-review/`. Une valeur numerique (5.00 contre "5,00 EUR") n'est pas reconnue par la preuve
  par l'exemple, qui ne compare que des chaines.

## Bilan du JUGE

| Configuration | Essais | Bugs signales | Vrais | Faux positifs |
|---|---|---|---|---|
| JUGE 3b, sans citation | 9-11 | 19 | 4 | 15 |
| JUGE 7b, sans citation | 12 | 0 | 0 | 0 |
| JUGE 7b + citation verifiee + exemples de la specification | 15 | 1 | 1 | **0** |

La verification sans IA (citation exacte, exemples de la specification) rend le JUGE **fiable quand il accuse**.
Sa limite restante est le **rappel** : il manque encore des bugs (B2 ici), qui restent recuperables dans `to-review/`.

## Essai 16 : etape 4, couverture (JaCoCo) et mutation (PIT)

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE 7b |
| Lancement | `qagent-output/banque-demo/20261130-002740` |
| Duree | 16 min 29 s (dont JaCoCo, PIT et un tour d'amelioration par classe) |

| Test | Statut | Lignes | Branches | Score de mutation (avant -> apres le tour) |
|---|---|---|---|---|
| `CalculateurFraisTest` | PASSED | 100 % | 100 % | 5/6 -> **6/6 (100 %)** |
| `CalculateurInteretsTest` | PASSED | 100 % | 90 % | 2/11 -> **8/11 (73 %)** |
| `ValidateurIbanTest` | PASSED | 94 % | 86 % | 7/14 -> **11/14 (79 %)** |

**Le tour sur les mutants survivants fonctionne** : il a ete garde pour les 3 classes et a fait passer
le total de 14/31 a **25/31 mutants tues (45 % -> 81 %)**.

Evaluation : 3/3 fichiers livres, 22 methodes, toutes vertes sur la version buggee : **0 bug detecte** par les
tests livres ; **B4** detecte par une methode retiree (gardee dans `to-review/`).

### Constat majeur : la mutation mesure la fidelite au code actuel, pas la conformite a la specification

Des tests valides "passent sur le code tel qu'il est", bugs compris : un score de mutation eleve montre que
les tests figent bien le comportement actuel, pas qu'il est juste. Deux illustrations :

1. `CalculateurFrais` : **100 % de mutants tues mais B2 non detecte.** Le bug est un oubli (le plafond n'est
   pas code) : il n'y a aucune ligne a muter. C'est la limite connue de l'analyse de mutation face aux
   **fautes par omission**.
2. **Les mutants survivants pointent sur les bugs** :

| Classe | Mutant survivant | Bug a cet endroit |
|---|---|---|
| `ValidateurIban` | ligne 33, "changed conditional boundary" (`<=` -> `<`) | **B5** : ce mutant **est la correction** du bug |
| `CalculateurInterets` | ligne 37, "Replaced integer division with multiplication" | **B4** (`jours / 365`) |

Un test conforme a la specification ne peut pas tuer ces mutants tant qu'il doit passer sur le code bugge :
un mutant qui survit malgre des tests forts est donc un **indice de bug**. Piste (perspective) : soumettre les
mutants survivants au JUGE ("la version mutee respecte-t-elle mieux la specification ?") pour localiser les bugs.

## Essai 17 : localisation des bugs par les mutants survivants (premiere version)

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE et LOCALISATEUR 7b |
| Lancement | `qagent-output/banque-demo/20261130-005736` |
| Duree | 13 min 32 s |

| Test | Statut | Lignes | Branches | Mutation |
|---|---|---|---|---|
| `CalculateurFraisTest` | PASSED | 100 % | 100 % | 3/6 -> 6/6 |
| `CalculateurInteretsTest` | PASSED | 73 % | 70 % | 5/11 -> 6/11 |
| `ValidateurIbanTest` | SUSPECTED_BUG | - | - | - (pas d'analyse de mutation : la suite n'est pas verte) |

Resultat : **0 bug detecte, 4 faux positifs**, tous corriges ensuite par des controles sans IA :

1. **3 faux emplacements** sur la ligne 33 de `CalculateurInterets` (`solde.signum() <= 0`) : le LOCALISATEUR a
   approuve trois variantes **contradictoires** (`< 0`, `> 0`, `solde != null`). Une ligne n'a qu'une correction :
   **controle de coherence** ajoute (plusieurs variantes approuvees pour une meme ligne -> toutes rejetees).
2. **1 faux bug** : `estValide_tooShort_shouldReturnFalse` utilise l'exemple *valide* de la specification
   (`FR76 ... 189`) mais attend `false` ; la preuve par l'exemple l'a pris pour une preuve. **Controle du sens**
   ajoute : la phrase de la specification ("Exemples valides : ...") et le test (`isTrue()`, ligne `..., true`)
   doivent attendre la meme chose.

Limite observee : un test `SUSPECTED_BUG` n'est pas analyse par PIT (qui exige une suite verte), donc la ligne
de B5 n'a pas pu etre localisee dans cet essai.

## Essai 18 : analyse de mutation des tests SUSPECTED_BUG

Changement : un test `SUSPECTED_BUG` est analyse par JaCoCo et PIT **sans ses methodes qui revelent un bug**
(retirees sans IA ; le reste de la classe passe), sans tour d'amelioration, puis ses mutants survivants sont
soumis au LOCALISATEUR. Le test livre reste complet.

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE et LOCALISATEUR 7b |
| Lancement | `qagent-output/banque-demo/20261130-012426` |
| Duree | 13 min 34 s |

| Test | Statut | Lignes | Branches | Mutation |
|---|---|---|---|---|
| `CalculateurFraisTest` | PASSED (1 methode retiree, gardee dans `to-review/`) | 100 % | 100 % | 5/6 -> 6/6 |
| `CalculateurInteretsTest` | FAILED | - | - | - |
| `ValidateurIbanTest` | **SUSPECTED_BUG** | 94 % | 93 % | **11/14** (mesure sans `estValide_validIban_shouldReturnTrue`) |

| Evaluation | Resultat |
|---|---|
| Fichiers livres qui compilent | 2/2 |
| Methodes (version buggee) | 17, dont 3 en echec (3 cas du meme test parametre) |
| Bugs detectes | **B5** |
| Bugs signales | 1 vrai / 1 signale, **0 faux positif** |

- B5 : le JUGE 7b a dit `TEST`, verdict **renverse sans IA** par la preuve par l'exemple (IBAN francais de la
  specification dans le `@CsvSource`), comme a l'essai 15.
  Nuance : sur les 3 cas en echec du test parametre, seul l'IBAN norvegien (`NO93 8601 1117 947`, 15 caracteres)
  revele B5 ; les deux autres (`GB29 ...`, `DE89 ...`) sont des IBAN **inventes par le modele, a la cle fausse**.
  La methode est un vrai positif, mais elle melange une ligne juste et deux lignes fausses ; la preuve par
  l'exemple valide la methode entiere des qu'une ligne cite la specification.
- **La limite de l'essai 17 est levee** : le test SUSPECTED_BUG est maintenant mesure (11/14 mutants tues) et le
  mutant survivant de la ligne 33 est soumis au LOCALISATEUR, qui approuve **la vraie correction de B5** :

| Ligne 33 | Variante mutee | LOCALISATEUR | Juste ? |
|---|---|---|---|
| `normalise.length() <= LONGUEUR_MIN \|\| ... > LONGUEUR_MAX` | `< LONGUEUR_MIN` | MUTANT | **oui (correction de B5)** |
| idem | `>= LONGUEUR_MAX` | MUTANT | non (34 caracteres doivent etre acceptes) |

  Le controle de coherence ("une ligne n'a qu'une correction") a **rejete les deux** : aucun faux emplacement,
  mais le vrai est perdu. La ligne contient deux conditions independantes, et le LOCALISATEUR 7b approuve encore
  une variante fausse.
- `CalculateurInteretsTest` FAILED : la plupart des echecs sont des tests faux (taux mal passe, `0` contre
  `0.00`), mais `interets_calculated_correctly[1]` attend 6.00 et obtient 0.00, ce qui ressemble a **B4**
  (`jours / 365` en division entiere), perdu parce que la classe entiere est rejetee.

Piste suivante (sans IA) : **verifier une correction proposee en l'appliquant**. La ligne mutee est ecrite dans
la copie isolee du projet et les methodes qui revelent le bug sont relancees : une vraie correction les fait
passer (`< LONGUEUR_MIN` accepte l'IBAN norvegien de 15 caracteres), une variante fausse non (`>= LONGUEUR_MAX`
ne change rien pour ce test). Ce controle departagerait les deux variantes de la ligne 33.

**Implemente apres l'essai 18** (`QualityLoop.confirmByExecution`, `TestRunnerPort.runWithPatchedSource`) :
pour un test SUSPECTED_BUG, chaque emplacement approuve par le LOCALISATEUR est applique dans la copie du projet ;
il est **confirme** si le nombre de cas en echec baisse et qu'aucune autre methode n'echoue, sinon il est ecarte.
Le controle de coherence s'applique ensuite aux seuls emplacements confirmes. Le rapport indique pour chaque
emplacement s'il est "confirme par l'execution". A valider par l'essai 19.

## Essai 19 : premier lancement sur tout banque-app (6 classes, unitaires + integration)

| Parametre | Valeur |
|---|---|
| Modeles | ecrivain et FIXER 3b, JUGE et LOCALISATEUR 7b (profil dev), mode SINGLE |
| Classes | `CalculateurFrais`, `CalculateurInterets`, `ValidateurIban`, `CompteService`, `CompteController`, `GestionErreurs` |
| Lancement | `qagent-output/banque-demo/20261130-015401` |
| Duree | 48 min 22 s |

| Statut | Nombre (sur 12 fichiers) |
|---|---|
| PASSED | 1 (`CalculateurFraisTest`) |
| SUSPECTED_BUG | 1 (`ValidateurIbanTest`) |
| FAILED | 2 (`CalculateurInteretsTest`, `GestionErreursIT`) |
| COMPILE_ERROR | **8** (les 6 tests d'integration sauf `GestionErreursIT`, `CompteServiceTest`, `CompteControllerTest`, `GestionErreursTest`) |

Evaluation : 2 fichiers livres, 9 methodes, **B5 detecte**, 0 faux positif parmi les bugs signales.

**Le controle par l'execution fonctionne** : l'emplacement de B5 est localise **et confirme** (la correction
`< LONGUEUR_MIN` appliquee dans la copie fait passer le cas norvegien). C'est le premier emplacement de bug
confirme de bout en bout.

| Emplacement signale | Confirme | Juste ? |
|---|---|---|
| `ValidateurIban` ligne 33 : `<= LONGUEUR_MIN` -> `< LONGUEUR_MIN` | oui | **oui (B5)** |
| `CalculateurFrais` ligne 29 : `signum() <= 0` -> `< 0` | non | non : la citation ("nul ou negatif leve une exception") contredit le verdict |

Le faux emplacement vient d'un test PASSED : sans methode en echec, la correction ne peut pas etre verifiee par
l'execution ; le rapport l'indique ("Confirmed by execution : no").

### Pourquoi 8 fichiers ne compilent pas

| Cause | Fichiers | Correction |
|---|---|---|
| **Imports perdus** : la reparation sans IA ajoute l'import (`ExtendWith` ajoute 3 fois), le FIXER reecrit le fichier et le perd ; les passes de reparation etaient plafonnees a 3 **pour toute la session**, donc la version livree n'etait plus reparee | 5 (`*IT` des calculateurs et de l'IBAN, `CompteControllerTest`, `GestionErreursTest`) | **Fait** : plafond par version du code (remis a 0 a chaque version du FIXER) |
| Type du projet inconnu de la reparation : `CompteType` utilise par `CompteController` via ses DTO, mais absent de ses imports | `CompteControllerIT`, `CompteServiceIT` | A faire : connaitre tous les types du projet |
| Methodes inventees (`response.getStatus()`, `operationInvalideOrSoldeInsuffisant`, `asJsonString`), mauvais type dans `thenReturn` | `CompteControllerTest`, `GestionErreursTest`, `CompteControllerIT` | FIXER (modele 3b insuffisant sur ces classes) |
| Reponse coupee ("reached end of file") | `CompteServiceTest` | A faire : classe trop grosse pour 3072 tokens ; tests par methode ou modele 7b |

Autres constats : `GestionErreursIT` attend 400 / 409 mais recoit 404 partout (URL inventee) ; `CalculateurInteretsTest`
contient encore un cas qui revele **B4** (6.00 attendu, 0.00 obtenu) mais la classe est rejetee a cause de `0` contre `0.00`.

**Conclusion** : sur les classes simples QAgent fonctionne ; sur `CompteService`, le controleur et les tests
d'integration, le premier obstacle est la **compilation**, pas l'oracle. Les 5 bugs de `CompteService` (B1, B3, B6,
B7, B8) et B9 ne peuvent pas etre trouves tant que ces tests ne compilent pas.

## Essai 20 : modele externe (Groq, gpt-oss-120b) sur tout banque-app

| Parametre | Valeur |
|---|---|
| Modele | `openai/gpt-oss-120b` sur Groq (offre gratuite : 8000 tokens/min), `reasoning-effort: low`, tous les roles |
| Classes | les 6 classes de l'essai 19, unitaires + integration, mode SINGLE |
| Lancement | `qagent-output/banque-demo/20261130-082227` |
| Duree | **13 min 16 s** (essai 19 : 48 min 22 s) |

| Mesure | Essai 19 (local 3b/7b) | Essai 20 (Groq 120b) |
|---|---|---|
| Fichiers qui compilent | 4 / 12 | **11 / 12** |
| PASSED / SUSPECTED_BUG / FAILED / COMPILE_ERROR | 1 / 1 / 2 / 8 | 8 / 3 / 0 / 1 |
| Methodes livrees | 9 | **98** |
| Bugs detectes (oracle) | B5 | **B2, B4, B5** |
| Emplacements de bugs justes | B5 (confirme) | **B1, B5 (confirme), B6** |

- **Le modele etait le principal frein** : avec un grand modele, la compilation n'est plus un obstacle (le seul
  COMPILE_ERROR est une reponse coupee : `CompteControllerTest`, 338 lignes).
- **3 emplacements de bugs exacts**, dont 2 dans `CompteService` jamais atteint avant :
  B6 (`deposer`, ligne 88 : `signum() < 0` -> `<= 0`) et B1 (`retirer`, ligne 106 : `<= 0` -> `< 0`),
  avec la bonne phrase de la specification. Non confirmes par l'execution (tests PASSED), mais justes.
  Chacun est signale deux fois (test unitaire et test d'integration de `CompteService`) : a dedoublonner.
- Bugs signales par QAgent : 3 tests SUSPECTED_BUG, dont 2 vrais (B4, B5) et 1 a verifier
  (`CompteControllerIT` : NullPointerException au lieu de 400 pour un montant invalide, hors liste des 9 bugs).

### Defaut grave decouvert : les classes @Nested n'etaient pas executees

Le grand modele range ses tests dans des classes `@Nested`. QAgent lancait `mvn test -Dtest=XxxTest`, qui
n'execute pas les classes imbriquees, et ne lisait que `TEST-XxxTest.xml` : resultat **"PASSED (0 tests)"** pour
5 fichiers. B2 (`CalculateurFraisIT$Boundary`) et B4 (`CalculateurInteretsTest$Nominal`) etaient donc trouves par
les tests livres mais **invisibles pour QAgent** (ni JUGE, ni mutation : score "-" pour ces fichiers).

Corrige : motif `-Dtest=XxxTest*` (aussi pour JaCoCo et `-DtargetTests` de PIT), lecture de tous les rapports
`TEST-XxxTest$*.xml`, et **une execution sans aucun test n'est jamais PASSED**. Teste avec le vrai Maven.

## Essai 21 : grand test final (Groq, classes @Nested executees)

| Parametre | Valeur |
|---|---|
| Modele | `openai/gpt-oss-120b` sur Groq, tous les roles, mode SINGLE |
| Classes | les 6 classes metier de banque-app, unitaires + integration |
| Lancement | `qagent-output/banque-demo/20261130-120232` |
| Duree | 17 min 37 s (attentes dues a la limite gratuite de 8000 tokens/min) |

| Mesure | Resultat |
|---|---|
| Fichiers generes / qui compilent | 12 / **11** |
| Methodes de test | 97 |
| PASSED / SUSPECTED_BUG / COMPILE_ERROR | 6 / 5 / 1 |
| Bugs detectes (oracle) | **B2, B4, B5** (3/9) |
| Bugs signales par QAgent lui-meme | B2, B4, B5 + 1 a verifier (`CompteController` : NullPointerException au lieu de 400) |
| Emplacements de bugs justes | **B1, B5 (confirme), B6** |
| Bugs trouves ou localises | **5/9** (B1, B2, B4, B5, B6) |

Grace a la correction des classes `@Nested`, B2 et B4 sont maintenant **signales par QAgent** (essai 20 : trouves
mais invisibles). Non atteints : B3 et B8 (`virer`, pieges Java `Long` et `BigDecimal.equals`), B7
(`derniersMouvements`), B9 (HTTP 404, test d'integration du controleur).

## Essais 22 et 23 : demo legere panier-app (4 bugs), regle d'oracle dans le prompt

| Essai | Lancement | Prompt de l'ecrivain | Compilent | Bugs detectes | Duree |
|---|---|---|---|---|---|
| 22 | `qagent-output/panier-demo/20261130-130118` | sans regle d'oracle | 3/3 | B1, B3 (2/4) | 1 min 26 s |
| 23 | `qagent-output/panier-demo/20261130-130653` | **avec regle d'oracle** | 3/3 | **B1, B2, B3, B4 (4/4)** | 1 min 49 s |

Pourquoi l'essai 22 manquait B2 et B4 :

- **B4 (oracle copie sur le code)** : la Javadoc cite `promo123` comme exemple valide, mais le test genere attendait
  `false` avec le commentaire "implementation is case-sensitive". Le modele a lu le code et fige le bug ; le test
  passait, donc le JUGE ne l'a jamais vu.
- **B2 (valeur limite oubliee)** : regle "quantite d'au moins 1", le test essayait -1 mais jamais 0.

Correction : regle d'**oracle** ajoutee aux prompts des ecrivains (unitaires et integration) : valeurs attendues
tirees de la specification uniquement, jamais du code ; chaque exemple de la specification teste ; chaque limite
testee exactement (la limite, juste en dessous, juste au-dessus). C'est l'application directe du cours
(probleme de l'oracle, valeurs limites).

Essai 23 : **4/4 bugs detectes et signales par QAgent**. Sur 7 cas en echec, 6 revelent un bug ; 1 cas est faux
(`CalculateurRemiseTest`, 100,01 EUR -> 5,00 attendu au lieu de 10,00), range dans la meme methode parametree
qu'un vrai cas de B1 : limite connue, une methode est jugee en bloc.

## Essai 24 : Gemini (gemini-3-flash-preview) sur panier-app

| Modele (panier-app, prompt avec regle d'oracle) | Compilent | Bugs detectes | Cas faux | Duree |
|---|---|---|---|---|
| Groq `openai/gpt-oss-120b` (essai 23) | 3/3 | **4/4** | 1 | **1 min 49 s** |
| Gemini `gemini-3-flash-preview` (essai 24, `20261130-142413`) | 2/3 | 3/4 (B2, B3, B4) | **0** | 4 min 30 s |
| Gemini `gemini-3.5-flash` | - | - | - | arrete apres 30 min : surcharge (HTTP 503) et timeouts |

Gemini 3 Flash : aucun cas faux (les 4 echecs revelent un bug), mais B1 manque car `CalculateurRemiseTest` ne compile
pas (reponse coupee : "reached end of file"). Les citations du JUGE sont tronquees ("La casse est ignoree et") mais
existent dans la specification, donc acceptees.
