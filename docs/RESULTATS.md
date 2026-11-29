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
